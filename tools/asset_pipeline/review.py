"""Offline review of the same geometry and textures emitted by the generator."""
import json
import math

from . import automation
from .artwork import Raster, backpack_model, flap_parts, lettering, rgb
from .catalog import ASSET, BODY_COLOR, CONVERSIONS, PROJECT_ICON, ROOT, TIERS, TRIM_COLOR, read_upgrade_ids
from .render import render_model


def review_images(rasters, models):
    output = ROOT / "build/reports/asset-audit"
    output.mkdir(parents=True, exist_ok=True)
    sheet = Raster(len(TIERS) * 170 + 20, 4 * 190 + 55, rgb("16212B"))
    lettering(sheet, "FABRICATED BACKPACKS - PRODUCTION MODEL REVIEW", 15, 12, "E3C69E", 2)
    views = ((-30, 20, False, BODY_COLOR, TRIM_COLOR, "FRONT"), (155, 20, False, BODY_COLOR, TRIM_COLOR, "BACK"),
             (-35, 30, True, BODY_COLOR, TRIM_COLOR, "OPEN"), (-35, 20, False, 0x547F96, 0xDCC79A, "DYED"))
    for row, (yaw, pitch, opened, body, trim, label) in enumerate(views):
        for column, tier in enumerate(TIERS):
            model = models[f"{ASSET}/models/block/{tier.item}_{'open' if opened else 'closed'}.json"]
            render = render_model(model, rasters, yaw, pitch, 160, body, trim)
            sheet.paste(render, 15 + column * 170, 43 + row * 190)
            lettering(sheet, f"{tier.material} {label}", 15 + column * 170, 210 + row * 190, "D6D6C9")
    (output / "backpack-models.png").write_bytes(sheet.png())
    # Face views deliberately include underneath and top to expose missing faces.
    faces = Raster(6 * 164 + 20, 200, rgb("16212B"))
    for column, (yaw, pitch, label) in enumerate(((0, 0, "NORTH"), (90, 0, "EAST"), (180, 0, "SOUTH"), (-90, 0, "WEST"), (0, 89.99, "TOP"), (0, -89.99, "BOTTOM"))):
        faces.paste(render_model(models[f"{ASSET}/models/block/backpack_closed.json"], rasters, yaw, pitch, 154), 10 + column * 164, 12)
        lettering(faces, label, 15 + column * 164, 178)
    (output / "backpack-six-faces.png").write_bytes(faces.png())
    animation = Raster(5 * 170 + 20, 230, rgb("16212B"))
    lettering(animation, "ORIGINAL FLAP - OFFLINE INTERPOLATION REVIEW", 15, 12, "E3C69E")
    animation_frames = []
    tier = next(tier for tier in TIERS if tier.material == "gold")
    moving = set(flap_parts(tier))
    for index, progress in enumerate((0, .25, .5, .75, 1)):
        model = backpack_model(tier, False)
        angle = 45 * progress * progress * (3 - 2 * progress)
        for part in model["elements"]:
            if part["name"] in moving:
                part["rotation"] = {"origin": [8, 11.25, 11.75], "axis": "x", "angle": angle, "rescale": False}
        animation.paste(render_model(model, rasters, -32, 24, 160), 15 + index * 170, 36)
        lettering(animation, f"TICK {round(progress * 8)} OF 8", 23 + index * 170, 207, "D6D6C9")
        animation_frames.append({"tick": progress * 8, "angle_degrees": angle})
    (output / "flap-animation.png").write_bytes(animation.png())
    items = ["upgrade_base", *read_upgrade_ids(), *(value[2] for value in CONVERSIONS)]
    icons = Raster(8 * 144 + 12, math.ceil(len(items) / 8) * 103 + 46, rgb("16212B"))
    lettering(icons, "ORIGINAL UPGRADE ICONS - 16PX CLUSTERS", 12, 12, "E3C69E", 2)
    for index, item in enumerate(items):
        x, y = 12 + (index % 8) * 144, 42 + (index // 8) * 103
        icons.paste(rasters[f"{ASSET}/textures/item/{item}.png"], x + 33, y, 4)
        short = item.removesuffix("_upgrade").replace("_upgrade_", "_").replace("_conversion", "").replace("starter_tier", "starter")
        words = short.replace("_", " ")
        lettering(icons, words[:33], x, y + 70, "C8D7D4")
        if len(words) > 33:
            lettering(icons, words[33:], x, y + 79, "C8D7D4")
    (output / "upgrade-icons.png").write_bytes(icons.png())
    (output / "logo.png").write_bytes(rasters[f"{ASSET}/icon.png"].png())
    (output / "project-icon.png").write_bytes(rasters[PROJECT_ICON].png())
    report = {"kind": "offline_production_asset_render", "minecraft_client_capture": False,
              "model_views": 35, "upgrade_icons": len(items), "animation_frames": animation_frames,
              "images": ["backpack-models.png", "backpack-six-faces.png", "flap-animation.png", "upgrade-icons.png", "logo.png", "project-icon.png"]}
    report["images"].extend(automation.review(rasters, models, output))
    report["automation_model_views"] = 17
    (output / "review.json").write_text(json.dumps(report, indent=2) + "\n", encoding="utf-8")
    return output
