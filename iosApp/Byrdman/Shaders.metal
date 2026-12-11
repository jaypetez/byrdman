// The iOS backend's shaders (#33). They execute GpuFrame's triangles exactly as the JVM's software
// stand-in does (engine/src/jvmTest/.../draw/gpu/GpuSoftware.kt): keep the two in step. Vertices are
// 8 floats (x, y in pixels from the top left; u, v; premultiplied r, g, b, a); a draw's parameter block
// (GpuFrame.P_*) says which kind of fragment it is.

#include <metal_stdlib>
using namespace metal;

struct VOut {
    float4 position [[position]];
    float2 uv [[centroid_perspective]];
    float4 color;
};

struct Viewport {
    float width;
    float height;
};

vertex VOut vertexMain(uint vid [[vertex_id]],
                       const device float *v [[buffer(0)]],
                       constant Viewport &vp [[buffer(1)]]) {
    const device float *p = v + vid * 8;
    VOut o;
    o.position = float4(p[0] / vp.width * 2.0 - 1.0, 1.0 - p[1] / vp.height * 2.0, 0.0, 1.0);
    o.uv = float2(p[2], p[3]);
    o.color = float4(p[4], p[5], p[6], p[7]);
    return o;
}

// GpuFrame's parameter block layout.
constant int P_KIND = 0;
constant int P_HAS_FILTER = 1;
constant int P_FILTER = 2;
constant int P_GRAD_TYPE = 22;
constant int P_GRAD_TILE = 23;
constant int P_GRAD_STOPS = 24;
constant int P_GRAD_INV = 25;
constant int P_GRAD_GEOM = 31;
constant int P_GRAD_POS = 35;
constant int P_GRAD_COLORS = 43;

constant int KIND_SOLID = 0;
constant int KIND_SPRITE = 1;
constant int KIND_MASK = 2;
constant int KIND_GRADIENT = 3;

static float4 colorMatrix(const device float *m, float4 c) {
    float a = c.a;
    float r = a > 0.0 ? c.r / a : 0.0;
    float g = a > 0.0 ? c.g / a : 0.0;
    float b = a > 0.0 ? c.b / a : 0.0;
    float nr = clamp(m[0] * r + m[1] * g + m[2] * b + m[3] * a + m[4] / 255.0, 0.0, 1.0);
    float ng = clamp(m[5] * r + m[6] * g + m[7] * b + m[8] * a + m[9] / 255.0, 0.0, 1.0);
    float nb = clamp(m[10] * r + m[11] * g + m[12] * b + m[13] * a + m[14] / 255.0, 0.0, 1.0);
    float na = clamp(m[15] * r + m[16] * g + m[17] * b + m[18] * a + m[19] / 255.0, 0.0, 1.0);
    return float4(nr * na, ng * na, nb * na, na);
}

static float4 gradient(const device float *p, float2 pos) {
    const device float *inv = p + P_GRAD_INV;
    float gx = inv[0] * pos.x + inv[1] * pos.y + inv[2];
    float gy = inv[3] * pos.x + inv[4] * pos.y + inv[5];
    const device float *g = p + P_GRAD_GEOM;
    float t;
    if (int(p[P_GRAD_TYPE]) == 1) {
        float dx = g[2] - g[0];
        float dy = g[3] - g[1];
        float len2 = dx * dx + dy * dy;
        t = len2 <= 0.0 ? 0.0 : ((gx - g[0]) * dx + (gy - g[1]) * dy) / len2;
    } else {
        float r = g[2];
        t = r <= 0.0 ? 0.0 : sqrt((gx - g[0]) * (gx - g[0]) + (gy - g[1]) * (gy - g[1])) / r;
    }
    int tile = int(p[P_GRAD_TILE]);
    if (tile == 1) {
        t = t - floor(t);
    } else if (tile == 2) {
        float m = fmod(abs(t), 2.0);
        t = m > 1.0 ? 2.0 - m : m;
    } else {
        t = clamp(t, 0.0, 1.0);
    }
    int n = int(p[P_GRAD_STOPS]);
    const device float *stops = p + P_GRAD_POS;
    const device float *cols = p + P_GRAD_COLORS;
    int lo = 0;
    while (lo < n - 1 && t > stops[lo + 1]) lo++;
    int hi = min(lo + 1, n - 1);
    float span = stops[hi] - stops[lo];
    float f = (hi == lo || span <= 0.0) ? (t >= stops[hi] ? 1.0 : 0.0) : clamp((t - stops[lo]) / span, 0.0, 1.0);
    float4 a = float4(cols[lo * 4], cols[lo * 4 + 1], cols[lo * 4 + 2], cols[lo * 4 + 3]);
    float4 b = float4(cols[hi * 4], cols[hi * 4 + 1], cols[hi * 4 + 2], cols[hi * 4 + 3]);
    float4 c = a + (b - a) * f;
    return float4(c.rgb * c.a, c.a);
}

fragment float4 fragmentMain(VOut in [[stage_in]],
                             const device float *params [[buffer(0)]],
                             constant int &block [[buffer(1)]],
                             texture2d<float> page [[texture(0)]],
                             sampler s [[sampler(0)]]) {
    const device float *p = params + block;
    int kind = int(p[P_KIND]);
    if (kind == KIND_SOLID) return in.color;
    if (kind == KIND_SPRITE) {
        float4 c = page.sample(s, in.uv);
        if (p[P_HAS_FILTER] != 0.0) c = colorMatrix(p + P_FILTER, c);
        return c * in.color.a;
    }
    if (kind == KIND_MASK) {
        float m = page.sample(s, in.uv).a;
        return in.color * m;
    }
    if (kind == KIND_GRADIENT) return gradient(p, in.position.xy);
    return in.color;
}

// A layer composited onto the target under it: each sample of the layer, times the layer's alpha
// (GpuFrame.LAYER_END), source over, unclipped.
struct QuadOut {
    float4 position [[position]];
};

vertex QuadOut quadVertex(uint vid [[vertex_id]]) {
    float2 corners[4] = { float2(-1, -1), float2(1, -1), float2(-1, 1), float2(1, 1) };
    QuadOut o;
    o.position = float4(corners[vid], 0.0, 1.0);
    return o;
}

fragment float4 compositeFragment(QuadOut in [[stage_in]],
                                  uint sample [[sample_id]],
                                  texture2d_ms<float> layer [[texture(0)]],
                                  constant float &alpha [[buffer(0)]]) {
    return layer.read(uint2(in.position.xy), sample) * alpha;
}
