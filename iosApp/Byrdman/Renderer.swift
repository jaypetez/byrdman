import Metal
import QuartzCore
import ByrdmanEngine

/// The iOS backend (#33): executes one frame's GPU work from :engine (IosFrame: triangles, commands and
/// parameter blocks built by GpuBuilder) with Metal. It mirrors the JVM's software stand-in
/// (engine/src/jvmTest/.../draw/gpu/GpuSoftware.kt) op for op: keep the two in step.
///
/// 4x multisampling with an 8-bit stencil (bit 0x80 the clip, 0x7F winding counts and boolean leaves);
/// layers are full-size targets of their own, composited sample by sample; three sets of buffers so the
/// CPU writes one frame while the GPU reads the last two.
final class Renderer {
    // GpuFrame's command and stencil codes.
    private enum Op { static let layerBegin: Int32 = 1, layerEnd: Int32 = 2, scissor: Int32 = 3, draw: Int32 = 4 }
    private enum Blend { static let srcOver: Int32 = 0, dstOut: Int32 = 1, none: Int32 = 2 }
    private enum St {
        static let off: Int32 = 0, equal: Int32 = 1, winding: Int32 = 2, invert: Int32 = 3, set: Int32 = 4
        static let cover: Int32 = 5, clear: Int32 = 6, clipSet: Int32 = 7, clipAnd: Int32 = 8
    }

    static let samples = 4
    static let maxInFlight = 3

    let device: MTLDevice
    let queue: MTLCommandQueue
    let colorFormat: MTLPixelFormat
    private let pipelines: [Int32: MTLRenderPipelineState]
    private let composite: MTLRenderPipelineState
    private var stencilStates: [Int64: MTLDepthStencilState] = [:]
    private let nearest: MTLSamplerState
    private let linear: MTLSamplerState
    private let blankTexture: MTLTexture

    private final class Slot {
        var verts: MTLBuffer?
        var params: MTLBuffer?
    }
    private var slots: [Slot] = (0..<Renderer.maxInFlight).map { _ in Slot() }
    private var slotIndex = 0
    private let inFlight = DispatchSemaphore(value: Renderer.maxInFlight)

    private var commands = [Int32](repeating: 0, count: 4096)
    private var pages: [Int: MTLTexture] = [:]
    private var uploadScratch = [Int32]()

    // Targets: [0] the frame, [1...] layers; each with its stencil.
    private var colorTargets: [MTLTexture] = []
    private var stencilTargets: [MTLTexture] = []
    private var targetWidth = 0
    private var targetHeight = 0

    /// The last frame's GPU time in milliseconds (0 when the GPU doesn't say: some simulators).
    private(set) var lastGpuMs: Double = 0

    init?(device: MTLDevice, colorFormat: MTLPixelFormat = .bgra8Unorm) {
        guard let queue = device.makeCommandQueue(), let library = device.makeDefaultLibrary() else { return nil }
        self.device = device
        self.queue = queue
        self.colorFormat = colorFormat
        let vfn = library.makeFunction(name: "vertexMain")
        let ffn = library.makeFunction(name: "fragmentMain")
        var made: [Int32: MTLRenderPipelineState] = [:]
        for blend in [Blend.srcOver, Blend.dstOut, Blend.none] {
            let d = MTLRenderPipelineDescriptor()
            d.vertexFunction = vfn
            d.fragmentFunction = ffn
            d.rasterSampleCount = Renderer.samples
            d.stencilAttachmentPixelFormat = .stencil8
            let c = d.colorAttachments[0]!
            c.pixelFormat = colorFormat
            switch blend {
            case Blend.srcOver:
                c.isBlendingEnabled = true
                c.sourceRGBBlendFactor = .one
                c.sourceAlphaBlendFactor = .one
                c.destinationRGBBlendFactor = .oneMinusSourceAlpha
                c.destinationAlphaBlendFactor = .oneMinusSourceAlpha
            case Blend.dstOut:
                c.isBlendingEnabled = true
                c.sourceRGBBlendFactor = .zero
                c.sourceAlphaBlendFactor = .zero
                c.destinationRGBBlendFactor = .oneMinusSourceAlpha
                c.destinationAlphaBlendFactor = .oneMinusSourceAlpha
            default:
                c.writeMask = []
            }
            guard let p = try? device.makeRenderPipelineState(descriptor: d) else { return nil }
            made[blend] = p
        }
        pipelines = made
        let cd = MTLRenderPipelineDescriptor()
        cd.vertexFunction = library.makeFunction(name: "quadVertex")
        cd.fragmentFunction = library.makeFunction(name: "compositeFragment")
        cd.rasterSampleCount = Renderer.samples
        cd.stencilAttachmentPixelFormat = .stencil8
        let cc = cd.colorAttachments[0]!
        cc.pixelFormat = colorFormat
        cc.isBlendingEnabled = true
        cc.sourceRGBBlendFactor = .one
        cc.sourceAlphaBlendFactor = .one
        cc.destinationRGBBlendFactor = .oneMinusSourceAlpha
        cc.destinationAlphaBlendFactor = .oneMinusSourceAlpha
        guard let comp = try? device.makeRenderPipelineState(descriptor: cd) else { return nil }
        composite = comp
        let sn = MTLSamplerDescriptor()
        sn.minFilter = .nearest
        sn.magFilter = .nearest
        sn.sAddressMode = .clampToEdge
        sn.tAddressMode = .clampToEdge
        let sl = MTLSamplerDescriptor()
        sl.minFilter = .linear
        sl.magFilter = .linear
        sl.sAddressMode = .clampToEdge
        sl.tAddressMode = .clampToEdge
        guard let n = device.makeSamplerState(descriptor: sn), let l = device.makeSamplerState(descriptor: sl) else { return nil }
        nearest = n
        linear = l
        let td = MTLTextureDescriptor.texture2DDescriptor(pixelFormat: .rgba8Unorm, width: 1, height: 1, mipmapped: false)
        guard let blank = device.makeTexture(descriptor: td) else { return nil }
        blankTexture = blank
    }

    // MARK: - Uploads

    /// Copies the atlas's queued uploads into the page textures (a page is made, or made again when its size
    /// changes), then tells the atlas they are in. Until then they stay queued, so a frame that never reaches
    /// the GPU (no drawable) loses none of them. `replace(region:)` writes on the CPU, so an upload that
    /// reuses room (after an atlas clear or an emptied page) first waits for the frames in flight, which may
    /// still sample the old texels; fresh room was never drawn from, so it needs no wait.
    private func upload(_ f: IosFrame, holdingSlot: Bool) {
        let n = Int(f.uploadCount)
        if n == 0 { return }
        if f.uploadsReuseRoom {
            let others = holdingSlot ? Renderer.maxInFlight - 1 : Renderer.maxInFlight
            for _ in 0..<others { inFlight.wait() }
            for _ in 0..<others { inFlight.signal() }
        }
        for i in 0..<n {
            let page = Int(f.uploadPage(i: Int32(i)))
            let pw = Int(f.pageWidth(page: Int32(page)))
            let ph = Int(f.pageHeight(page: Int32(page)))
            var tex = pages[page]
            if tex == nil || tex!.width != pw || tex!.height != ph {
                let d = MTLTextureDescriptor.texture2DDescriptor(pixelFormat: .rgba8Unorm, width: pw, height: ph, mipmapped: false)
                d.usage = .shaderRead
                tex = device.makeTexture(descriptor: d)
                pages[page] = tex
            }
            guard let t = tex else { continue }
            let w = Int(f.uploadWidth(i: Int32(i)))
            let h = Int(f.uploadHeight(i: Int32(i)))
            if uploadScratch.count < w * h { uploadScratch = [Int32](repeating: 0, count: w * h) }
            uploadScratch.withUnsafeMutableBufferPointer { buf in
                f.fillUpload(i: Int32(i), dst: buf.baseAddress!)
                t.replace(region: MTLRegionMake2D(Int(f.uploadX(i: Int32(i))), Int(f.uploadY(i: Int32(i))), w, h),
                          mipmapLevel: 0, withBytes: buf.baseAddress!, bytesPerRow: w * 4)
            }
        }
        f.acknowledgeUploads()
    }

    // MARK: - Targets

    private func ensureTargets(width: Int, height: Int, layers: Int) {
        if width != targetWidth || height != targetHeight {
            colorTargets.removeAll()
            stencilTargets.removeAll()
            targetWidth = width
            targetHeight = height
        }
        while colorTargets.count < layers + 1 {
            let cd = MTLTextureDescriptor.texture2DDescriptor(pixelFormat: colorFormat, width: width, height: height, mipmapped: false)
            cd.textureType = .type2DMultisample
            cd.sampleCount = Renderer.samples
            cd.usage = [.renderTarget, .shaderRead]
            cd.storageMode = .private
            let sd = MTLTextureDescriptor.texture2DDescriptor(pixelFormat: .stencil8, width: width, height: height, mipmapped: false)
            sd.textureType = .type2DMultisample
            sd.sampleCount = Renderer.samples
            sd.usage = .renderTarget
            sd.storageMode = .private
            guard let c = device.makeTexture(descriptor: cd), let s = device.makeTexture(descriptor: sd) else { return }
            colorTargets.append(c)
            stencilTargets.append(s)
        }
    }

    // MARK: - Stencil states

    private func stencilState(op: Int32, read: Int32, write: Int32) -> MTLDepthStencilState? {
        let key = (Int64(op) << 32) | (Int64(read & 0xFF) << 8) | Int64(write & 0xFF)
        if let s = stencilStates[key] { return s }
        let front = MTLStencilDescriptor()
        front.readMask = UInt32(read & 0xFF)
        front.writeMask = UInt32(write & 0xFF)
        front.stencilCompareFunction = .always
        front.stencilFailureOperation = .keep
        front.depthFailureOperation = .keep
        front.depthStencilPassOperation = .keep
        var back: MTLStencilDescriptor? = nil
        switch op {
        case St.off:
            front.writeMask = 0
        case St.equal:
            front.stencilCompareFunction = .equal
            front.writeMask = 0
        case St.winding:
            front.depthStencilPassOperation = .incrementWrap
            let b = MTLStencilDescriptor()
            b.readMask = front.readMask
            b.writeMask = front.writeMask
            b.stencilCompareFunction = .always
            b.depthStencilPassOperation = .decrementWrap
            back = b
        case St.invert:
            front.depthStencilPassOperation = .invert
        case St.set:
            front.depthStencilPassOperation = .replace
        case St.cover:
            front.stencilCompareFunction = .less
            front.stencilFailureOperation = .zero
            front.depthStencilPassOperation = .zero
        case St.clear:
            front.depthStencilPassOperation = .zero
        case St.clipSet:
            front.stencilCompareFunction = .less
            front.depthStencilPassOperation = .invert
        case St.clipAnd:
            front.stencilCompareFunction = .equal
            front.depthStencilPassOperation = .zero
        default:
            front.writeMask = 0
        }
        let d = MTLDepthStencilDescriptor()
        d.frontFaceStencil = front
        d.backFaceStencil = back ?? front
        let s = device.makeDepthStencilState(descriptor: d)
        stencilStates[key] = s
        return s
    }

    // MARK: - A frame

    private func buffer(_ existing: MTLBuffer?, bytes: Int) -> MTLBuffer? {
        if let b = existing, b.length >= bytes { return b }
        return device.makeBuffer(length: max(bytes * 3 / 2, 4096), options: .storageModeShared)
    }

    /// Encodes [f] into [cb], resolving into [resolveTo]. [clear]: the target's starting colour.
    func encode(_ f: IosFrame, into cb: MTLCommandBuffer, resolveTo: MTLTexture, clear: MTLClearColor) {
        upload(f, holdingSlot: false)
        let width = Int(f.width)
        let height = Int(f.height)
        guard width > 0, height > 0 else { return }
        let slot = slots[slotIndex]
        slotIndex = (slotIndex + 1) % slots.count
        let vfloats = Int(f.vertexFloats)
        let pfloats = Int(f.paramFloats)
        slot.verts = buffer(slot.verts, bytes: max(vfloats, 8) * 4)
        slot.params = buffer(slot.params, bytes: max(pfloats, 80) * 4)
        guard let verts = slot.verts, let params = slot.params else { return }
        if vfloats > 0 { f.fillVertices(dst: verts.contents().assumingMemoryBound(to: Float.self)) }
        if pfloats > 0 { f.fillParams(dst: params.contents().assumingMemoryBound(to: Float.self)) }
        let ncmd = Int(f.commandInts)
        if commands.count < ncmd { commands = [Int32](repeating: 0, count: ncmd * 3 / 2) }
        commands.withUnsafeMutableBufferPointer { f.fillCommands(dst: $0.baseAddress!) }

        // How deep the layers go, for the targets.
        var depth = 0
        var maxDepth = 0
        var i = 0
        while i < ncmd {
            let op = commands[i]
            if op == Op.layerBegin { depth += 1; maxDepth = max(maxDepth, depth) }
            if op == Op.layerEnd { depth -= 1 }
            i += 1 + Renderer.intsOf(op)
        }
        ensureTargets(width: width, height: height, layers: maxDepth)
        guard colorTargets.count > maxDepth else { return }

        var viewport = SIMD2<Float>(Float(width), Float(height))
        var scissor = MTLScissorRect(x: 0, y: 0, width: width, height: height)
        var level = 0

        func begin(_ k: Int, load: Bool) -> MTLRenderCommandEncoder? {
            let d = MTLRenderPassDescriptor()
            d.colorAttachments[0].texture = colorTargets[k]
            d.colorAttachments[0].loadAction = load ? .load : .clear
            d.colorAttachments[0].clearColor = k == 0 ? clear : MTLClearColor(red: 0, green: 0, blue: 0, alpha: 0)
            d.colorAttachments[0].storeAction = .store
            d.stencilAttachment.texture = stencilTargets[k]
            d.stencilAttachment.loadAction = load ? .load : .clear
            d.stencilAttachment.clearStencil = 0
            d.stencilAttachment.storeAction = .store
            guard let e = cb.makeRenderCommandEncoder(descriptor: d) else { return nil }
            e.setCullMode(.none)
            e.setFrontFacing(.clockwise)
            e.setScissorRect(scissor)
            e.setVertexBuffer(verts, offset: 0, index: 0)
            e.setVertexBytes(&viewport, length: MemoryLayout<SIMD2<Float>>.size, index: 1)
            e.setFragmentBuffer(params, offset: 0, index: 0)
            return e
        }

        guard var enc = begin(0, load: false) else { return }
        i = 0
        while i < ncmd {
            let op = commands[i]
            switch op {
            case Op.layerBegin:
                enc.endEncoding()
                level += 1
                guard let e = begin(level, load: false) else { return }
                enc = e
            case Op.layerEnd:
                enc.endEncoding()
                let layer = colorTargets[level]
                level -= 1
                guard let e = begin(level, load: true) else { return }
                enc = e
                var alpha = Float(commands[i + 1]) / 255
                enc.setScissorRect(MTLScissorRect(x: 0, y: 0, width: width, height: height))
                enc.setRenderPipelineState(composite)
                if let off = stencilState(op: St.off, read: 0, write: 0) { enc.setDepthStencilState(off) }
                enc.setFragmentTexture(layer, index: 0)
                enc.setFragmentBytes(&alpha, length: 4, index: 0)
                enc.drawPrimitives(type: .triangleStrip, vertexStart: 0, vertexCount: 4)
                enc.setScissorRect(scissor)
                enc.setFragmentBuffer(params, offset: 0, index: 0)
            case Op.scissor:
                let x = max(0, min(width, Int(commands[i + 1])))
                let y = max(0, min(height, Int(commands[i + 2])))
                let w = max(0, min(width - x, Int(commands[i + 3])))
                let h = max(0, min(height - y, Int(commands[i + 4])))
                scissor = MTLScissorRect(x: x, y: y, width: w, height: h)
                enc.setScissorRect(scissor)
            case Op.draw:
                var block = commands[i + 1]
                let blend = commands[i + 2]
                let page = Int(commands[i + 3])
                let smooth = commands[i + 4] != 0
                let first = Int(commands[i + 5])
                let count = Int(commands[i + 6])
                let stOp = commands[i + 7]
                let ref = commands[i + 8]
                let read = commands[i + 9]
                let write = commands[i + 10]
                if count > 0, scissor.width > 0, scissor.height > 0, let p = pipelines[blend], let ds = stencilState(op: stOp, read: read, write: write) {
                    enc.setRenderPipelineState(p)
                    enc.setDepthStencilState(ds)
                    enc.setStencilReferenceValue(UInt32(ref & 0xFF))
                    enc.setFragmentBytes(&block, length: 4, index: 1)
                    enc.setFragmentTexture(page >= 0 ? (pages[page] ?? blankTexture) : blankTexture, index: 0)
                    enc.setFragmentSamplerState(smooth ? linear : nearest, index: 0)
                    enc.drawPrimitives(type: .triangle, vertexStart: first, vertexCount: count)
                }
            default:
                break
            }
            i += 1 + Renderer.intsOf(op)
        }
        enc.endEncoding()

        // Resolve the frame's samples into the drawable (or the test's texture).
        let r = MTLRenderPassDescriptor()
        r.colorAttachments[0].texture = colorTargets[0]
        r.colorAttachments[0].loadAction = .load
        r.colorAttachments[0].storeAction = .multisampleResolve
        r.colorAttachments[0].resolveTexture = resolveTo
        cb.makeRenderCommandEncoder(descriptor: r)?.endEncoding()
    }

    /// Ints after each command code (GpuFrame.intsOf).
    static func intsOf(_ op: Int32) -> Int {
        switch op {
        case Op.layerBegin: return 0
        case Op.layerEnd: return 1
        case Op.scissor: return 4
        case Op.draw: return 10
        default: return 0
        }
    }

    // MARK: - On screen

    /// Draws [f] into [layer]'s next drawable, waiting for a free set of buffers first.
    func present(_ f: IosFrame, layer: CAMetalLayer) {
        inFlight.wait()
        // The uploads first: they reach the textures even when this frame can't be presented.
        upload(f, holdingSlot: true)
        guard let drawable = layer.nextDrawable(), let cb = queue.makeCommandBuffer() else {
            inFlight.signal()
            return
        }
        encode(f, into: cb, resolveTo: drawable.texture, clear: MTLClearColor(red: 0, green: 0, blue: 0, alpha: 1))
        let sem = inFlight
        cb.addCompletedHandler { [weak self] buffer in
            let ms = (buffer.gpuEndTime - buffer.gpuStartTime) * 1000
            DispatchQueue.main.async { self?.lastGpuMs = ms }
            sem.signal()
        }
        cb.present(drawable)
        cb.commit()
    }
}
