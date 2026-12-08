#!/usr/bin/env python3
"""Generate Nusantara Canopy Craft editorial illustrations for W05 Discover & Recognition.

Produces 4 palette-matched SVGs, Android VectorDrawables (`rw_discover_journey.xml` &
`rw_discover_demo_candi.xml`), SHA-256 manifest, and PNG visual previews via ImageMagick RSVG.
No third-party assets or photographic reproductions.
"""
from pathlib import Path
import hashlib
import json
import subprocess
import tempfile

ROOT = Path(__file__).resolve().parents[2]

PALETTES = {
    "light": {
        "canvas": "#F7F5EE",
        "surface": "#FFFFFF",
        "surface_elevated": "#EFF4F0",
        "primary_container": "#D4F3E3",
        "primary": "#007A45",
        "primary_lip": "#005A32",
        "ink": "#13241D",
        "accent_saffron": "#9A5B00",
    },
    "dark": {
        "canvas": "#0F1714",
        "surface": "#17231E",
        "surface_elevated": "#1F2F28",
        "primary_container": "#0F462C",
        "primary": "#4CE09B",
        "primary_lip": "#22A86B",
        "ink": "#EDF4F0",
        "accent_saffron": "#F7B955",
    },
    "hc_light": {
        "canvas": "#FFFFFF",
        "surface": "#FFFFFF",
        "surface_elevated": "#EDF3EF",
        "primary_container": "#CDEEE0",
        "primary": "#005C33",
        "primary_lip": "#003D22",
        "ink": "#0D1512",
        "accent_saffron": "#734200",
    },
    "hc_dark": {
        "canvas": "#080D0B",
        "surface": "#101915",
        "surface_elevated": "#18241F",
        "primary_container": "#0E472D",
        "primary": "#6BF2B3",
        "primary_lip": "#33C784",
        "ink": "#FFFFFF",
        "accent_saffron": "#FFD180",
    },
}

# Token mapping from palette semantic key -> W01 @color resource (fallback-safe)
COLOR_RES_MAP = {
    "canvas": "@color/rw_design_canvas",
    "surface": "@color/rw_design_surface",
    "surface_elevated": "@color/rw_design_surface",
    "primary_container": "@color/rw_design_primary_container",
    "primary": "@color/rw_design_primary",
    "primary_lip": "@color/rw_design_primary_lip",
    "ink": "@color/rw_design_ink",
    "accent_saffron": "@color/rw_design_accent_saffron",
}

def circle_d(cx: float, cy: float, r: float) -> str:
    return f"M{cx:.1f},{cy - r:.1f} A{r:.1f},{r:.1f} 0 1,1 {cx - 0.1:.1f},{cy - r:.1f} Z"


# Rich Nusantara heritage valley composition (360 x 180)
JOURNEY_PATHS = [
    ("sky-glow", "canvas", 1.0, "M0,0 L360,0 L360,180 L0,180 Z"),
    ("sky-tint", "primary_container", 0.35, "M0,0 L360,0 L360,120 L0,120 Z"),
    ("sun-halo", "accent_saffron", 0.18, circle_d(296, 40, 26)),
    ("sun-disc", "accent_saffron", 0.92, circle_d(296, 40, 14)),
    ("sun-beam", "primary_container", 0.24, "M186,0 L360,0 L282,164 L106,164 Z"),
    ("cloud-far", "surface", 0.72, "M36,36 C36,27 47,23 55,28 C61,15 80,17 85,29 C96,28 103,35 101,42 L36,42 C29,42 29,36 36,36 Z"),
    ("cloud-mid", "surface", 0.50, "M138,24 C138,18 146,16 152,19 C156,11 169,12 172,20 C179,19 184,24 182,29 L138,29 C133,29 133,24 138,24 Z"),
    ("volcano-silhouette", "primary_container", 0.88, "M0,118 C28,96 52,58 76,56 C90,55 98,66 118,86 C144,68 170,76 202,94 C242,66 286,74 360,104 L360,180 L0,180 Z"),
    ("mid-hills", "primary", 0.40, "M0,124 C45,104 92,102 146,118 C206,104 268,94 360,114 L360,180 L0,180 Z"),
    # Balinese / Nusantara tiered Meru pavilion on mid-left ridge
    ("meru-base", "primary_lip", 0.90, "M86,110 L118,110 L121,115 L83,115 Z"),
    ("meru-body", "surface", 0.92, "M91,98 L113,98 L113,110 L91,110 Z"),
    ("meru-roof-1", "primary_lip", 0.90, "M84,98 L102,88 L120,98 Z"),
    ("meru-roof-2", "primary", 0.95, "M89,89 L102,80 L115,89 Z"),
    ("meru-roof-3", "primary_lip", 1.0, "M94,81 L102,71 L110,81 Z"),
    # Palm silhouette behind hillside
    ("palm-trunk", "primary_lip", 0.90, "M294,126 C297,104 303,84 313,68 L317,70 C308,86 303,105 300,126 Z"),
    ("palm-frond-1", "primary_lip", 0.92, "M314,68 C298,58 282,63 272,73 C286,70 301,71 314,72 Z"),
    ("palm-frond-2", "primary_lip", 0.92, "M315,67 C305,51 291,47 278,52 C292,55 304,61 314,70 Z"),
    ("palm-frond-3", "primary_lip", 0.92, "M316,68 C327,54 342,54 352,63 C340,63 328,66 317,71 Z"),
    ("palm-frond-4", "primary_lip", 0.88, "M317,70 C331,66 346,72 353,84 C341,78 329,74 316,73 Z"),
    # Rolling emerald foreground terrain
    ("fg-hill-back", "primary", 0.88, "M0,136 C64,114 134,128 198,124 C258,120 310,104 360,122 L360,180 L0,180 Z"),
    ("fg-hill-front", "primary_lip", 0.96, "M0,148 C76,128 158,144 236,136 C288,131 330,118 360,128 L360,180 L0,180 Z"),
    # Hero Candi pavilion center-right
    ("candi-shadow", "primary_container", 0.30, "M168,124 L276,124 L286,131 L160,131 Z"),
    ("candi-plinth-lower", "surface", 0.98, "M172,115 L272,115 L275,124 L169,124 Z"),
    ("candi-plinth-upper", "surface_elevated", 1.0, "M181,106 L263,106 L266,115 L178,115 Z"),
    ("candi-wall", "canvas", 1.0, "M191,82 L253,82 L253,106 L191,106 Z"),
    ("candi-eave-lower", "primary_lip", 1.0, "M180,82 L205,68 L239,68 L264,82 Z"),
    ("candi-tier-mid", "primary", 1.0, "M197,68 L210,55 L234,55 L247,68 Z"),
    ("candi-tier-top", "primary_lip", 1.0, "M209,55 L222,40 L235,55 Z"),
    ("candi-finial", "accent_saffron", 1.0, "M220,30 L224,30 L225,40 L219,40 Z"),
    ("candi-gate", "primary_lip", 1.0, "M212,91 C212,81 232,81 232,91 L232,106 L212,106 Z"),
    ("candi-gate-inner", "primary_container", 0.85, "M216,93 C216,86 228,86 228,93 L228,106 L216,106 Z"),
    ("candi-niche-l", "accent_saffron", 0.92, "M198,88 L205,88 L205,98 L198,98 Z"),
    ("candi-niche-r", "accent_saffron", 0.92, "M239,88 L246,88 L246,98 L239,98 Z"),
    # Winding stone heritage trail
    ("trail-bed", "canvas", 0.96, "M108,180 C118,154 162,149 205,141 C236,136 242,128 225,124 L237,124 C264,132 238,148 198,156 C168,162 157,171 154,180 Z"),
    ("trail-stone-1", "primary_container", 0.85, "M142,164 C146,161 157,161 159,165 C158,169 144,169 142,164 Z"),
    ("trail-stone-2", "primary_container", 0.85, "M169,153 C173,150 183,150 185,154 C184,157 170,157 169,153 Z"),
    # Left & right tropical Nusantara framing canopy (emerald-toned in both light & dark)
    ("banyan-left", "primary_lip", 0.94, "M-8,86 C20,82 40,94 45,112 C62,114 70,130 58,146 L-8,146 Z"),
    ("leaf-monstera-l1", "primary", 1.0, "M18,166 C4,152 8,128 28,122 C44,138 40,158 18,166 Z"),
    ("leaf-monstera-l2", "primary_container", 0.92, "M42,174 C32,162 36,144 52,140 C64,152 60,168 42,174 Z"),
    ("leaf-fern-r1", "primary", 1.0, "M314,174 C300,154 306,128 328,120 C342,138 338,164 314,174 Z"),
    ("leaf-fern-r2", "primary_container", 0.88, "M336,180 C328,162 336,142 356,136 C366,154 358,172 336,180 Z"),
    ("flower-accent", "accent_saffron", 0.95, circle_d(80, 152, 4.5)),
]

# High-craft heritage candi artwork for Recognition example (360 x 240)
DEMO_CANDI_PATHS = [
    ("bg", "canvas", 1.0, "M0,0 L360,0 L360,240 L0,240 Z"),
    ("sky", "primary_container", 0.55, "M0,0 L360,0 L360,170 L0,170 Z"),
    ("sun-halo", "accent_saffron", 0.20, circle_d(276, 54, 34)),
    ("sun", "accent_saffron", 0.95, circle_d(276, 54, 18)),
    ("mount-far", "primary", 0.32, "M0,156 C52,118 98,92 146,120 C196,90 258,108 360,144 L360,240 L0,240 Z"),
    ("ground-mid", "primary", 0.82, "M0,180 C94,162 218,160 360,182 L360,240 L0,240 Z"),
    ("ground-front", "primary_lip", 1.0, "M0,196 C120,184 240,186 360,200 L360,240 L0,240 Z"),
    # Multi-tiered Javanese Candi with carved ratna corner spires
    ("terrace-1", "primary_lip", 1.0, "M84,186 L276,186 L286,198 L74,198 Z"),
    ("terrace-2", "surface", 0.98, "M100,168 L260,168 L268,186 L92,186 Z"),
    ("body-main", "canvas", 1.0, "M116,128 L244,128 L244,168 L116,168 Z"),
    ("cornice-1", "primary_lip", 1.0, "M106,121 L254,121 L248,130 L112,130 Z"),
    ("spire-l1", "primary_lip", 1.0, "M110,121 L118,103 L126,121 Z"),
    ("spire-r1", "primary_lip", 1.0, "M234,121 L242,103 L250,121 Z"),
    ("tier-2", "primary", 0.95, "M126,98 L234,98 L242,121 L118,121 Z"),
    ("spire-l2", "primary", 1.0, "M128,98 L135,82 L142,98 Z"),
    ("spire-r2", "primary", 1.0, "M218,98 L225,82 L232,98 Z"),
    ("tier-3", "primary_lip", 1.0, "M142,74 L218,74 L228,98 L132,98 Z"),
    ("tier-4", "primary", 1.0, "M158,52 L202,52 L212,74 L148,74 Z"),
    ("crown", "primary_lip", 1.0, "M171,30 L189,30 L197,52 L163,52 Z"),
    ("stupa-tip", "accent_saffron", 1.0, "M177,19 L183,19 L185,30 L175,30 Z"),
    ("portal", "primary_lip", 1.0, "M162,140 C162,125 198,125 198,140 L198,168 L162,168 Z"),
    ("portal-inner", "primary_container", 0.85, "M168,143 C168,133 192,133 192,143 L192,168 L168,168 Z"),
    ("stairs", "surface_elevated", 0.98, "M158,168 L202,168 L214,198 L146,198 Z"),
    ("relief-l", "accent_saffron", 0.92, "M128,138 L148,138 L148,156 L128,156 Z"),
    ("relief-r", "accent_saffron", 0.92, "M212,138 L232,138 L232,156 L212,156 Z"),
    ("shrub-l", "primary", 1.0, "M36,220 C22,202 30,178 52,174 C68,190 62,212 36,220 Z"),
    ("shrub-r", "primary", 1.0, "M304,220 C292,200 302,178 326,174 C342,192 332,214 304,220 Z"),
]


# Stylized Heritage Thumbnails (64 x 64) for RecyclerView Place Cards
THUMB_CANDI_PATHS = [
    ("bg", "primary_container", 1.0, "M0,0 L64,0 L64,64 L0,64 Z"),
    ("sun", "accent_saffron", 0.90, circle_d(49, 15, 7)),
    ("hill", "primary", 0.35, "M0,48 C18,38 42,36 64,46 L64,64 L0,64 Z"),
    ("ground", "primary_lip", 1.0, "M0,52 L64,52 L64,64 L0,64 Z"),
    ("plinth", "surface", 1.0, "M16,46 L48,46 L50,52 L14,52 Z"),
    ("body", "canvas", 1.0, "M21,34 L43,34 L43,46 L21,46 Z"),
    ("tier1", "primary_lip", 1.0, "M18,34 L32,25 L46,34 Z"),
    ("tier2", "primary", 1.0, "M22,26 L32,18 L42,26 Z"),
    ("tier3", "primary_lip", 1.0, "M26,19 L32,11 L38,19 Z"),
    ("finial", "accent_saffron", 1.0, "M30.5,8 L33.5,8 L34,12 L30,12 Z"),
    ("door", "primary_lip", 1.0, "M28,38 C28,35 36,35 36,38 L36,46 L28,46 Z"),
]

THUMB_MUSEUM_PATHS = [
    ("bg", "primary_container", 1.0, "M0,0 L64,0 L64,64 L0,64 Z"),
    ("sun", "accent_saffron", 0.85, circle_d(16, 16, 6)),
    ("ground", "primary", 0.90, "M0,51 C20,46 44,46 64,51 L64,64 L0,64 Z"),
    ("step", "surface", 1.0, "M12,47 L52,47 L54,52 L10,52 Z"),
    ("wall", "canvas", 1.0, "M16,30 L48,30 L48,47 L16,47 Z"),
    ("roof-main", "primary_lip", 1.0, "M11,30 L32,17 L53,30 Z"),
    ("roof-ridge", "primary", 1.0, "M22,19 L32,12 L42,19 Z"),
    ("pillar-l", "primary_lip", 1.0, "M20,31 L23,31 L23,47 L20,47 Z"),
    ("pillar-r", "primary_lip", 1.0, "M41,31 L44,31 L44,47 L41,47 Z"),
    ("arch", "accent_saffron", 0.95, "M28,36 C28,33 36,33 36,36 L36,47 L28,47 Z"),
]

THUMB_HERITAGE_PATHS = [
    ("bg", "primary_container", 1.0, "M0,0 L64,0 L64,64 L0,64 Z"),
    ("sun", "accent_saffron", 0.90, circle_d(46, 17, 7)),
    ("mount", "primary", 0.42, "M0,46 C14,28 24,26 36,38 C46,28 54,32 64,42 L64,64 L0,64 Z"),
    ("hill", "primary_lip", 0.95, "M0,48 C22,38 42,44 64,38 L64,64 L0,64 Z"),
    ("palm-t", "primary_lip", 1.0, "M18,52 C20,40 22,30 26,22 L28,23 C25,31 23,40 21,52 Z"),
    ("palm-f1", "primary_lip", 1.0, "M26,22 C18,17 11,19 7,25 C14,23 20,23 26,24 Z"),
    ("palm-f2", "primary_lip", 1.0, "M27,22 C34,17 42,19 46,25 C39,23 33,23 27,24 Z"),
    ("trail", "canvas", 0.96, "M26,64 C30,52 38,48 46,44 L51,45 C42,50 37,56 35,64 Z"),
]


def render_svg(width: int, height: int, paths, palette: dict[str, str]) -> str:
    lines = [f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 {width} {height}" width="{width}" height="{height}">']
    for name, color_key, alpha, d in paths:
        fill = palette[color_key]
        op = f' fill-opacity="{alpha:.2f}"' if alpha < 0.99 else ""
        lines.append(f'  <path id="{name}" fill="{fill}"{op} d="{d}"/>')
    lines.append("</svg>")
    return "\n".join(lines) + "\n"


def render_vector_drawable(width: int, height: int, paths) -> str:
    # Keep intrinsic dp <= 200 to satisfy Android VectorRaster lint while preserving full viewport resolution
    dp_w = width // 2 if width > 200 else width
    dp_h = height // 2 if width > 200 else height
    lines = [
        f'<vector xmlns:android="http://schemas.android.com/apk/res/android" '
        f'android:width="{dp_w}dp" android:height="{dp_h}dp" '
        f'android:viewportWidth="{width}" android:viewportHeight="{height}">'
    ]
    for name, color_key, alpha, d in paths:
        res_color = COLOR_RES_MAP[color_key]
        op = f' android:fillAlpha="{alpha:.2f}"' if alpha < 0.99 else ""
        lines.append(f'    <path android:name="{name}" android:fillColor="{res_color}"{op} android:pathData="{d}"/>')
    lines.append("</vector>")
    return "\n".join(lines) + "\n"


def main() -> None:
    illus_dir = ROOT / "assets/discover/illustrations"
    illus_dir.mkdir(parents=True, exist_ok=True)
    for variant, palette in PALETTES.items():
        (illus_dir / f"journey_{variant}.svg").write_text(render_svg(360, 180, JOURNEY_PATHS, palette), encoding="utf-8")

    vec_journey = ROOT / "app/src/main/res/drawable/rw_discover_journey.xml"
    vec_journey.parent.mkdir(parents=True, exist_ok=True)
    vec_journey.write_text(render_vector_drawable(360, 180, JOURNEY_PATHS), encoding="utf-8")

    vec_demo = ROOT / "app/src/main/res/drawable/rw_discover_demo_candi.xml"
    vec_demo.write_text(render_vector_drawable(360, 240, DEMO_CANDI_PATHS), encoding="utf-8")

    vec_thumb_candi = ROOT / "app/src/main/res/drawable/rw_discover_thumb_candi.xml"
    vec_thumb_candi.write_text(render_vector_drawable(64, 64, THUMB_CANDI_PATHS), encoding="utf-8")
    vec_thumb_museum = ROOT / "app/src/main/res/drawable/rw_discover_thumb_museum.xml"
    vec_thumb_museum.write_text(render_vector_drawable(64, 64, THUMB_MUSEUM_PATHS), encoding="utf-8")
    vec_thumb_heritage = ROOT / "app/src/main/res/drawable/rw_discover_thumb_heritage.xml"
    vec_thumb_heritage.write_text(render_vector_drawable(64, 64, THUMB_HERITAGE_PATHS), encoding="utf-8")

    preview_dir = ROOT / "docs/julang/packages/W05/previews"
    preview_dir.mkdir(parents=True, exist_ok=True)
    with tempfile.TemporaryDirectory() as tmp:
        demo_svg = Path(tmp) / "demo_candi.svg"
        demo_svg.write_text(render_svg(360, 240, DEMO_CANDI_PATHS, PALETTES["light"]), encoding="utf-8")
        subprocess.run(["magick", f"rsvg:{illus_dir / 'journey_light.svg'}", "-resize", "720x360", str(preview_dir / "journey_light.png")], check=True)
        subprocess.run(["magick", f"rsvg:{illus_dir / 'journey_dark.svg'}", "-resize", "720x360", str(preview_dir / "journey_dark.png")], check=True)
        subprocess.run(["magick", f"rsvg:{demo_svg}", "-resize", "720x480", str(preview_dir / "demo_candi.png")], check=True)

    manifest = {
        "author": "Julang W05 original Nusantara Canopy Craft geometry",
        "license": "CC0-1.0",
        "meaning": "Original Nusantara heritage illustration; not a photograph or site reconstruction",
        "command": "python3 feature-tools/discover/build_scene.py",
        "files": [],
    }
    for p in [*sorted(illus_dir.glob("*.svg")), vec_journey, vec_demo, vec_thumb_candi, vec_thumb_museum, vec_thumb_heritage]:
        manifest["files"].append({
            "path": str(p.relative_to(ROOT)),
            "sha256": hashlib.sha256(p.read_bytes()).hexdigest(),
        })
    (illus_dir / "manifest.json").write_text(json.dumps(manifest, indent=2) + "\n", encoding="utf-8")
    print("W05 Nusantara Canopy Craft illustrations regenerated cleanly.")


if __name__ == "__main__":
    main()
