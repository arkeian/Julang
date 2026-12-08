#!/usr/bin/env python3
"""Deterministic software 3D renderer & pack builder for W08 Prerendered Landmark Scenes.

Projects genuine 3D stepped temple geometry (Candi Borobudur educational reconstruction),
Kedu tropical forest ridge, and distant Mt. Merapi profile with hardware-free z-buffered shading.
Outputs:
  - assets/landmarks/borobudur/borobudur_{north,east,south,west}.png (960x540)
  - assets/landmarks/borobudur/manifest.json
  - docs/julang/packages/W08/previews/borobudur_contact_sheet.png
  - assets/downloads/packs/borobudur_v1.pack.zip
  - app/src/main/assets/rework/landmarks/landmark_catalog_v1.json
  - assets/downloads/packs/catalog_v1.json
"""
import hashlib
import io
import json
import math
from pathlib import Path
import zipfile

import numpy as np
from PIL import Image, ImageDraw, ImageFont

ROOT = Path(__file__).resolve().parents[2]
W, H = 960, 540


def normalize(v: np.ndarray) -> np.ndarray:
    n = np.linalg.norm(v)
    return v if n < 1e-8 else v / n


def build_borobudur_mesh():
    """Construct 3D triangle mesh for Candi Borobudur stepped monument + bell stupas."""
    tris = []
    cols = []
    norms = []

    def add_quad(p0, p1, p2, p3, color):
        p0, p1, p2, p3 = [np.array(x, dtype=np.float32) for x in (p0, p1, p2, p3)]
        n = normalize(np.cross(p1 - p0, p2 - p0))
        tris.append((p0, p1, p2))
        tris.append((p0, p2, p3))
        cols.extend([color, color])
        norms.extend([n, n])

    def add_box(cx, cy, z0, z1, hx, hy, wall_col, top_col):
        v = [
            (cx - hx, cy - hy, z0), (cx + hx, cy - hy, z0),
            (cx + hx, cy + hy, z0), (cx - hx, cy + hy, z0),
            (cx - hx, cy - hy, z1), (cx + hx, cy - hy, z1),
            (cx + hx, cy + hy, z1), (cx - hx, cy + hy, z1),
        ]
        # Top cap
        add_quad(v[4], v[5], v[6], v[7], top_col)
        # 4 side walls
        add_quad(v[0], v[1], v[5], v[4], wall_col)
        add_quad(v[1], v[2], v[6], v[5], wall_col)
        add_quad(v[2], v[3], v[7], v[6], wall_col)
        add_quad(v[3], v[0], v[4], v[7], wall_col)

    def add_cylinder_frustum(cx, cy, z0, z1, r0, r1, segs, side_col, top_col):
        for i in range(segs):
            a0 = 2.0 * math.pi * i / segs
            a1 = 2.0 * math.pi * (i + 1) / segs
            b0 = (cx + r0 * math.cos(a0), cy + r0 * math.sin(a0), z0)
            b1 = (cx + r0 * math.cos(a1), cy + r0 * math.sin(a1), z0)
            t0 = (cx + r1 * math.cos(a0), cy + r1 * math.sin(a0), z1)
            t1 = (cx + r1 * math.cos(a1), cy + r1 * math.sin(a1), z1)
            add_quad(b0, b1, t1, t0, side_col)
            top_c = np.array([cx, cy, z1], dtype=np.float32)
            tris.append((np.array(t0, dtype=np.float32), np.array(t1, dtype=np.float32), top_c))
            cols.append(top_col)
            norms.append(np.array([0.0, 0.0, 1.0], dtype=np.float32))

    # Emerald stepped sanctuary plinth base
    add_box(0.0, 0.0, -1.8, 0.0, 32.0, 32.0, (24, 92, 58), (34, 124, 76))

    # 5 Rupadhatu square galleries in volcanic andesite stone
    stone_wall = (94, 102, 98)
    stone_top = (128, 134, 126)
    stone_parapet = (114, 120, 114)
    z = 0.0
    for lvl in range(5):
        half = 24.0 - lvl * 3.1
        h = 1.65
        add_box(0.0, 0.0, z, z + h, half, half, stone_wall, stone_top)
        # Cardinal staircase projections on N/E/S/W
        add_box(0.0, -half - 0.9, z, z + h + 0.35, 2.2, 1.1, stone_parapet, stone_top)
        add_box(0.0, half + 0.9, z, z + h + 0.35, 2.2, 1.1, stone_parapet, stone_top)
        add_box(-half - 0.9, 0.0, z, z + h + 0.35, 1.1, 2.2, stone_parapet, stone_top)
        add_box(half + 0.9, 0.0, z, z + h + 0.35, 1.1, 2.2, stone_parapet, stone_top)
        z += h

    # 3 Arupadhatu circular terraces + concentric bell stupas
    for lvl, (rad, count) in enumerate(((10.5, 16), (7.6, 12), (4.9, 8))):
        h = 1.05
        add_cylinder_frustum(0.0, 0.0, z, z + h, rad, rad * 0.97, 28, stone_wall, stone_top)
        z += h
        stupa_r = rad * 0.84
        for s_i in range(count):
            ang = 2.0 * math.pi * s_i / count + lvl * 0.15
            sx = stupa_r * math.cos(ang)
            sy = stupa_r * math.sin(ang)
            add_cylinder_frustum(sx, sy, z, z + 1.05, 0.68, 0.42, 8, (118, 124, 118), (146, 150, 140))
            add_cylinder_frustum(sx, sy, z + 1.05, z + 1.65, 0.14, 0.05, 6, (166, 132, 64), (190, 152, 74))

    # Central Maha Stupa dome + towering golden-lit finial spire
    add_cylinder_frustum(0.0, 0.0, z, z + 3.4, 3.3, 2.1, 24, (108, 114, 108), (138, 142, 134))
    add_cylinder_frustum(0.0, 0.0, z + 3.4, z + 5.6, 1.15, 0.55, 16, (124, 128, 120), (154, 154, 142))
    add_cylinder_frustum(0.0, 0.0, z + 5.6, z + 7.9, 0.36, 0.08, 12, (168, 134, 68), (210, 174, 88))

    return np.array(tris), np.array(cols, dtype=np.float32), np.array(norms, dtype=np.float32)


def render_viewpoint(tris, cols, norms, cam_az_deg: float, label: str, accent_shift: float) -> Image.Image:
    # Atmospheric sky + Nusantara Kedu ridge + Mt. Merapi distant cone backdrop
    y_grid = np.linspace(0.0, 1.0, H, dtype=np.float32)[:, None]
    sky_top = np.array([218.0, 241.0, 229.0], dtype=np.float32)
    sky_bot = np.array([247.0, 245.0, 238.0], dtype=np.float32)
    bg = (sky_top * (1.0 - y_grid) + sky_bot * y_grid)
    frame = np.broadcast_to(bg[:, None, :], (H, W, 3)).copy()

    # Distant Merapi / Menoreh ridges keyed by azimuth orbit
    xs = np.linspace(0.0, 1.0, W, dtype=np.float32)
    phase = math.radians(cam_az_deg)
    merapi_x = 0.5 + 0.32 * math.sin(phase + 0.4)
    ridge1 = 0.44 + 0.06 * np.sin(xs * 6.2 + phase) - 0.14 * np.exp(-((xs - merapi_x) / 0.13) ** 2)
    ridge2 = 0.54 + 0.04 * np.cos(xs * 9.0 + phase * 1.4)
    canopy = 0.62 + 0.025 * np.sin(xs * 24.0 + phase * 2.0)

    ys = y_grid[:, 0][:, None]
    m1_mask = ys >= ridge1[None, :]
    m2_mask = ys >= ridge2[None, :]
    c_mask = ys >= canopy[None, :]
    frame[m1_mask] = np.array([152.0, 198.0, 174.0], dtype=np.float32)
    frame[m2_mask] = np.array([72.0, 146.0, 108.0], dtype=np.float32)
    frame[c_mask] = np.array([0.0, 118.0, 68.0], dtype=np.float32)

    # Golden warm sun disc in sky on east/north orbits
    sun_x = W * (0.76 - 0.18 * math.cos(phase))
    sun_y = H * 0.22
    yy, xx = np.mgrid[0:H, 0:W]
    dist_sun = np.sqrt((xx - sun_x) ** 2 + (yy - sun_y) ** 2)
    frame[dist_sun < 36.0] = np.array([242.0, 194.0, 104.0], dtype=np.float32)
    halo = (dist_sun >= 36.0) & (dist_sun < 64.0)
    frame[halo] = frame[halo] * 0.80 + np.array([242.0, 194.0, 104.0], dtype=np.float32) * 0.20

    # Camera setup (orbit radius = 62m, height = 25.5m framing the full pyramid + courtyard)
    rad = math.radians(cam_az_deg)
    cam_pos = np.array([62.0 * math.sin(rad), -62.0 * math.cos(rad), 25.5], dtype=np.float32)
    target = np.array([0.0, 0.0, 6.2], dtype=np.float32)
    fwd = normalize(target - cam_pos)
    right = normalize(np.cross(fwd, np.array([0.0, 0.0, 1.0], dtype=np.float32)))
    up = np.cross(right, fwd)

    focal = 780.0
    sun_dir = normalize(np.array([0.62 * math.cos(accent_shift), -0.45, 0.64], dtype=np.float32))
    zbuf = np.full((H, W), np.inf, dtype=np.float32)

    # Transform all triangle vertices in vectorized batch
    rel = tris - cam_pos[None, None, :]
    vx = np.einsum("ijk,k->ij", rel, right)
    vy = np.einsum("ijk,k->ij", rel, up)
    vz = np.einsum("ijk,k->ij", rel, fwd)

    valid_z = np.all(vz > 1.0, axis=1)
    sx = (vx / vz) * focal + W * 0.5
    sy = -(vy / vz) * focal + H * 0.52

    # Back-face & directional Lambert + ambient skylight shading
    centers = tris.mean(axis=1)
    view_vecs = cam_pos[None, :] - centers
    facing = np.einsum("ij,ij->i", norms, view_vecs) > 0
    diffuse = np.clip(np.einsum("ij,j->i", norms, sun_dir), 0.0, 1.0)
    light = 0.44 + 0.56 * diffuse

    for idx in np.where(valid_z & facing)[0]:
        px = sx[idx]
        py = sy[idx]
        pz = vz[idx]
        min_x = max(0, int(math.floor(px.min())))
        max_x = min(W - 1, int(math.ceil(px.max())))
        min_y = max(0, int(math.floor(py.min())))
        max_y = min(H - 1, int(math.ceil(py.max())))
        if min_x > max_x or min_y > max_y:
            continue

        x0, y0 = px[0], py[0]
        x1, y1 = px[1], py[1]
        x2, y2 = px[2], py[2]
        denom = (y1 - y2) * (x0 - x2) + (x2 - x1) * (y0 - y2)
        if abs(denom) < 1e-4:
            continue

        gx = np.arange(min_x, max_x + 1, dtype=np.float32)[None, :]
        gy = np.arange(min_y, max_y + 1, dtype=np.float32)[:, None]
        w0 = ((y1 - y2) * (gx - x2) + (x2 - x1) * (gy - y2)) / denom
        w1 = ((y2 - y0) * (gx - x2) + (x0 - x2) * (gy - y2)) / denom
        w2 = 1.0 - w0 - w1
        inside = (w0 >= -1e-3) & (w1 >= -1e-3) & (w2 >= -1e-3)
        if not np.any(inside):
            continue

        depth = w0 * pz[0] + w1 * pz[1] + w2 * pz[2]
        sub_z = zbuf[min_y:max_y + 1, min_x:max_x + 1]
        mask = inside & (depth < sub_z)
        if not np.any(mask):
            continue

        sub_z[mask] = depth[mask]
        shaded = np.clip(cols[idx] * light[idx], 0, 255)
        sub_f = frame[min_y:max_y + 1, min_x:max_x + 1]
        sub_f[mask] = shaded

    img = Image.fromarray(np.clip(frame, 0, 255).astype(np.uint8), mode="RGB")
    return img


def main() -> None:
    tris, cols, norms = build_borobudur_mesh()

    out_dir = ROOT / "assets/landmarks/borobudur"
    out_dir.mkdir(parents=True, exist_ok=True)
    preview_dir = ROOT / "docs/julang/packages/W08/previews"
    preview_dir.mkdir(parents=True, exist_ok=True)
    packs_dir = ROOT / "assets/downloads/packs"
    packs_dir.mkdir(parents=True, exist_ok=True)
    app_catalog_path = ROOT / "app/src/main/assets/rework/landmarks/landmark_catalog_v1.json"
    app_catalog_path.parent.mkdir(parents=True, exist_ok=True)

    viewpoints_meta = [
        ("north", "Sisi Utara · Stupa Utama & Teras Arupadhatu", 18.0, 0.25, [
            {"id": "hs_maha_stupa", "title": "Stupa Induk", "x": 0.50, "y": 0.26, "note": "Puncak stupa utama di tingkat tertinggi melambangkan pencapaian nirwana."},
            {"id": "hs_terrace_ring", "title": "Teras Melingkar", "x": 0.50, "y": 0.48, "note": "Tiga teras melingkar tanpa dinding berisikan puluhan stupa berlubang."}
        ]),
        ("east", "Sisi Timur · Fajar & Gerbang Awal", 98.0, 0.55, [
            {"id": "hs_east_stair", "title": "Tangga Utama Timur", "x": 0.52, "y": 0.64, "note": "Pintu masuk utama tradisional bagi peziarah menyusuri relief searah jarum jam."},
            {"id": "hs_kedu_canopy", "title": "Lembah Kedu", "x": 0.18, "y": 0.58, "note": "Lanskap hijau Lembah Kedu dan pepohonan tropis yang mengelilingi candi."}
        ]),
        ("south", "Sisi Selatan · Bukit Menoreh", 190.0, 1.05, [
            {"id": "hs_galleries", "title": "Lorong Relief Rupadhatu", "x": 0.48, "y": 0.58, "note": "Lima tingkat beranda persegi berisi panel relief batu andesit."},
            {"id": "hs_menoreh", "title": "Perbukitan Menoreh", "x": 0.80, "y": 0.46, "note": "Siluet perbukitan Menoreh membentang di sisi selatan monumen."}
        ]),
        ("west", "Sisi Barat · Siluet Merapi", 278.0, 1.45, [
            {"id": "hs_merapi_vista", "title": "Arah Gunung Merapi", "x": 0.24, "y": 0.36, "note": "Kerucut gunung berapi di ufuk timur-utara terlihat jelas dari teras atas."},
            {"id": "hs_plinth", "title": "Batur Kaki Candi", "x": 0.50, "y": 0.72, "note": "Struktur kaki bertundak yang menopang keseluruhan bangunan batu vulkanik."}
        ]),
    ]

    rendered_paths = []
    manifest_assets = []
    for vid, title, az, shift, hotspots in viewpoints_meta:
        img = render_viewpoint(tris, cols, norms, az, vid, shift)
        png_path = out_dir / f"borobudur_{vid}.png"
        img.save(png_path, format="PNG", optimize=True)
        digest = hashlib.sha256(png_path.read_bytes()).hexdigest()
        rendered_paths.append((vid, title, png_path, img))
        manifest_assets.append({
            "viewpointId": vid,
            "title": title,
            "azimuthDeg": az,
            "fileName": png_path.name,
            "width": W,
            "height": H,
            "sha256": digest,
            "bytes": png_path.stat().st_size,
            "hotspots": hotspots,
        })

    # Contact sheet preview for visual QA
    sheet = Image.new("RGB", (960, 580), (19, 36, 29))
    draw = ImageDraw.Draw(sheet)
    font = ImageFont.load_default()
    for idx, (vid, title, _, img) in enumerate(rendered_paths):
        # Also mirror bundled starter offline previews into app assets (~60 KB total)
        (ROOT / "app/src/main/assets/rework/landmarks" / f"borobudur_{vid}.png").write_bytes(
            (out_dir / f"borobudur_{vid}.png").read_bytes()
        )
        thumb = img.resize((468, 263), Image.Resampling.LANCZOS)
        ox = 8 + (idx % 2) * 476
        oy = 8 + (idx // 2) * 286
        sheet.paste(thumb, (ox, oy))
        draw.text((ox + 8, oy + 266), f"{vid.upper()}: {title}", fill=(247, 245, 238), font=font)
    sheet_path = preview_dir / "borobudur_contact_sheet.png"
    sheet.save(sheet_path, format="PNG", optimize=True)

    scene_doc = {
        "schemaVersion": 1,
        "assetId": "asset_borobudur_3d_v1",
        "placeId": "borobudur",
        "title": "Candi Borobudur",
        "subtitle": "Rekonstruksi Ilustratif · Bukan Foto Asli",
        "classification": "ILLUSTRATIVE_3D_RECONSTRUCTION",
        "coordinateSystem": "WGS84 local tangent frame (center -7.6079, 110.2038, meters)",
        "provenance": "Original procedural W08 geometry informed by UNESCO/Kemdikbud open architectural proportions; CC-BY-4.0 Julang project",
        "viewpoints": manifest_assets,
    }
    scene_json_bytes = (json.dumps(scene_doc, indent=2) + "\n").encode("utf-8")
    (out_dir / "manifest.json").write_bytes(scene_json_bytes)

    # Deterministic compressed pack zip for W08 downloader & backend Range tests
    pack_zip_path = packs_dir / "borobudur_v1.pack.zip"
    fixed_dt = (2026, 12, 9, 0, 0, 0)
    buf = io.BytesIO()
    with zipfile.ZipFile(buf, "w", compression=zipfile.ZIP_DEFLATED, compresslevel=6) as zf:
        z_scene = zipfile.ZipInfo("scene.json", date_time=fixed_dt)
        zf.writestr(z_scene, scene_json_bytes)
        for vid, _, png_path, _ in rendered_paths:
            zi = zipfile.ZipInfo(f"views/{png_path.name}", date_time=fixed_dt)
            zf.writestr(zi, png_path.read_bytes())
    pack_bytes = buf.getvalue()
    pack_zip_path.write_bytes(pack_bytes)
    pack_sha = hashlib.sha256(pack_bytes).hexdigest()

    app_catalog_path.write_bytes(scene_json_bytes)

    pack_catalog = {
        "schemaVersion": 1,
        "packs": [
            {
                "packId": "borobudur_3d_pack",
                "assetId": "asset_borobudur_3d_v1",
                "placeId": "borobudur",
                "title": "Candi Borobudur · Paket Adegan 3D",
                "summary": "4 sudut pandang prarender (Utara, Timur, Selatan, Barat) + 8 titik cerita interaktif.",
                "version": "1.0.0",
                "minAppVersionCode": 1,
                "sha256": pack_sha,
                "byteSize": len(pack_bytes),
                "license": "CC-BY-4.0 (Julang Original Reconstruction)",
                "attribution": "Julang Cultural Studio · Rekonstruksi Ilustratif",
                "updatedAtIso": "2026-12-09T00:00:00Z",
                "classification": "ILLUSTRATIVE_3D_RECONSTRUCTION",
                "downloadPath": "/api/v1/assets/packs/borobudur_3d_pack/download",
                "fileName": pack_zip_path.name,
            }
        ],
    }
    (packs_dir / "catalog_v1.json").write_text(json.dumps(pack_catalog, indent=2) + "\n", encoding="utf-8")
    (ROOT / "app/src/main/assets/rework/landmarks/pack_catalog_v1.json").write_text(
        json.dumps(pack_catalog, indent=2) + "\n", encoding="utf-8"
    )
    print(f"W08 Candi Borobudur 3D render complete. Pack bytes={len(pack_bytes)} sha256={pack_sha}")


if __name__ == "__main__":
    main()
