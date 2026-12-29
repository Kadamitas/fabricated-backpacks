"""Orthographic cuboid renderer for the project icon and local review."""
import math

from .artwork import Raster, rgb
from .catalog import ASSET, BODY_COLOR, TRIM_COLOR


def rotated_vertex(point, rotation):
    if not rotation:
        return point
    origin = rotation["origin"]
    p = [point[i] - origin[i] for i in range(3)]
    angle = math.radians(rotation["angle"])
    c, s = math.cos(angle), math.sin(angle)
    index = {"x": 0, "y": 1, "z": 2}[rotation["axis"]]
    first, second = ((1, 2), (2, 0), (0, 1))[index]
    p[first], p[second] = p[first] * c - p[second] * s, p[first] * s + p[second] * c
    return [p[i] + origin[i] for i in range(3)]


def vertices(element, face):
    a, b = element["from"], element["to"]
    x0, y0, z0 = a
    x1, y1, z1 = b
    corners = {
        "north": [(x1, y1, z0), (x0, y1, z0), (x0, y0, z0), (x1, y0, z0)],
        "south": [(x0, y1, z1), (x1, y1, z1), (x1, y0, z1), (x0, y0, z1)],
        "east": [(x1, y1, z1), (x1, y1, z0), (x1, y0, z0), (x1, y0, z1)],
        "west": [(x0, y1, z0), (x0, y1, z1), (x0, y0, z1), (x0, y0, z0)],
        "up": [(x0, y1, z0), (x1, y1, z0), (x1, y1, z1), (x0, y1, z1)],
        "down": [(x0, y0, z1), (x1, y0, z1), (x1, y0, z0), (x0, y0, z0)],
    }
    return [rotated_vertex(point, element.get("rotation")) for point in corners[face]]


def cross(a, b):
    return (a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0])


def render_model(model, rasters, azimuth=-30, elevation=20, size=160, body=BODY_COLOR, trim=TRIM_COLOR,
                 *, background="202C36", span=23, center=(8, 8, 8)):
    """Small orthographic Z-buffer rasterizer, reading the actual model's face UVs."""
    image = Raster(size, size, rgb(background) if isinstance(background, (str, int)) else background)
    depth = [-float("inf")] * (size * size)
    yaw, pitch = math.radians(azimuth), math.radians(elevation)
    scale = size / span
    facing = (math.sin(yaw) * math.cos(pitch), math.sin(pitch), -math.cos(yaw) * math.cos(pitch))
    right = (math.cos(yaw), 0, math.sin(yaw))
    up = (-math.sin(yaw) * math.sin(pitch), math.cos(pitch), math.cos(yaw) * math.sin(pitch))
    def project(point):
        local = [point[i] - center[i] for i in range(3)]
        return (size / 2 + sum(local[i] * right[i] for i in range(3)) * scale,
                size / 2 - sum(local[i] * up[i] for i in range(3)) * scale,
                sum(local[i] * facing[i] for i in range(3)))
    def triangle(points, uv, texture, tint, shade):
        (ax, ay, az), (bx, by, bz), (cx, cy, cz) = points
        denominator = (by - cy) * (ax - cx) + (cx - bx) * (ay - cy)
        if abs(denominator) < 1e-8:
            return
        x0, x1 = max(0, math.floor(min(ax, bx, cx))), min(size - 1, math.ceil(max(ax, bx, cx)))
        y0, y1 = max(0, math.floor(min(ay, by, cy))), min(size - 1, math.ceil(max(ay, by, cy)))
        for y in range(y0, y1 + 1):
            for x in range(x0, x1 + 1):
                px, py = x + .5, y + .5
                a = ((by - cy) * (px - cx) + (cx - bx) * (py - cy)) / denominator
                b = ((cy - ay) * (px - cx) + (ax - cx) * (py - cy)) / denominator
                c = 1 - a - b
                if min(a, b, c) < -1e-7:
                    continue
                z = az * a + bz * b + cz * c
                if z < depth[y * size + x] - 1e-6:
                    continue
                u = uv[0][0] * a + uv[1][0] * b + uv[2][0] * c
                v = uv[0][1] * a + uv[1][1] * b + uv[2][1] * c
                pixel = texture.at(min(15, int(u)), min(15, int(v)))
                if not pixel[3]:
                    continue
                color = tuple(max(0, min(255, int(pixel[i] * tint[i] / 255 * shade))) for i in range(3)) + (255,)
                image.put(x, y, color)
                depth[y * size + x] = z
    for element in model["elements"]:
        for face_name, face in element["faces"].items():
            points = vertices(element, face_name)
            edge1 = [points[1][i] - points[0][i] for i in range(3)]
            edge2 = [points[2][i] - points[0][i] for i in range(3)]
            normal = cross(edge1, edge2)
            length = math.sqrt(sum(v * v for v in normal))
            normal = [v / length for v in normal]
            # Winding above is clockwise from outside, so its normal is inward.
            normal = [-v for v in normal]
            if sum(normal[i] * facing[i] for i in range(3)) <= 0:
                continue
            resource = model["textures"][face["texture"].removeprefix("#")]
            texture = rasters[f"{ASSET}/textures/{resource.split(':', 1)[1]}.png"]
            tint = rgb(body if face.get("tintindex") == 0 else trim) if "tintindex" in face else (255, 255, 255, 255)
            shade = .72 + .28 * max(0, normal[1] * .8 + normal[0] * -.3 + normal[2] * -.5)
            u0, v0, u1, v1 = face["uv"]
            uv = [(u0, v0), (u1, v0), (u1, v1), (u0, v1)]
            projected = [project(p) for p in points]
            for order in ((0, 1, 2), (0, 2, 3)):
                triangle([projected[i] for i in order], [uv[i] for i in order], texture, tint, shade)
    return image


def project_icon(rasters, models, scale=4):
    """An original square publishing icon rendered from the actual closed gold model.

    Work at 128px and enlarge exact pixel clusters: the silhouette stays crisp in
    launcher listings, while the production UVs, cuboids and material colors remain visible.
    This is branding artwork, not evidence of a Minecraft client run.
    """
    image = Raster(128, 128)
    shadow, light = rgb("09212E"), rgb("218E88")
    for y in range(128):
        for x in range(128):
            # A few deliberate color bands keep the background quiet at small sizes.
            distance = math.sqrt(((x - 60) / 81) ** 2 + ((y - 49) / 74) ** 2)
            strength = math.floor(max(0, 1 - distance) * 6) / 6
            image.put(x, y, tuple(round(shadow[c] + (light[c] - shadow[c]) * strength) for c in range(3)) + (255,))
    # Gold glints sit well outside the strap and clasp silhouette at launcher size.
    for x, y, radius in ((19, 21, 5), (29, 14, 2), (111, 100, 4), (116, 89, 2)):
        image.line(x - radius, y, x + radius, y, "E0AD59")
        image.line(x, y - radius, x, y + radius, "E0AD59")
        if radius >= 4:
            image.rect(x - 1, y - 1, x + 2, y + 2, "FFE79C")
        image.put(x, y, "FFFBDD")
    model = models[f"{ASSET}/models/block/gold_backpack_closed.json"]
    pack = render_model(model, rasters, -28, 20, 112, 0xE58D45, 0x583532,
                        background=(0, 0, 0, 0), span=18.5, center=(8, 7.5, 8))
    occupied = [(x + 8, y + 6) for y in range(pack.height) for x in range(pack.width) if pack.at(x, y)[3]]
    if not occupied or min(x for x, _ in occupied) < 10 or max(x for x, _ in occupied) > 118 \
            or min(y for _, y in occupied) < 10 or max(y for _, y in occupied) > 118:
        raise ValueError("The project icon's production model must fit within its safe margin")
    for x, y in occupied:
        image.put(x + 2, y + 3, "0B2328")
    for x, y in occupied:
        for dx, dy in ((-1, 0), (1, 0), (0, -1), (0, 1)):
            image.put(x + dx, y + dy, "0A2227")
    image.paste(pack, 8, 6)
    if scale == 1:
        return image
    result = Raster(128 * scale, 128 * scale)
    result.paste(image, 0, 0, scale)
    return result
