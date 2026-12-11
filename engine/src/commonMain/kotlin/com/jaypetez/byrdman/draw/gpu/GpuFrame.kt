package com.jaypetez.byrdman.draw.gpu

/**
 * One frame for a GPU (#33): the [com.jaypetez.byrdman.draw.DrawList] turned into triangles a Metal
 * backend draws as they are, with no geometry left to work out. [GpuBuilder] writes it; the iOS app
 * copies the three arrays into its own buffers once a frame and walks [cmds].
 *
 * - [verts]: [VERTEX_FLOATS] floats a vertex: x, y (target pixels, y down), u, v (the atlas page,
 *   0 to 1), then the colour r, g, b, a (premultiplied, 0 to 1). Three vertices a triangle.
 * - [cmds]: an op code, then its ints (see each op). Draws name a range of vertices.
 * - [params]: blocks of [BLOCK] floats, one for each kind of fill a draw uses (solid, sprite, mask,
 *   a sprite through a colour filter, a gradient); a draw names its block.
 *
 * Nothing here is allocated per frame once the arrays have grown to a busy frame's size.
 */
class GpuFrame {
    var verts = FloatArray(1 shl 15)
        private set
    var vertFloats = 0
        private set
    var cmds = IntArray(2048)
        private set
    var cmdCount = 0
        private set
    var params = FloatArray(BLOCK * 32)
        private set
    var paramFloats = 0
        private set

    /** The target's size in pixels. */
    var width = 0
        private set
    var height = 0
        private set

    /** Vertices written so far. */
    val vertexCount: Int get() = vertFloats / VERTEX_FLOATS

    internal fun reset(width: Int, height: Int) {
        this.width = width
        this.height = height
        vertFloats = 0
        cmdCount = 0
        paramFloats = 0
        writeFixedBlocks()
    }

    private fun writeFixedBlocks() {
        // Block 0: a plain colour; 1: a sprite; 2: an alpha mask in the vertex colour.
        for (k in 0 until FIXED_BLOCKS) {
            val b = newBlock()
            params[b + P_KIND] = k.toFloat()
        }
    }

    /** A new zeroed block; returns where it starts in [params]. */
    internal fun newBlock(): Int {
        if (paramFloats + BLOCK > params.size) params = params.copyOf(params.size * 2)
        val at = paramFloats
        for (k in 0 until BLOCK) params[at + k] = 0f
        paramFloats += BLOCK
        return at
    }

    internal fun cmd(v: Int) {
        if (cmdCount == cmds.size) cmds = cmds.copyOf(cmds.size * 2)
        cmds[cmdCount++] = v
    }

    /** Room for [n] more vertices. */
    internal fun ensureVerts(n: Int) {
        val need = vertFloats + n * VERTEX_FLOATS
        if (need > verts.size) {
            var size = verts.size * 2
            while (size < need) size *= 2
            verts = verts.copyOf(size)
        }
    }

    internal fun vertex(x: Float, y: Float, u: Float, v: Float, r: Float, g: Float, b: Float, a: Float) {
        val vs = verts
        var i = vertFloats
        vs[i++] = x
        vs[i++] = y
        vs[i++] = u
        vs[i++] = v
        vs[i++] = r
        vs[i++] = g
        vs[i++] = b
        vs[i++] = a
        vertFloats = i
    }

    companion object {
        const val VERTEX_FLOATS = 8

        /** Floats a parameter block. */
        const val BLOCK = 80

        /** The blocks every frame starts with: solid, sprite, mask (in that order). */
        const val FIXED_BLOCKS = 3

        /** Where the fixed blocks start in params (a draw names a block by where it starts). */
        const val BLOCK_SOLID = 0
        const val BLOCK_SPRITE = BLOCK
        const val BLOCK_MASK = 2 * BLOCK

        // Ops, with the ints after each.
        /** No ints. Draws go to a new transparent layer the size of the target (Android's saveLayer). */
        const val LAYER_BEGIN = 1
        /** i: alpha (0-255). The layer is drawn onto the one under it at that alpha, unclipped; draws go there again. */
        const val LAYER_END = 2
        /** i: left, top, width, height in target pixels (already inside the target). */
        const val SCISSOR = 3
        /**
         * i: block (where it starts in params), blend ([BLEND_SRC_OVER] and the rest), atlas page (-1 none),
         * smooth sampling (0/1), first vertex, vertex count, stencil op ([ST_OFF] and the rest), stencil
         * reference, stencil read mask, stencil write mask.
         */
        const val DRAW = 4

        /** Ints after each op. */
        fun intsOf(op: Int): Int = when (op) {
            LAYER_BEGIN -> 0
            LAYER_END -> 1
            SCISSOR -> 4
            DRAW -> 10
            else -> error("unknown op $op")
        }

        // Blend modes.
        const val BLEND_SRC_OVER = 0
        /** Porter-Duff DST_OUT: what is there loses the source's alpha (the darkness's lantern). */
        const val BLEND_DST_OUT = 1
        /** No colour written: a stencil pass. */
        const val BLEND_NONE = 2

        // Stencil ops. Bit 0x80 is the clip (a clipPath); bits 0x7F hold a shape's winding or its leaves.
        /** Stencil ignored. */
        const val ST_OFF = 0
        /** Drawn where (stencil & read) == ref; stencil kept. */
        const val ST_EQUAL = 1
        /** Front faces increment (wrapping), back faces decrement: a non-zero winding count. Colour off. */
        const val ST_WINDING = 2
        /** Each face inverts the write-mask bits: an even-odd leaf of a boolean path. Colour off. */
        const val ST_INVERT = 3
        /** Each face writes ref to the write-mask bits (a stroke's union). Colour off. */
        const val ST_SET = 4
        /** Drawn where ref < (stencil & read), then the write-mask bits are zeroed: a cover pass. */
        const val ST_COVER = 5
        /** Write-mask bits zeroed everywhere drawn. Colour off. */
        const val ST_CLEAR = 6
        /** Where ref < (stencil & read), the write-mask bits are inverted: sets the clip bit. Colour off. */
        const val ST_CLIP_SET = 7
        /** Where (stencil & read) == ref, the write-mask bits are zeroed: a clip inside a clip keeps only their overlap. Colour off. */
        const val ST_CLIP_AND = 8

        const val CLIP_BIT = 0x80
        const val LOW_BITS = 0x7F

        // A block's floats.
        /** 0 solid (the vertex colour), 1 sprite (texel × vertex alpha), 2 mask (vertex colour × texel alpha), 3 gradient. */
        const val P_KIND = 0
        /** 1 when [P_FILTER] holds a colour matrix for the sprite. */
        const val P_HAS_FILTER = 1
        /** 20 floats: a 4×5 colour matrix as Android's ColorMatrix (rows r, g, b, a; offsets 0-255). */
        const val P_FILTER = 2
        /** 1 linear, 2 radial. */
        const val P_GRAD_TYPE = 22
        /** 0 clamp, 1 repeat, 2 mirror. */
        const val P_GRAD_TILE = 23
        const val P_GRAD_STOPS = 24
        /** 6 floats a..f: the gradient's point for target pixel (x, y) is (a·x + b·y + c, d·x + e·y + f). */
        const val P_GRAD_INV = 25
        /** Linear: x0, y0, x1, y1. Radial: cx, cy, radius, 0. */
        const val P_GRAD_GEOM = 31
        /** [MAX_STOPS] positions. */
        const val P_GRAD_POS = 35
        /** [MAX_STOPS] colours, r g b a each, not premultiplied (0-1), the paint's alpha already in a. */
        const val P_GRAD_COLORS = 43
        const val MAX_STOPS = 8

        const val KIND_SOLID = 0
        const val KIND_SPRITE = 1
        const val KIND_MASK = 2
        const val KIND_GRADIENT = 3
    }
}
