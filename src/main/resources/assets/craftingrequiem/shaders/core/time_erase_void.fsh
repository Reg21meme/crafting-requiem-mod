#version 150

// King Crimson's Time Erase, as its user sees it: the finished world (a copy of its colour and depth)
// darkened and pushed toward purple, black ink on the edges of the blocks and around everything, and
// beyond Dissolve blocks the world crumbles away, block by block, into a starry purple space. The sky is
// all space. Amount fades the whole effect in and out.

uniform sampler2D Sampler0; // the world's colour
uniform sampler2D Sampler1; // the world's depth

uniform mat4 InvProjMat;
uniform mat4 InvViewMat;
uniform vec3 CameraPos;     // wrapped to 1024 blocks, so the block grid stays exact
uniform float Time;
uniform float Amount;
uniform float Dissolve;

uniform vec4 GradeColor;
uniform vec4 InkColor;
uniform vec4 SpaceColor;
uniform vec4 NebulaColor;
uniform vec4 NebulaRedColor;
uniform vec4 StarPinkColor;
uniform vec4 StarBlueColor;

in vec2 texCoord;

out vec4 fragColor;

// ------------------------------------------------------------------ noise

float hash13(vec3 p) {
    p = fract(p * 0.1031);
    p += dot(p, p.zyx + 31.32);
    return fract((p.x + p.y) * p.z);
}

vec3 hash33(vec3 p) {
    p = fract(p * vec3(0.1031, 0.1030, 0.0973));
    p += dot(p, p.yxz + 33.33);
    return fract((p.xxy + p.yxx) * p.zyx);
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

float fbm(vec3 p) {
    float sum = 0.0;
    float amp = 0.5;
    for (int i = 0; i < 5; i++) {
        sum += amp * noise(p);
        p = p * 2.03 + vec3(1.7, 9.2, 3.1);
        amp *= 0.5;
    }
    return sum;
}

// ------------------------------------------------------------------ space

// One layer of stars: at most one per cell of a grid around the camera, seen along dir.
// Returns the light of the star (if any) in this pixel's cell.
vec3 starLayer(vec3 dir, float scale, float density, float size, float seed, bool glare) {
    vec3 p = dir * scale;
    float pixel = max(length(fwidth(p)), 1e-4);   // one pixel, in cells (derivatives before any branch)
    vec3 cell = floor(p);
    vec3 h = hash33(cell + seed);
    if (h.x > density) {
        return vec3(0.0);
    }
    vec3 star = normalize(cell + 0.25 + 0.5 * hash33(cell + seed + 7.0));
    vec3 offset = (dir - star) * scale;           // in cells, around the star
    float radius = max(size * (0.5 + h.y), pixel * 0.9);
    float d = length(offset);
    float light = smoothstep(radius, 0.0, d);
    light += 0.35 * exp(-d / (radius * 2.5));     // a soft halo
    if (glare) {
        // a four-point glare: arms along the world's horizontal and vertical around the star
        vec3 side = normalize(cross(star, vec3(0.0, 1.0, 0.0)) + 1e-5);
        vec3 up = cross(side, star);
        float x = abs(dot(offset, side));
        float y = abs(dot(offset, up));
        float arms = exp(-x / (pixel * 1.2) - y / (radius * 9.0)) + exp(-y / (pixel * 1.2) - x / (radius * 9.0));
        light += arms * 0.9;
    }
    float twinkle = 0.55 + 0.45 * sin(Time * (1.5 + 4.0 * h.y) + h.z * 40.0);
    vec3 tint = mix(StarPinkColor.rgb, StarBlueColor.rgb, step(0.5, h.z));
    vec3 colour = mix(tint, vec3(1.0), 0.45 * smoothstep(radius, 0.0, d));
    return colour * light * twinkle;
}

vec3 space(vec3 dir) {
    float n = fbm(dir * 2.2 + vec3(0.0, 0.0, Time * 0.015));
    float red = fbm(dir * 3.4 + vec3(11.0, 3.0, -Time * 0.01));
    float dust = fbm(dir * 6.0 + 23.0);
    vec3 colour = SpaceColor.rgb;
    colour += NebulaColor.rgb * smoothstep(0.35, 0.85, n) * 1.5;
    colour += NebulaRedColor.rgb * smoothstep(0.55, 0.9, red) * 0.9;
    colour *= 0.6 + 0.7 * smoothstep(0.3, 0.75, dust);
    colour += starLayer(dir, 190.0, 0.06, 0.10, 0.0, false) * 0.7;
    colour += starLayer(dir, 110.0, 0.07, 0.12, 31.0, false);
    colour += starLayer(dir, 17.0, 0.08, 0.025, 57.0, true) * 1.4;
    return colour;
}

// ------------------------------------------------------------------ the world

// The point under a screen position, relative to the camera.
vec3 relativePos(vec2 uv, float depth) {
    vec4 view = InvProjMat * vec4(uv * 2.0 - 1.0, depth * 2.0 - 1.0, 1.0);
    view /= view.w;
    return (InvViewMat * vec4(view.xyz, 1.0)).xyz;
}

float distanceAt(vec2 uv) {
    float depth = texture(Sampler1, uv).r;
    return depth >= 1.0 ? 1e6 : length(relativePos(uv, depth));
}

void main() {
    vec4 world = texture(Sampler0, texCoord);
    float depth = texture(Sampler1, texCoord).r;
    vec3 rel = relativePos(texCoord, depth);
    vec3 dir = normalize(rel);
    vec3 pos = rel + CameraPos;
    float pixelWidth = length(fwidth(pos)); // derivatives before any branch
    vec3 colour = space(dir);

    if (depth < 1.0) {
        float dist = length(rel);
        vec3 block = floor(pos + dir * 0.02); // just behind the surface: the block it belongs to
        float blockDist = length((block + 0.5 - CameraPos).xz);
        float crumble = Dissolve + (hash13(block) - 0.5) * 8.0;
        if (blockDist < crumble) {
            // grade: darker, less colour, purple
            float lum = dot(world.rgb, vec3(0.299, 0.587, 0.114));
            vec3 graded = mix(world.rgb, vec3(lum), 0.55) * GradeColor.rgb * 0.9;

            // ink on block edges: the surface lies on a whole-block plane and another axis is near a line too
            vec3 f = abs(fract(pos + 0.5) - 0.5);
            float lo = min(f.x, min(f.y, f.z));
            float hi = max(f.x, max(f.y, f.z));
            float mid = f.x + f.y + f.z - lo - hi;
            float tolerance = 0.004 + dist * 0.0015;
            float onPlane = 1.0 - smoothstep(tolerance, tolerance * 2.0, lo);
            float width = clamp(pixelWidth * 1.3, 0.025, 0.09);
            float ink = onPlane * (1.0 - smoothstep(width * 0.5, width, mid));

            // ink around things standing in front of something farther away
            vec2 texel = 1.0 / vec2(textureSize(Sampler1, 0));
            float jump = 1.0 + dist * 0.1;
            float far = max(max(distanceAt(texCoord + vec2(texel.x, 0.0)), distanceAt(texCoord - vec2(texel.x, 0.0))),
                            max(distanceAt(texCoord + vec2(0.0, texel.y)), distanceAt(texCoord - vec2(0.0, texel.y))));
            ink = max(ink, step(jump, far - dist));
            ink *= 1.0 - smoothstep(18.0, 30.0, dist);
            graded = mix(graded, InkColor.rgb, ink * InkColor.a);

            // the blocks about to crumble glow faintly pink
            float rim = smoothstep(crumble - 2.5, crumble, blockDist);
            colour = mix(graded, StarPinkColor.rgb * 0.5, rim * 0.35);
        }
    }
    fragColor = vec4(mix(world.rgb, colour, clamp(Amount, 0.0, 1.0)), 1.0);
}
