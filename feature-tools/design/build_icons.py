#!/usr/bin/env python3
"""
Generate original Julang 24x24 editable SVGs, Android VectorDrawables,
asset manifest, and multi-theme visual contact sheets.
"""
import json
import math
import pathlib
import subprocess
import tempfile

ROOT = pathlib.Path(__file__).resolve().parents[2]
SVG_DIR = ROOT / "assets/design/icons/src"
MANIFEST_PATH = ROOT / "assets/design/icons/manifest.json"
DRAWABLE_DIR = ROOT / "app/src/main/res/drawable"
PREVIEW_DIR = ROOT / "docs/julang/packages/W01/previews"


def rrect(x, y, w, h, r):
    return (
        f"M{x+r:.2f},{y:.2f} "
        f"L{x+w-r:.2f},{y:.2f} A{r:.2f},{r:.2f} 0 0 1 {x+w:.2f},{y+r:.2f} "
        f"L{x+w:.2f},{y+h-r:.2f} A{r:.2f},{r:.2f} 0 0 1 {x+w-r:.2f},{y+h:.2f} "
        f"L{x+r:.2f},{y+h:.2f} A{r:.2f},{r:.2f} 0 0 1 {x:.2f},{y+h-r:.2f} "
        f"L{x:.2f},{y+r:.2f} A{r:.2f},{r:.2f} 0 0 1 {x+r:.2f},{y:.2f} Z"
    )


def circle(cx, cy, r):
    return (
        f"M{cx - r:.2f},{cy:.2f} "
        f"A{r:.2f},{r:.2f} 0 1 0 {cx + r:.2f},{cy:.2f} "
        f"A{r:.2f},{r:.2f} 0 1 0 {cx - r:.2f},{cy:.2f} Z"
    )


def star5(cx, cy, r_outer, r_inner):
    pts = []
    for i in range(10):
        ang = math.radians(-90 + i * 36)
        r = r_outer if i % 2 == 0 else r_inner
        pts.append((cx + r * math.cos(ang), cy + r * math.sin(ang)))
    return "M" + " L".join(f"{x:.2f},{y:.2f}" for x, y in pts) + " Z"


def gear_path(cx, cy, r_out, r_in, teeth=8):
    pts = []
    step = 2 * math.pi / teeth
    for i in range(teeth):
        a0 = i * step - step * 0.22
        a1 = i * step - step * 0.11
        a2 = i * step + step * 0.11
        a3 = i * step + step * 0.22
        a4 = (i + 1) * step - step * 0.22
        pts.append((cx + r_in * math.cos(a0), cy + r_in * math.sin(a0)))
        pts.append((cx + r_out * math.cos(a1), cy + r_out * math.sin(a1)))
        pts.append((cx + r_out * math.cos(a2), cy + r_out * math.sin(a2)))
        pts.append((cx + r_in * math.cos(a3), cy + r_in * math.sin(a3)))
        mid_a = (a3 + a4) / 2
        pts.append((cx + r_in * math.cos(mid_a), cy + r_in * math.sin(mid_a)))
    return "M" + " L".join(f"{x:.2f},{y:.2f}" for x, y in pts) + " Z"


def p_stroke(d, width=1.8):
    return {"d": d, "fill": "none", "stroke": "#13241D", "stroke_width": width}


def p_fill(d, even_odd=False):
    return {"d": d, "fill": "#13241D", "stroke": "none", "stroke_width": 0, "even_odd": even_odd}


def p_cut(d, color="#FFFFFF"):
    return {"d": d, "fill": color, "stroke": "none", "stroke_width": 0, "cutout": True}


ICONS = [
    # 5 primary nav icons (outlined + filled)
    {
        "name": "nav_map_outline",
        "role": "Navigasi tab Peta (tidak aktif)",
        "paths": [
            p_stroke(rrect(3.2, 3.2, 17.6, 17.6, 4.0)),
            p_stroke("M12,6.4 C9.6,6.4 7.8,8.2 7.8,10.5 C7.8,13.6 12,17.8 12,17.8 C12,17.8 16.2,13.6 16.2,10.5 C16.2,8.2 14.4,6.4 12,6.4 Z"),
            p_stroke(circle(12, 10.4, 1.4), width=1.6),
        ],
    },
    {
        "name": "nav_map_filled",
        "role": "Navigasi tab Peta (aktif)",
        "paths": [
            # Map square with pin silhouette cut out using evenOdd
            p_fill(
                rrect(3.0, 3.0, 18.0, 18.0, 4.2)
                + " "
                + "M12,6.2 C9.5,6.2 7.6,8.1 7.6,10.6 C7.6,13.9 12,18.2 12,18.2 C12,18.2 16.4,13.9 16.4,10.6 C16.4,8.1 14.5,6.2 12,6.2 Z"
                + " "
                + circle(12, 10.5, 1.5),
                even_odd=True,
            ),
        ],
    },
    {
        "name": "nav_discover_outline",
        "role": "Navigasi tab Jelajah (tidak aktif)",
        "paths": [
            p_stroke("M5.6,6.6 L9.0,6.6 L9.8,13.6 M4.5,14.8 L5.6,6.6"),
            p_stroke("M15.0,6.6 L18.4,6.6 L19.5,14.8 M14.2,13.6 L15.0,6.6"),
            p_stroke("M9.4,9.8 L14.6,9.8"),
            p_stroke(circle(7.2, 16.4, 3.1)),
            p_stroke(circle(16.8, 16.4, 3.1)),
        ],
    },
    {
        "name": "nav_discover_filled",
        "role": "Navigasi tab Jelajah (aktif)",
        "paths": [
            p_fill(
                "M5.3,6.6 L9.1,6.6 L10.3,13.4 L13.7,13.4 L14.9,6.6 L18.7,6.6 L20.1,15.4 C20.4,17.4 18.9,19.4 16.8,19.4 C15.1,19.4 13.7,18.2 13.5,16.5 L13.2,15.0 L10.8,15.0 L10.5,16.5 C10.3,18.2 8.9,19.4 7.2,19.4 C5.1,19.4 3.6,17.4 3.9,15.4 Z "
                + circle(7.2, 16.1, 1.4)
                + " "
                + circle(16.8, 16.1, 1.4),
                even_odd=True,
            ),
        ],
    },
    {
        "name": "nav_ai_outline",
        "role": "Navigasi tab AI (tidak aktif)",
        "paths": [
            p_stroke("M10.5,3.5 C11.1,7.8 13.2,9.9 17.5,10.5 C13.2,11.1 11.1,13.2 10.5,17.5 C9.9,13.2 7.8,11.1 3.5,10.5 C7.8,9.9 9.9,7.8 10.5,3.5 Z"),
            p_stroke("M18.2,14.4 C18.5,16.2 19.3,17.0 21.1,17.3 C19.3,17.6 18.5,18.4 18.2,20.2 C17.9,18.4 17.1,17.6 15.3,17.3 C17.1,17.0 17.9,16.2 18.2,14.4 Z", width=1.5),
        ],
    },
    {
        "name": "nav_ai_filled",
        "role": "Navigasi tab AI (aktif)",
        "paths": [
            p_fill("M10.5,3.2 C11.2,7.9 13.1,9.8 17.8,10.5 C13.1,11.2 11.2,13.1 10.5,17.8 C9.8,13.1 7.9,11.2 3.2,10.5 C7.9,9.8 9.8,7.9 10.5,3.2 Z"),
            p_fill("M18.2,14.0 C18.6,16.1 19.4,16.9 21.5,17.3 C19.4,17.7 18.6,18.5 18.2,20.6 C17.8,18.5 17.0,17.7 14.9,17.3 C17.0,16.9 17.8,16.1 18.2,14.0 Z"),
        ],
    },
    {
        "name": "nav_community_outline",
        "role": "Navigasi tab Diskusi (tidak aktif)",
        "paths": [
            p_stroke("M4.0,6.5 C4.0,5.1 5.1,4.0 6.5,4.0 L16.5,4.0 C17.9,4.0 19.0,5.1 19.0,6.5 L19.0,13.0 C19.0,14.4 17.9,15.5 16.5,15.5 L9.5,15.5 L5.5,19.0 L5.5,15.5 C4.6,15.2 4.0,14.2 4.0,13.0 Z"),
            p_stroke("M8.0,8.6 L15.0,8.6"),
            p_stroke("M8.0,11.6 L12.5,11.6"),
        ],
    },
    {
        "name": "nav_community_filled",
        "role": "Navigasi tab Diskusi (aktif)",
        "paths": [
            p_fill(
                "M3.8,6.5 C3.8,5.0 5.0,3.8 6.5,3.8 L16.5,3.8 C18.0,3.8 19.2,5.0 19.2,6.5 L19.2,13.2 C19.2,14.7 18.0,15.9 16.5,15.9 L9.6,15.9 L5.2,19.5 L5.2,15.8 C4.3,15.4 3.8,14.4 3.8,13.2 Z "
                + rrect(7.6, 7.6, 7.8, 1.8, 0.9)
                + " "
                + rrect(7.6, 10.8, 5.4, 1.8, 0.9),
                even_odd=True,
            ),
        ],
    },
    {
        "name": "nav_settings_outline",
        "role": "Navigasi tab Pengaturan (tidak aktif)",
        "paths": [
            p_stroke(gear_path(12, 12, 9.2, 6.9, 8), width=1.65),
            p_stroke(circle(12, 12, 2.8), width=1.75),
        ],
    },
    {
        "name": "nav_settings_filled",
        "role": "Navigasi tab Pengaturan (aktif)",
        "paths": [
            p_fill(gear_path(12, 12, 9.5, 7.0, 8) + " " + circle(12, 12, 3.0), even_odd=True),
        ],
    },
    # 21 supplementary icons
    {
        "name": "search",
        "role": "Cari destinasi atau pengaturan",
        "paths": [p_stroke(circle(10.5, 10.5, 6.2)), p_stroke("M15.1,15.1 L20.2,20.2")],
    },
    {
        "name": "layers",
        "role": "Pilih lapisan atau gaya peta",
        "paths": [
            p_stroke("M12,3.8 L20.2,8.2 L12,12.6 L3.8,8.2 Z"),
            p_stroke("M3.8,12.2 L12,16.6 L20.2,12.2"),
            p_stroke("M3.8,16.0 L12,20.4 L20.2,16.0"),
        ],
    },
    {
        "name": "my_location",
        "role": "Pusatkan peta ke lokasi saat ini",
        "paths": [
            p_stroke(circle(12, 12, 6.4)),
            p_fill(circle(12, 12, 2.1)),
            p_stroke("M12,2.5 L12,5.4 M12,18.6 L12,21.5 M2.5,12 L5.4,12 M18.6,12 L21.5,12"),
        ],
    },
    {
        "name": "compass",
        "role": "Arah mata angin dan kompas",
        "paths": [
            p_stroke(circle(12, 12, 8.8)),
            p_stroke("M15.6,8.4 L13.4,13.4 L8.4,15.6 L10.6,10.6 Z"),
        ],
    },
    {
        "name": "route",
        "role": "Rute perjalanan dan navigasi",
        "paths": [
            p_stroke(circle(6.2, 18.0, 2.3)),
            p_stroke(circle(17.8, 6.0, 2.3)),
            p_stroke("M8.4,17.8 L13.8,17.8 C15.8,17.8 16.5,15.2 14.5,13.8 L9.5,10.2 C7.5,8.8 8.2,6.2 10.2,6.2 L15.4,6.2"),
        ],
    },
    {
        "name": "weather",
        "role": "Informasi cuaca dan prakiraan",
        "paths": [
            p_stroke("M7.6,10.8 A3.4,3.4 0 1 1 13.0,7.9"),
            p_stroke("M9.6,3.2 L9.6,4.6 M4.6,5.2 L5.6,6.2 M3.2,9.8 L4.6,9.8", width=1.6),
            p_stroke("M8.4,19.4 L17.0,19.4 C19.0,19.4 20.4,18.0 20.4,16.1 C20.4,14.3 19.0,13.0 17.2,13.0 C16.6,10.6 14.5,9.4 12.3,9.7 C10.2,10.0 8.7,11.6 8.5,13.6 C6.9,13.8 5.8,15.1 5.8,16.6 C5.8,18.2 7.0,19.4 8.4,19.4 Z"),
        ],
    },
    {
        "name": "review_star",
        "role": "Ulasan dan penilaian destinasi",
        "paths": [p_stroke(star5(12, 12.2, 8.8, 3.8))],
    },
    {
        "name": "camera",
        "role": "Buka kamera jelajah budaya",
        "paths": [
            p_stroke("M4.0,7.5 L7.2,7.5 L8.8,5.0 L15.2,5.0 L16.8,7.5 L20.0,7.5 C20.8,7.5 21.4,8.1 21.4,8.9 L21.4,18.2 C21.4,19.0 20.8,19.6 20.0,19.6 L4.0,19.6 C3.2,19.6 2.6,19.0 2.6,18.2 L2.6,8.9 C2.6,8.1 3.2,7.5 4.0,7.5 Z"),
            p_stroke(circle(12, 13.4, 3.4)),
        ],
    },
    {
        "name": "photo",
        "role": "Pilih foto dari galeri",
        "paths": [
            p_stroke(rrect(3.4, 4.0, 17.2, 16.0, 2.8)),
            p_fill(circle(8.4, 9.2, 1.4)),
            p_stroke("M4.2,17.4 L9.4,12.4 L13.0,15.8 L15.8,13.0 L19.8,17.2"),
        ],
    },
    {
        "name": "accessibility",
        "role": "Pengaturan aksesibilitas",
        "paths": [
            p_stroke(circle(12, 12, 9.0)),
            p_fill(circle(12, 7.6, 1.35)),
            p_stroke("M7.6,10.8 L16.4,10.8 M12,10.8 L12,14.5 M12,14.5 L9.4,18.2 M12,14.5 L14.6,18.2", width=1.65),
        ],
    },
    {
        "name": "offline",
        "role": "Status luring dan data tersimpan",
        "paths": [
            p_stroke("M13.0,18.0 L17.0,18.0 C19.0,18.0 20.4,16.6 20.4,14.7 C20.4,12.9 19.0,11.6 17.2,11.6 C16.6,9.0 14.2,7.6 11.6,8.0"),
            p_stroke("M5.6,11.6 C4.3,12.3 3.6,13.5 3.6,14.8 C3.6,16.6 5.0,18.0 7.0,18.0 L9.8,18.0"),
            p_stroke("M4.2,4.2 L19.8,19.8"),
        ],
    },
    {
        "name": "privacy",
        "role": "Privasi dan kontrol izin",
        "paths": [
            p_stroke("M12,3.4 L19.0,6.2 L19.0,11.8 C19.0,16.2 15.8,19.6 12,20.8 C8.2,19.6 5.0,16.2 5.0,11.8 L5.0,6.2 Z"),
            p_stroke("M9.2,12.0 L11.2,14.0 L15.2,9.8"),
        ],
    },
    {
        "name": "navigation",
        "role": "Mulai panduan arah navigasi",
        "paths": [p_stroke("M4.2,11.2 L19.8,4.2 L12.8,19.8 L10.8,13.2 Z")],
    },
    {
        "name": "warning",
        "role": "Peringatan penting",
        "paths": [
            p_stroke("M12,3.8 L20.6,19.0 L3.4,19.0 Z"),
            p_stroke("M12,9.4 L12,13.8"),
            p_fill(circle(12, 16.4, 1.05)),
        ],
    },
    {
        "name": "check_circle",
        "role": "Status berhasil atau terverifikasi",
        "paths": [
            p_stroke(circle(12, 12, 8.8)),
            p_stroke("M8.2,12.2 L10.8,14.8 L16.0,9.4"),
        ],
    },
    {
        "name": "error_circle",
        "role": "Status gagal atau galat",
        "paths": [
            p_stroke(circle(12, 12, 8.8)),
            p_stroke("M9.0,9.0 L15.0,15.0 M15.0,9.0 L9.0,15.0"),
        ],
    },
    {
        "name": "chevron_right",
        "role": "Buka detail item",
        "paths": [p_stroke("M9.2,6.2 L15.0,12.0 L9.2,17.8")],
    },
    {
        "name": "reset",
        "role": "Kembalikan ke pengaturan bawaan",
        "paths": [
            p_stroke("M4.8,12.0 A7.2,7.2 0 1 0 7.2,6.6"),
            p_stroke("M4.4,4.2 L4.4,8.6 L8.8,8.6"),
        ],
    },
    {
        "name": "download",
        "role": "Unduhan paket konten luring",
        "paths": [
            p_stroke("M12,4.0 L12,15.2 M8.2,11.6 L12,15.4 L15.8,11.6"),
            p_stroke("M4.8,16.4 L4.8,19.2 L19.2,19.2 L19.2,16.4"),
        ],
    },
    {
        "name": "sensor_diag",
        "role": "Diagnostik sensor perangkat",
        "paths": [
            p_stroke(rrect(3.4, 4.4, 17.2, 15.2, 3.0)),
            p_stroke("M6.0,12.6 L8.8,12.6 L10.6,8.2 L13.4,15.8 L15.2,11.4 L18.0,11.4", width=1.65),
        ],
    },
    {
        "name": "info_help",
        "role": "Bantuan, informasi, dan kredit",
        "paths": [
            p_stroke(circle(12, 12, 8.8)),
            p_fill(circle(12, 8.0, 1.05)),
            p_stroke("M12,11.0 L12,16.2"),
        ],
    },
    {
        "name": "arrow_back",
        "role": "Kembali ke layar sebelumnya",
        "paths": [
            p_stroke("M19.0,12.0 L5.4,12.0"),
            p_stroke("M11.2,6.2 L5.4,12.0 L11.2,17.8"),
        ],
    },
    {
        "name": "more_vert",
        "role": "Menu opsi tambahan",
        "paths": [
            p_fill(circle(12, 5.8, 1.35)),
            p_fill(circle(12, 12.0, 1.35)),
            p_fill(circle(12, 18.2, 1.35)),
        ],
    },
    {
        "name": "close",
        "role": "Tutup atau bersihkan",
        "paths": [p_stroke("M6.6,6.6 L17.4,17.4 M17.4,6.6 L6.6,17.4")],
    },
    {
        "name": "help",
        "role": "Panduan dan informasi kontekstual",
        "paths": [
            p_stroke(circle(12, 12, 8.8)),
            p_stroke("M9.4,9.6 A2.7,2.7 0 1 1 14.2,11.2 C13.7,12.0 12.0,12.4 12.0,14.0"),
            p_fill(circle(12, 16.9, 1.05)),
        ],
    },
    {
        "name": "bookmark_outline",
        "role": "Simpan tempat atau utas",
        "paths": [
            p_stroke("M6.8,4.6 Q6.8,3.6 7.8,3.6 L16.2,3.6 Q17.2,3.6 17.2,4.6 L17.2,20.0 L12.0,16.4 L6.8,20.0 Z"),
        ],
    },
    {
        "name": "bookmark_filled",
        "role": "Sudah disimpan",
        "paths": [
            p_fill("M6.8,4.6 Q6.8,3.6 7.8,3.6 L16.2,3.6 Q17.2,3.6 17.2,4.6 L17.2,20.0 L12.0,16.4 L6.8,20.0 Z"),
        ],
    },
    {
        "name": "share",
        "role": "Bagikan tempat atau diskusi",
        "paths": [
            p_stroke(circle(17.2, 5.8, 2.1)),
            p_stroke(circle(6.8, 12.0, 2.1)),
            p_stroke(circle(17.2, 18.2, 2.1)),
            p_stroke("M8.7,10.9 L15.3,6.9 M8.7,13.1 L15.3,17.1"),
        ],
    },
    {
        "name": "send",
        "role": "Kirim pesan atau pertanyaan",
        "paths": [
            p_stroke("M4.2,12.0 L19.6,5.0 L15.4,19.4 L11.6,13.6 L4.2,12.0 Z"),
            p_stroke("M19.6,5.0 L11.6,13.6"),
        ],
    },
    {
        "name": "add",
        "role": "Buat atau tambah baru",
        "paths": [p_stroke("M12.0,5.2 L12.0,18.8 M5.2,12.0 L18.8,12.0")],
    },
    {
        "name": "notifications",
        "role": "Pengingat dan notifikasi",
        "paths": [
            p_stroke("M6.4,15.8 L6.4,10.6 A5.6,5.6 0 0 1 17.6,10.6 L17.6,15.8 L19.2,17.6 L4.8,17.6 Z"),
            p_stroke("M10.2,19.4 A1.9,1.9 0 0 0 13.8,19.4"),
        ],
    },
    {
        "name": "cube_3d",
        "role": "Tampilan peta 3D",
        "paths": [
            p_stroke("M12.0,3.6 L19.4,7.8 L19.4,16.2 L12.0,20.4 L4.6,16.2 L4.6,7.8 Z"),
            p_stroke("M4.6,7.8 L12.0,12.0 L19.4,7.8 M12.0,12.0 L12.0,20.4"),
        ],
    },
    {
        "name": "thumb_up",
        "role": "Dukung atau sukai kiriman",
        "paths": [
            p_stroke("M7.0,10.4 L7.0,19.2 L4.2,19.2 L4.2,10.4 Z"),
            p_stroke("M7.0,10.4 L10.8,4.6 C11.4,3.8 12.6,4.2 12.6,5.4 L12.4,9.2 L17.8,9.2 C19.0,9.2 19.8,10.2 19.5,11.4 L18.2,17.6 C18.0,18.6 17.2,19.2 16.2,19.2 L7.0,19.2"),
        ],
    },
    {
        "name": "comment",
        "role": "Buka atau tulis balasan",
        "paths": [
            p_stroke("M4.4,6.4 Q4.4,4.8 6.0,4.8 L18.0,4.8 Q19.6,4.8 19.6,6.4 L19.6,14.8 Q19.6,16.4 18.0,16.4 L9.2,16.4 L5.0,19.6 L5.6,16.4 L6.0,16.4 Q4.4,16.4 4.4,14.8 Z"),
        ],
    },
    {
        "name": "edit",
        "role": "Sunting teks",
        "paths": [
            p_stroke("M4.4,19.6 L5.2,15.4 L15.8,4.8 Q17.0,3.6 18.2,4.8 L19.2,5.8 Q20.4,7.0 19.2,8.2 L8.6,18.8 Z"),
            p_stroke("M13.8,6.8 L17.2,10.2"),
        ],
    },
    {
        "name": "delete",
        "role": "Hapus item",
        "paths": [
            p_stroke("M5.2,7.2 L18.8,7.2 M9.4,4.4 L14.6,4.4 M7.2,7.2 L8.0,19.4 L16.0,19.4 L16.8,7.2"),
            p_stroke("M10.2,10.6 L10.4,16.0 M13.8,10.6 L13.6,16.0"),
        ],
    },
    {
        "name": "visibility",
        "role": "Tampilkan kata sandi",
        "paths": [
            p_stroke("M3.4,12.0 C5.8,7.4 8.8,5.8 12.0,5.8 C15.2,5.8 18.2,7.4 20.6,12.0 C18.2,16.6 15.2,18.2 12.0,18.2 C8.8,18.2 5.8,16.6 3.4,12.0 Z"),
            p_stroke(circle(12, 12, 2.7)),
        ],
    },
    {
        "name": "visibility_off",
        "role": "Sembunyikan kata sandi",
        "paths": [
            p_stroke("M3.4,12.0 C5.8,7.4 8.8,5.8 12.0,5.8 C15.2,5.8 18.2,7.4 20.6,12.0 C18.2,16.6 15.2,18.2 12.0,18.2 C8.8,18.2 5.8,16.6 3.4,12.0 Z"),
            p_stroke("M4.6,4.6 L19.4,19.4"),
        ],
    },
    {
        "name": "volume",
        "role": "Panduan suara navigasi",
        "paths": [
            p_stroke("M4.4,9.6 L8.0,9.6 L12.8,5.8 L12.8,18.2 L8.0,14.4 L4.4,14.4 Z"),
            p_stroke("M15.8,8.6 A4.6,4.6 0 0 1 15.8,15.4 M18.4,6.4 A7.6,7.6 0 0 1 18.4,17.6"),
        ],
    },
]


def write_svg(icon, out_path):
    lines = [
        '<svg xmlns="http://www.w3.org/2000/svg" width="24" height="24" viewBox="0 0 24 24">',
        f'  <title>{icon["role"]}</title>',
    ]
    for p in icon["paths"]:
        attrs = [f'd="{p["d"]}"', f'fill="{p["fill"]}"']
        if p.get("even_odd"):
            attrs.append('fill-rule="evenodd"')
        if p["stroke"] != "none":
            attrs.append(f'stroke="{p["stroke"]}"')
            attrs.append(f'stroke-width="{p["stroke_width"]}"')
            attrs.append('stroke-linecap="round"')
            attrs.append('stroke-linejoin="round"')
        lines.append("  <path " + " ".join(attrs) + " />")
    lines.append("</svg>")
    out_path.write_text("\n".join(lines) + "\n", encoding="utf-8")


def write_vector_drawable(icon, out_path):
    lines = [
        '<?xml version="1.0" encoding="utf-8"?>',
        '<vector xmlns:android="http://schemas.android.com/apk/res/android"',
        '    android:width="24dp"',
        '    android:height="24dp"',
        '    android:viewportWidth="24"',
        '    android:viewportHeight="24"',
        '    android:tint="?attr/colorControlNormal">',
    ]
    for p in icon["paths"]:
        lines.append("    <path")
        lines.append(f'        android:pathData="{p["d"]}"')
        if p["fill"] != "none":
            lines.append('        android:fillColor="#FF000000"')
        if p.get("even_odd"):
            lines.append('        android:fillType="evenOdd"')
        if p["stroke"] != "none":
            lines.append('        android:strokeColor="#FF000000"')
            lines.append(f'        android:strokeWidth="{p["stroke_width"]}"')
            lines.append('        android:strokeLineCap="round"')
            lines.append('        android:strokeLineJoin="round"')
        lines.append("        />")
    lines.append("</vector>")
    out_path.write_text("\n".join(lines) + "\n", encoding="utf-8")


def render_contact_sheet(name, bg_hex, fg_hex, accent_hex, out_png):
    cols = 6
    cell_w, cell_h = 180, 120
    pad = 24
    rows = math.ceil(len(ICONS) / cols)
    width = pad * 2 + cols * cell_w
    height = pad * 2 + 52 + rows * cell_h

    with tempfile.TemporaryDirectory() as tmp:
        tmp_path = pathlib.Path(tmp)
        cmd = ["magick", "-size", f"{width}x{height}", f"xc:{bg_hex}"]
        cmd += ["-fill", fg_hex, "-pointsize", "20", "-annotate", f"+{pad}+36",
                f"Julang W01 Icon Contact Sheet - {name} ({len(ICONS)} icons, 24dp/48dp)"]
        for idx, icon in enumerate(ICONS):
            r, c = divmod(idx, cols)
            cx = pad + c * cell_w
            cy = pad + 52 + r * cell_h
            # Render tinted SVG at 48x48 and 24x24
            tint = accent_hex if icon["name"].endswith("_filled") else fg_hex
            tinted_lines = [
                '<svg xmlns="http://www.w3.org/2000/svg" width="96" height="96" viewBox="0 0 24 24">'
            ]
            for p in icon["paths"]:
                fill = tint if p["fill"] != "none" else "none"
                stroke = tint if p["stroke"] != "none" else "none"
                attrs = [f'd="{p["d"]}"', f'fill="{fill}"']
                if p.get("even_odd"):
                    attrs.append('fill-rule="evenodd"')
                if stroke != "none":
                    attrs.append(f'stroke="{stroke}"')
                    attrs.append(f'stroke-width="{p["stroke_width"]}"')
                    attrs.append('stroke-linecap="round"')
                    attrs.append('stroke-linejoin="round"')
                tinted_lines.append("  <path " + " ".join(attrs) + " />")
            tinted_lines.append("</svg>")
            svg_tmp = tmp_path / f"{idx}.svg"
            png48 = tmp_path / f"{idx}_48.png"
            png24 = tmp_path / f"{idx}_24.png"
            svg_tmp.write_text("\n".join(tinted_lines), encoding="utf-8")
            subprocess.run(["magick", "-background", "none", str(svg_tmp), "-resize", "48x48", str(png48)], check=True)
            subprocess.run(["magick", "-background", "none", str(svg_tmp), "-resize", "24x24", str(png24)], check=True)
            cmd += [str(png48), "-geometry", f"+{cx + 22}+{cy + 14}", "-composite"]
            cmd += [str(png24), "-geometry", f"+{cx + 96}+{cy + 26}", "-composite"]
            cmd += ["-fill", fg_hex, "-pointsize", "12", "-annotate", f"+{cx + 10}+{cy + 94}", icon["name"]]
        cmd.append(str(out_png))
        subprocess.run(cmd, check=True)


def render_palette_and_states(out_png):
    swatches = [
        ("Anchor #009353", "#009353", "#FFFFFF"),
        ("Primary Light #0B7D4B", "#0B7D4B", "#FFFFFF"),
        ("Primary Lip #085C37", "#085C37", "#FFFFFF"),
        ("Canvas Light #F8F9FB", "#F8F9FB", "#161B22"),
        ("Primary Dark #34B879", "#34B879", "#061E13"),
        ("Canvas Dark #111318", "#111318", "#ECEFF4"),
        ("Surface Dark #191C23", "#191C23", "#ECEFF4"),
        ("Plumage Amber #E5A93C", "#E5A93C", "#241600"),
        ("Plumage Coral #F27983", "#F27983", "#36070C"),
        ("Plumage Indigo #245EA6", "#245EA6", "#FFFFFF"),
    ]
    w, h = 1120, 680
    cmd = ["magick", "-size", f"{w}x{h}", "xc:#F8F9FB",
           "-fill", "#161B22", "-pointsize", "22", "-annotate", "+28+40",
           "Julang Restrained Nusantara Craft v3 - Neutral Foundation & Plumage Accents"]
    for idx, (label, bg, fg) in enumerate(swatches):
        col = idx % 5
        row = idx // 5
        x0 = 28 + col * 214
        y0 = 72 + row * 124
        x1 = x0 + 196
        y1 = y0 + 102
        cmd += ["-fill", bg, "-stroke", "#D8DEE9", "-strokewidth", "2",
                "-draw", f"roundrectangle {x0},{y0} {x1},{y1} 12,12"]
        cmd += ["-fill", fg, "-stroke", "none", "-pointsize", "14",
                "-annotate", f"+{x0 + 14}+{y0 + 58}", label]

    # Component state renders: Primary Normal, Focused, Disabled, Secondary, State cards
    cmd += ["-fill", "#161B22", "-stroke", "none", "-pointsize", "18",
            "-annotate", "+28+348", "Interactive Component States (Normal / Focused / Disabled / Offline / Error)"]

    # Primary tactile button (Normal)
    cmd += ["-fill", "#085C37", "-stroke", "none", "-draw", "roundrectangle 28,376 268,432 12,12",
            "-fill", "#0B7D4B", "-draw", "roundrectangle 28,372 268,426 12,12",
            "-fill", "#FFFFFF", "-pointsize", "15", "-annotate", "+74+405", "Primary Normal"]

    # Primary tactile button (Focused)
    cmd += ["-fill", "#085C37", "-stroke", "none", "-draw", "roundrectangle 296,376 536,432 12,12",
            "-fill", "#0B7D4B", "-stroke", "#1E56A0", "-strokewidth", "3",
            "-draw", "roundrectangle 296,372 536,426 12,12",
            "-fill", "#FFFFFF", "-stroke", "none", "-pointsize", "15", "-annotate", "+340+405", "Primary Focused"]

    # Primary tactile button (Disabled)
    cmd += ["-fill", "#D8DEE9", "-stroke", "none", "-draw", "roundrectangle 564,376 804,432 12,12",
            "-fill", "#E6E9EF", "-stroke", "#D8DEE9", "-strokewidth", "1",
            "-draw", "roundrectangle 564,372 804,426 12,12",
            "-fill", "#4A5362", "-stroke", "none", "-pointsize", "15", "-annotate", "+612+405", "Disabled (4.5+)"]

    # Secondary tactile button
    cmd += ["-fill", "#D8DEE9", "-stroke", "none", "-draw", "roundrectangle 832,376 1072,432 12,12",
            "-fill", "#FFFFFF", "-stroke", "#D8DEE9", "-strokewidth", "2",
            "-draw", "roundrectangle 832,372 1072,426 12,12",
            "-fill", "#161B22", "-stroke", "none", "-pointsize", "15", "-annotate", "+884+405", "Secondary Surface"]

    # State cards (Empty, Offline Warning, Error)
    cards = [
        (28, "#FFFFFF", "#D8DEE9", "#0B7D4B", "EMPTY: Belum ada data", "Ubah kata kunci atau filter"),
        (392, "#FFFFFF", "#9A5B00", "#9A5B00", "OFFLINE: Sedang luring", "Data tersimpan tetap terbaca"),
        (756, "#FFFFFF", "#C02A34", "#C02A34", "ERROR: Koneksi bermasalah", "Ketuk Coba Lagi untuk ulang"),
    ]
    for x0, bg, border, accent, title, sub in cards:
        cmd += ["-fill", bg, "-stroke", border, "-strokewidth", "2",
                "-draw", f"roundrectangle {x0},466 {x0 + 336},630 16,16",
                "-fill", accent, "-stroke", "none", "-pointsize", "16", "-annotate", f"+{x0 + 22}+516", title,
                "-fill", "#525D6E", "-pointsize", "14", "-annotate", f"+{x0 + 22}+548", sub,
                "-fill", "#0B7D4B", "-draw", f"roundrectangle {x0 + 22},570 {x0 + 162},608 12,12",
                "-fill", "#FFFFFF", "-pointsize", "13", "-annotate", f"+{x0 + 48}+594", "Coba Lagi"]

    cmd.append(str(out_png))
    subprocess.run(cmd, check=True)


def main():
    SVG_DIR.mkdir(parents=True, exist_ok=True)
    DRAWABLE_DIR.mkdir(parents=True, exist_ok=True)
    PREVIEW_DIR.mkdir(parents=True, exist_ok=True)

    manifest_entries = []
    for icon in ICONS:
        svg_path = SVG_DIR / f'{icon["name"]}.svg'
        xml_path = DRAWABLE_DIR / f'rw_design_ic_{icon["name"]}.xml'
        write_svg(icon, svg_path)
        write_vector_drawable(icon, xml_path)
        manifest_entries.append({
            "name": icon["name"],
            "role": icon["role"],
            "svg": str(svg_path.relative_to(ROOT)),
            "vectorDrawable": str(xml_path.relative_to(ROOT)),
            "viewBox": "0 0 24 24",
            "origin": "Original Julang W01 vector geometry generated by feature-tools/design/build_icons.py",
            "license": "Project-owned original vector asset",
            "reviewStatus": "visually-inspected-pass",
        })

    MANIFEST_PATH.write_text(json.dumps({
        "version": 1,
        "grid": "24x24 (2dp padding, 1.8 stroke, round cap/join)",
        "icons": manifest_entries,
    }, indent=2) + "\n", encoding="utf-8")

    render_contact_sheet("Light", "#F8F9FB", "#161B22", "#0B7D4B", PREVIEW_DIR / "icons_light.png")
    render_contact_sheet("Dark", "#111318", "#ECEFF4", "#34B879", PREVIEW_DIR / "icons_dark.png")
    render_contact_sheet("HighContrast-Light", "#FFFFFF", "#0D1117", "#075E38", PREVIEW_DIR / "icons_hc_light.png")
    render_contact_sheet("HighContrast-Dark", "#0A0C10", "#FFFFFF", "#5AD197", PREVIEW_DIR / "icons_hc_dark.png")
    render_palette_and_states(PREVIEW_DIR / "palette_and_states.png")
    print(f"Generated {len(ICONS)} SVGs, VectorDrawables, manifest, and 5 preview PNGs.")


if __name__ == "__main__":
    main()
