#version 150

// King Crimson's aura on the screen, for Time Erase:
//  - a band that sweeps across the whole screen from left to right (Sweep: its leading and trailing edge,
//    in screen widths), with jagged tongues reaching ahead and trailing behind, light pink at its edges
//    and deep crimson inside, streaked along its motion;
//  - a thin border of jagged tongues reaching in from every screen edge (Coverage: how far, in screen
//    heights), dark crimson at the edge, hot pink, then a light pink rim on each tongue.
// Both have dark speckles and flicker.

uniform float Time;
uniform float Coverage;
uniform vec2 Sweep;
uniform vec2 ScreenSize;
uniform vec4 RootColor;
uniform vec4 HotColor;
uniform vec4 TipColor;
uniform vec4 SpeckleColor;

in vec2 texCoord;

out vec4 fragColor;

float hash13(vec3 p) {
    p = fract(p * 0.1031);
    p += dot(p, p.zyx + 31.32);
    return fract((p.x + p.y) * p.z);
}

float noise(vec3 p) {
    vec3 i = floor(p);
    vec3 f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    return mix(mix(mix(hash13(i), hash13(i + vec3(1, 0, 0)), f.x),
                   mix(hash13(i + vec3(0, 1, 0)), hash13(i + vec3(1, 1, 0)), f.x), f.y),
               mix(mix(hash13(i + vec3(0, 0, 1)), hash13(i + vec3(1, 0, 1)), f.x),
                   mix(hash13(i + vec3(0, 1, 1)), hash13(i + vec3(1, 1, 1)), f.x), f.y), f.z);
}

// sharp peaks (0..1) along a line: the tongues
float tongues(vec3 p) {
    float n = 0.5 * noise(p) + 0.3 * noise(p * 2.7 + 7.0) + 0.2 * noise(p * 6.9 + 3.0);
    return pow(1.0 - abs(2.0 * n - 1.0), 3.0);
}

void main() {
    vec2 p = texCoord * ScreenSize;
    float height = ScreenSize.y;
    float px = 1.0 / height;
    vec2 q = p / height; // in screen heights
    float speckle = step(0.82, noise(vec3(q * 85.0, Time * 2.0)));

    // ---- the border
    vec4 border = vec4(0.0);
    float d = min(min(p.x, ScreenSize.x - p.x), min(p.y, ScreenSize.y - p.y)) / height; // 0 at the nearest edge
    if (Coverage > 0.0 && d < Coverage + 2.0 * px) {
        // around the screen: noise on a circle, so the tongues join up all the way round
        vec2 c = (p - ScreenSize * 0.5) / height;
        float angle = atan(c.y, c.x);
        vec2 ring = vec2(cos(angle), sin(angle));
        float reach = Coverage * (0.3 + 0.7 * tongues(vec3(ring * 4.0, Time * 1.1)));
        float t = clamp(d / max(reach, px), 0.0, 1.0); // 0 at the screen edge, 1 at the tongue's tip
        vec3 colour = t < 0.55 ? mix(RootColor.rgb, HotColor.rgb, t / 0.55) : mix(HotColor.rgb, TipColor.rgb, (t - 0.55) / 0.45);
        colour = mix(colour, TipColor.rgb, smoothstep(reach - 5.0 * px, reach - 1.0 * px, d) * 0.8); // bright rim
        colour = mix(colour, SpeckleColor.rgb, speckle * (1.0 - smoothstep(0.6, 0.9, t)) * 0.85);
        float alpha = mix(0.92, 0.7, t) * (1.0 - smoothstep(reach - px, reach + px, d));
        border = vec4(colour, alpha);
    }

    // ---- the sweep
    vec4 band = vec4(0.0);
    float u = texCoord.x; // in screen widths
    float upx = 1.0 / ScreenSize.x;
    if (u > Sweep.y - 0.2 && u < Sweep.x + 0.2) {
        float lead = Sweep.x - 0.08 + 0.16 * tongues(vec3(q.y * 5.0, Time * 2.3, 1.0));   // tongues reach ahead...
        float trail = Sweep.y + 0.08 - 0.16 * tongues(vec3(q.y * 5.0, Time * 2.3, 9.0));  // ...and trail behind
        float inside = smoothstep(trail - upx, trail + upx, u) * (1.0 - smoothstep(lead - upx, lead + upx, u));
        if (inside > 0.0) {
            float depth = clamp(min(u - trail, lead - u) / 0.22, 0.0, 1.0); // 0 at its edges, 1 deep inside
            vec3 colour = mix(TipColor.rgb, HotColor.rgb, smoothstep(0.0, 0.3, depth));
            colour = mix(colour, RootColor.rgb, smoothstep(0.45, 1.0, depth) * 0.55);
            // streaks along its motion
            float streak = noise(vec3(q.y * 70.0, u * 3.0 - Time * 6.0, 5.0));
            colour *= 0.82 + 0.36 * streak;
            float sparse = step(0.88, noise(vec3(q * 85.0, Time * 2.0))); // fewer than the border: it fills the screen
            colour = mix(colour, SpeckleColor.rgb, sparse * smoothstep(0.2, 0.6, depth) * 0.85);
            band = vec4(colour, inside * mix(0.9, 1.0, smoothstep(0.0, 0.3, depth)));
        }
    }

    // the band over the border
    float alpha = band.a + border.a * (1.0 - band.a);
    if (alpha < 0.002) {
        discard;
    }
    vec3 colour = (band.rgb * band.a + border.rgb * border.a * (1.0 - band.a)) / alpha;
    fragColor = vec4(colour, alpha);
}
