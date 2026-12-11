import XCTest
import Metal
import UIKit
import ByrdmanEngine
@testable import Byrdman

/// The Metal backend against the golden frames (#33): every scene the JVM's reference backend drew
/// (engine/src/jvmTest/resources/golden) is drawn here by the app's Renderer offscreen, read back and
/// compared within the anti-aliasing tolerance (GoldenDiff, the same check the JVM's software stand-in
/// passes). What was drawn is attached to the test results, for CI to upload.
final class GoldenFrameTests: XCTestCase {
    private var renderer: Renderer!
    private let goldens = IosGoldens()

    override func setUpWithError() throws {
        let device = try XCTUnwrap(MTLCreateSystemDefaultDevice())
        renderer = try XCTUnwrap(Renderer(device: device))
    }

    /// Scene [i] drawn by Metal: premultiplied BGRA, row by row.
    private func draw(_ i: Int, extraRect: Bool = false) throws -> (pixels: [Int32], width: Int, height: Int) {
        goldens.build(i: Int32(i), extraRect: extraRect)
        let w = Int(goldens.width(i: Int32(i)))
        let h = Int(goldens.height(i: Int32(i)))
        let d = MTLTextureDescriptor.texture2DDescriptor(pixelFormat: renderer.colorFormat, width: w, height: h, mipmapped: false)
        d.usage = [.renderTarget, .shaderRead]
        d.storageMode = .private
        let target = try XCTUnwrap(renderer.device.makeTexture(descriptor: d))
        let readBack = try XCTUnwrap(renderer.device.makeBuffer(length: w * h * 4, options: .storageModeShared))
        let cb = try XCTUnwrap(renderer.queue.makeCommandBuffer())
        renderer.encode(goldens.gpu, into: cb, resolveTo: target, clear: MTLClearColor(red: 0, green: 0, blue: 0, alpha: 0))
        let blit = try XCTUnwrap(cb.makeBlitCommandEncoder())
        blit.copy(from: target, sourceSlice: 0, sourceLevel: 0, sourceOrigin: MTLOrigin(x: 0, y: 0, z: 0),
                  sourceSize: MTLSize(width: w, height: h, depth: 1), to: readBack, destinationOffset: 0,
                  destinationBytesPerRow: w * 4, destinationBytesPerImage: w * h * 4)
        blit.endEncoding()
        cb.commit()
        cb.waitUntilCompleted()
        XCTAssertNil(cb.error, "the GPU failed: \(String(describing: cb.error))")
        let p = readBack.contents().assumingMemoryBound(to: Int32.self)
        return (Array(UnsafeBufferPointer(start: p, count: w * h)), w, h)
    }

    private func goldenFile(_ name: String) throws -> String {
        let bundle = Bundle(for: GoldenFrameTests.self)
        return try XCTUnwrap(bundle.path(forResource: name, ofType: "png", inDirectory: "golden"), "no golden \(name).png in the test bundle")
    }

    private func attach(_ px: [Int32], _ w: Int, _ h: Int, name: String) {
        var data = px
        let image: UIImage? = data.withUnsafeMutableBytes { raw -> UIImage? in
            let info = CGImageAlphaInfo.premultipliedFirst.rawValue | CGBitmapInfo.byteOrder32Little.rawValue
            guard let ctx = CGContext(data: raw.baseAddress, width: w, height: h, bitsPerComponent: 8, bytesPerRow: w * 4,
                                      space: CGColorSpaceCreateDeviceRGB(), bitmapInfo: info),
                  let cg = ctx.makeImage() else { return nil }
            return UIImage(cgImage: cg)
        }
        guard let png = image?.pngData() else { return }
        let a = XCTAttachment(data: png, uniformTypeIdentifier: "public.png")
        a.name = "golden-\(name).png"
        a.lifetime = .keepAlways
        add(a)
    }

    private func compare(_ px: [Int32], _ w: Int, _ h: Int, golden: String) -> Bool {
        var copy = px
        return copy.withUnsafeMutableBufferPointer { goldens.compare(pixels: $0.baseAddress!, width: Int32(w), height: Int32(h), goldenFile: golden) }
    }

    func testEveryGoldenSceneMatchesTheReferenceWithinTolerance() throws {
        var failed: [String] = []
        var report: [String] = []
        for i in 0..<Int(goldens.count) {
            let name = goldens.name(i: Int32(i))
            let (px, w, h) = try draw(i)
            let ok = compare(px, w, h, golden: try goldenFile(name))
            report.append("\(name): \(goldens.lastResult)")
            if !ok { failed.append("\(name): \(goldens.lastResult)") }
            attach(px, w, h, name: name)
        }
        let text = XCTAttachment(string: report.joined(separator: "\n"))
        text.name = "golden-report.txt"
        text.lifetime = .keepAlways
        add(text)
        print(report.joined(separator: "\n"))
        XCTAssertEqual(failed, [], "Metal frames differ from the goldens")
    }

    func testACommandDrawnWrongFailsTheComparison() throws {
        // stage-1-2 with one 10 x 10 magenta square more: the tolerance must not forgive it.
        let i = try XCTUnwrap((0..<Int(goldens.count)).first { goldens.name(i: Int32($0)) == "stage-1-2" })
        let golden = try goldenFile("stage-1-2")
        let (good, w, h) = try draw(i)
        XCTAssertTrue(compare(good, w, h, golden: golden), goldens.lastResult)
        let (bad, _, _) = try draw(i, extraRect: true)
        XCTAssertFalse(compare(bad, w, h, golden: golden), "an extra square passed: \(goldens.lastResult)")
        // Failed for the right reason: the patch is the square, not something else drawn wrong.
        XCTAssertTrue(goldens.lastSolidWithin(left: 100, top: 100, right: 110, bottom: 110), goldens.lastResult)
    }
}
