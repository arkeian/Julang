#!/usr/bin/env python3
"""Reproducible Blender 4.x Python pipeline for Candi Borobudur prerendered W08 viewpoints.

Run inside Blender 4.x when installed:
  blender --background --python feature-tools/landmarks/blender_borobudur_scene.py
"""
import math
import os
from pathlib import Path

try:
    import bpy  # type: ignore
except ImportError:
    bpy = None


def build_and_render(out_dir: Path) -> None:
    if bpy is None:
        raise RuntimeError(
            "Blender bpy module unavailable. Execute with `blender --background --python "
            "feature-tools/landmarks/blender_borobudur_scene.py` or run render_landmark_views.py."
        )
    bpy.ops.wm.read_factory_settings(use_empty=True)
    scene = bpy.context.scene
    scene.render.engine = "CYCLES"
    scene.render.resolution_x = 960
    scene.render.resolution_y = 540
    scene.cycles.samples = 48

    stone = bpy.data.materials.new("AndesiteVolcanicStone")
    stone.use_nodes = True
    bsdf = stone.node_tree.nodes["Principled BSDF"]
    bsdf.inputs["Base Color"].default_value = (0.21, 0.22, 0.21, 1.0)
    bsdf.inputs["Roughness"].default_value = 0.88

    # Stepped square terraces (levels 1..5)
    for lvl in range(5):
        span = 36.0 - lvl * 5.2
        z = lvl * 2.1 + 1.05
        bpy.ops.mesh.primitive_cube_add(size=1.0, location=(0.0, 0.0, z))
        obj = bpy.context.active_object
        obj.scale = (span, span, 2.1)
        obj.data.materials.append(stone)

    # Three circular upper terraces + main central stupa
    for lvl, rad in enumerate((12.5, 9.0, 5.6)):
        z = 5 * 2.1 + lvl * 1.4 + 0.7
        bpy.ops.mesh.primitive_cylinder_add(vertices=48, radius=rad, depth=1.4, location=(0.0, 0.0, z))
        obj = bpy.context.active_object
        obj.data.materials.append(stone)

    bpy.ops.mesh.primitive_cone_add(vertices=48, radius1=3.8, radius2=0.45, depth=6.2, location=(0.0, 0.0, 17.8))
    bpy.context.active_object.data.materials.append(stone)

    bpy.ops.object.light_add(type="SUN", location=(42.0, -36.0, 34.0))
    sun = bpy.context.active_object
    sun.data.energy = 3.6

    orbits = [("north", 0.0), ("east", 90.0), ("south", 180.0), ("west", 270.0)]
    out_dir.mkdir(parents=True, exist_ok=True)
    for name, az_deg in orbits:
        rad = math.radians(az_deg)
        cam_loc = (44.0 * math.sin(rad), -44.0 * math.cos(rad), 24.0)
        bpy.ops.object.camera_add(location=cam_loc)
        cam = bpy.context.active_object
        direction = (-cam_loc[0], -cam_loc[1], 8.0 - cam_loc[2])
        cam.rotation_euler = bpy.data.objects[cam.name].location.to_track_quat("-Z", "Y").to_euler()
        scene.camera = cam
        scene.render.filepath = str(out_dir / f"borobudur_{name}.png")
        bpy.ops.render.render(write_still=True)

    bpy.ops.wm.save_as_mainfile(filepath=str(out_dir / "borobudur_scene.blend"))


if __name__ == "__main__":
    target = Path(os.environ.get("JULANG_W08_OUT", "assets/landmarks/borobudur"))
    build_and_render(target)
