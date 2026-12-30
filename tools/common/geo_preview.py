"""Software renderer for GeckoLib (Bedrock 1.12) box-UV models, used for preview images.

It mirrors GeckoLib 4.x's own conventions (see BakedModelFactory / RenderUtil):
  * cube origin x -> -(origin.x + size.x), pivots x -> -x
  * bone/cube rotation -> (-rx, -ry, +rz) degrees, applied Z then Y then X
  * animation position x -> -x
  * box UV face regions and vertex order exactly as GeckoLib builds quads
  * entity rotation: Y by (180 - yaw); yaw 0 = facing +Z (south)
So a preview here matches what the game draws.

Needs numpy + Pillow.
"""
import json
import math

import numpy as np
from PIL import Image, ImageDraw


# ---------------------------------------------------------------- matrices
def _t(x, y, z):
    m = np.eye(4)
    m[:3, 3] = (x, y, z)
    return m


def _rx(a):
    c, s = math.cos(a), math.sin(a)
    return np.array([[1, 0, 0, 0], [0, c, -s, 0], [0, s, c, 0], [0, 0, 0, 1]], float)


def _ry(a):
    c, s = math.cos(a), math.sin(a)
    return np.array([[c, 0, s, 0], [0, 1, 0, 0], [-s, 0, c, 0], [0, 0, 0, 1]], float)


def _rz(a):
    c, s = math.cos(a), math.sin(a)
    return np.array([[c, -s, 0, 0], [s, c, 0, 0], [0, 0, 1, 0], [0, 0, 0, 1]], float)


def _rot_zyx(rx, ry, rz):
    # PoseStack.mulPose(Z), then Y, then X  ->  M = Rz * Ry * Rx
    return _rz(rz) @ _ry(ry) @ _rx(rx)


# ---------------------------------------------------------------- model
def load_geo(path):
    with open(path) as f:
        data = json.load(f)
    geo = data["minecraft:geometry"][0]
    desc = geo["description"]
    return geo["bones"], desc["texture_width"], desc["texture_height"]


def _cube_quads(cube, tex_w, tex_h):
    """Returns list of (4 vertices in model units [blocks], 4 uv pairs in pixels) like GeckoLib."""
    ox, oy, oz = cube["origin"]
    sx, sy, sz = cube["size"]
    inf = cube.get("inflate", 0) / 16.0
    o = np.array([-(ox + sx) / 16.0, oy / 16.0, oz / 16.0])
    s = np.array([sx, sy, sz]) / 16.0
    x0, y0, z0 = o - inf
    x1, y1, z1 = o + s + inf
    blb = (x0, y0, z0); brb = (x0, y0, z1); tlb = (x0, y1, z0); trb = (x0, y1, z1)
    tlf = (x1, y1, z0); trf = (x1, y1, z1); blf = (x1, y0, z0); brf = (x1, y0, z1)
    verts_by_face = {
        "west": [trb, tlb, blb, brb],
        "east": [tlf, trf, brf, blf],
        "north": [tlb, tlf, blf, blb],
        "south": [trf, trb, brb, brf],
        "up": [trb, trf, tlf, tlb],
        "down": [blb, blf, brf, brb],
    }
    if isinstance(cube["uv"], dict):
        # per-face UV: only the listed faces exist
        faces = {name: (verts_by_face[name], tuple(f["uv"]), tuple(f["uv_size"])) for name, f in cube["uv"].items()}
    else:
        u, v = cube["uv"]
        w, h, d = math.floor(sx), math.floor(sy), math.floor(sz)
        faces = {
            "west": (verts_by_face["west"], (u + d + w, v + d), (d, h)),
            "east": (verts_by_face["east"], (u, v + d), (d, h)),
            "north": (verts_by_face["north"], (u + d, v + d), (w, h)),
            "south": (verts_by_face["south"], (u + d + w + d, v + d), (w, h)),
            "up": (verts_by_face["up"], (u + d, v), (w, d)),
            "down": (verts_by_face["down"], (u + d + w, v + d), (w, -d)),
        }
    quads = []
    for verts, (fu, fv), (us, vs) in faces.values():
        # GeckoLib (non-mirrored): v0=(u+us, v) v1=(u, v) v2=(u, v+vs) v3=(u+us, v+vs)
        uvs = [(fu + us, fv), (fu, fv), (fu, fv + vs), (fu + us, fv + vs)]
        quads.append((np.array(verts, float), uvs))
    return quads


def _bone_matrices(bones, pose):
    """pose: {bone_name: {"rotation": [x,y,z] deg, "position": [x,y,z] px, "scale": [x,y,z]}} (animation values).
    Like GeckoLib's RenderUtil.prepMatrixForBone: position, then round the pivot: rotate, scale."""
    by_name = {b["name"]: b for b in bones}
    cache = {}

    def mat(name):
        if name in cache:
            return cache[name]
        b = by_name[name]
        parent = mat(b["parent"]) if b.get("parent") else np.eye(4)
        px, py, pz = b.get("pivot", [0, 0, 0])
        piv = np.array([-px, py, pz]) / 16.0
        brx, bry, brz = b.get("rotation", [0, 0, 0])
        a = pose.get(name, {})
        arx, ary, arz = a.get("rotation", [0, 0, 0])
        apx, apy, apz = a.get("position", [0, 0, 0])
        rx = math.radians(-brx) + math.radians(-arx)
        ry = math.radians(-bry) + math.radians(-ary)
        rz = math.radians(brz) + math.radians(arz)
        scale = np.diag([*a.get("scale", [1, 1, 1]), 1.0])
        m = parent @ _t(-apx / 16.0, apy / 16.0, apz / 16.0) @ _t(*piv) @ _rot_zyx(rx, ry, rz) @ scale @ _t(*-piv)
        cache[name] = m
        return m

    return {n: mat(n) for n in by_name}


# ---------------------------------------------------------------- render
def render(geo_path, tex_path, view_yaw=0.0, pose=None, px_per_block=128, size=(360, 420),
           background=(46, 44, 56), focus_y=None, glow_path=None, light=1.0, view_pitch=0.0):
    """Orthographic render. view_yaw 0 = looking at the model's front (degrees, orbiting).
    view_pitch: degrees the camera looks up at the model from below (negative: down from above).

    focus_y: model height (blocks) to put at the image centre; default stands the feet near the bottom.
    Lighting copies Minecraft's two fixed entity lights (0.4 ambient + 2 x 0.6 diffuse).
    light: how much of that the world's light lets through (1 = daylight, ~0.1 = darkness). glow_path: a glow map
    (same layout as the texture, its alpha how much each texel glows), drawn over it full-bright like the game's
    emissive layer (still with the directional shading, which the emissive shader keeps).
    """
    bones, tw, th = load_geo(geo_path)
    tex = np.asarray(Image.open(tex_path).convert("RGBA"), dtype=np.float32)
    glow = None if glow_path is None else np.asarray(Image.open(glow_path).convert("RGBA"), dtype=np.float32)
    mats = _bone_matrices(bones, pose or {})
    # entity yaw 0 faces +Z: GeckoLib applies Y rotation of (180 - 0)
    entity = _ry(math.radians(180.0))
    # camera sits on +Z looking toward -Z, orbiting by view_yaw
    cam = _rx(math.radians(-view_pitch)) @ _ry(math.radians(-view_yaw))
    W, H = size
    color = np.zeros((H, W, 3), np.float32)
    color[:] = background
    zbuf = np.full((H, W), -1e9, np.float32)
    cx = W / 2.0
    base = H - 30 if focus_y is None else H / 2.0 + focus_y * px_per_block
    lights = [np.array(v) / np.linalg.norm(v) for v in ((0.2, 1.0, -0.7), (-0.2, 1.0, 0.7))]

    for b in bones:
        world = entity @ mats[b["name"]]
        m = cam @ world
        for cube in b.get("cubes", []):
            for verts, uvs in _cube_quads(cube, tw, th):
                hv = np.c_[verts, np.ones(4)] @ m.T
                p = hv[:, :3]
                wv = (np.c_[verts, np.ones(4)] @ world.T)[:, :3]
                n = np.cross(wv[1] - wv[0], wv[3] - wv[0])
                nl = np.linalg.norm(n)
                if nl == 0:
                    continue
                n = n / nl
                # faces are double sided: light the side that faces the camera
                view_dir = cam[:3, :3].T @ np.array([0, 0, 1.0])
                if np.dot(n, view_dir) < 0:
                    n = -n
                shade = min(1.0, 0.4 + sum(0.6 * max(0.0, float(np.dot(n, l))) for l in lights))
                sx = cx + p[:, 0] * px_per_block
                sy = base - p[:, 1] * px_per_block
                depth = p[:, 2]
                uv = np.array(uvs, float)
                for tri in ((0, 1, 2), (0, 2, 3)):
                    _raster(color, zbuf, tex, sx[list(tri)], sy[list(tri)], depth[list(tri)], uv[list(tri)], shade,
                            glow, light)
    img = Image.fromarray(np.clip(color, 0, 255).astype(np.uint8), "RGB")
    return img


def _raster(color, zbuf, tex, xs, ys, zs, uv, shade, glow=None, light=1.0):
    H, W = zbuf.shape
    minx, maxx = int(max(0, math.floor(xs.min()))), int(min(W - 1, math.ceil(xs.max())))
    miny, maxy = int(max(0, math.floor(ys.min()))), int(min(H - 1, math.ceil(ys.max())))
    if minx > maxx or miny > maxy:
        return
    gx, gy = np.meshgrid(np.arange(minx, maxx + 1) + 0.5, np.arange(miny, maxy + 1) + 0.5)
    x0, x1, x2 = xs
    y0, y1, y2 = ys
    den = (y1 - y2) * (x0 - x2) + (x2 - x1) * (y0 - y2)
    if abs(den) < 1e-9:
        return
    w0 = ((y1 - y2) * (gx - x2) + (x2 - x1) * (gy - y2)) / den
    w1 = ((y2 - y0) * (gx - x2) + (x0 - x2) * (gy - y2)) / den
    w2 = 1 - w0 - w1
    eps = -1e-6
    inside = (w0 >= eps) & (w1 >= eps) & (w2 >= eps)
    if not inside.any():
        return
    z = w0 * zs[0] + w1 * zs[1] + w2 * zs[2]
    u = w0 * uv[0, 0] + w1 * uv[1, 0] + w2 * uv[2, 0]
    v = w0 * uv[0, 1] + w1 * uv[1, 1] + w2 * uv[2, 1]
    th, tw = tex.shape[:2]
    ui = np.clip(np.floor(u).astype(int), 0, tw - 1)
    vi = np.clip(np.floor(v).astype(int), 0, th - 1)
    texel = tex[vi, ui]
    region = zbuf[miny:maxy + 1, minx:maxx + 1]
    ok = inside & (texel[..., 3] >= 128) & (z > region)
    region[ok] = z[ok]
    out = texel[..., :3] * shade * light
    if glow is not None:
        g = glow[vi, ui]
        a = g[..., 3:4] / 255.0
        out = out * (1 - a) + g[..., :3] * shade * a
    color[miny:maxy + 1, minx:maxx + 1][ok] = out[ok]


def contact_sheet(images, labels, scale=1, background=(30, 29, 38)):
    w = sum(i.width for i in images)
    h = max(i.height for i in images) + 22
    sheet = Image.new("RGB", (w, h), background)
    d = ImageDraw.Draw(sheet)
    x = 0
    for img, label in zip(images, labels):
        sheet.paste(img, (x, 22))
        d.text((x + 6, 5), label, fill=(220, 220, 230))
        x += img.width
    if scale != 1:
        sheet = sheet.resize((sheet.width * scale, sheet.height * scale), Image.NEAREST)
    return sheet
