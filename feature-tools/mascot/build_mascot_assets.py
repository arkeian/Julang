#!/usr/bin/env python3
"""Reproducible high-craft W02 asset generator for Julang Sulawesi mascot, Lottie baselines,
and #009353 Nusantara parallax startup scene.

Reads /home/fedora/Cofiles/Julang Rework Project/julang-color-v27.svg strictly read-only,
verifies SHA-256 e17e2f55747736e68db8513910ee23384511d75009b30bfd669654567e63e399,
preserves exact IDLE silhouette & palette, builds cubic-Bezier morphable 3-tier feathered wings
and sculpted Nusantara landscape assets, exports JSON rigs/scenes for Android Java runtime,
and renders PNG contact sheets + GIF animation reels for mandatory visual QA.
"""
from __future__ import annotations

import hashlib
import html
import json
import math
import os
import subprocess
import tempfile
import xml.etree.ElementTree as ET
from pathlib import Path

EXPECTED_MASTER_SHA256 = "e17e2f55747736e68db8513910ee23384511d75009b30bfd669654567e63e399"
DEFAULT_MASTER_SVG = Path("/home/fedora/Cofiles/Julang Rework Project/julang-color-v27.svg")

# Cubic-Bezier morphable feathered wing template builder.
# Every wing tier uses the EXACT same vertex structure (M p0 C ... (6 cubics) Z)
# so keyframes morph smoothly vertex-for-vertex in both Python and Java Canvas!
WingPoly = list[tuple[float, float]]  # 19 points: anchor + 6*(c1, c2, end)


def build_closed_cubic_d(pts: list[tuple[float, float]]) -> str:
    if len(pts) != 19:
        raise ValueError(f"Expected 19 points (anchor + 6 cubics), got {len(pts)}")
    parts = [f"M {pts[0][0]:.2f} {pts[0][1]:.2f}"]
    for i in range(6):
        c1 = pts[1 + i * 3]
        c2 = pts[2 + i * 3]
        en = pts[3 + i * 3]
        parts.append(f"C {c1[0]:.2f} {c1[1]:.2f} {c2[0]:.2f} {c2[1]:.2f} {en[0]:.2f} {en[1]:.2f}")
    parts.append("Z")
    return " ".join(parts)


def make_feathered_wing_pts(
    sx: float,
    sy: float,
    ex: float,
    ey: float,
    span_width: float,
    arch: float,
    tip_sweep: float,
) -> list[tuple[float, float]]:
    """Constructs a lush, rounded, Duolingo/v27-style feathered wing (6 cubics = 19 pts).

    No pointy shark-fin triangles: wide rounded primary tip + smooth double-scalloped trailing edge
    + tucked convex shoulder returning cleanly inside the torso.
    """
    dx = ex - sx
    dy = ey - sy
    length = max(1.0, math.hypot(dx, dy))
    ux, uy = dx / length, dy / length
    # Normal pointing away from trailing edge toward leading edge
    nx, ny = -uy, ux
    if ny > 0:
        nx, ny = -nx, -ny

    def pt(along: float, perp: float) -> tuple[float, float]:
        return (sx + ux * length * along + nx * perp, sy + uy * length * along + ny * perp)

    p0 = pt(0.0, 22.0)  # tucked upper back shoulder inside torso
    # Leading edge rises with lush rounded shoulder -> broad rounded wingtip
    c0a = pt(0.28, arch * 0.95)
    c0b = pt(0.68, arch * 0.85)
    p1 = pt(0.92, arch * 0.25)

    # Broad rounded wingtip (like a real hornbill outer primary feather fan, not a sharp point!)
    c1a = (ex + ux * 36.0 + nx * arch * 0.10, ey + uy * 36.0 + ny * arch * 0.10)
    c1b = (ex + ux * 28.0 - nx * span_width * 0.45, ey + uy * 28.0 - ny * span_width * 0.45)
    p2 = pt(0.86, -span_width * 0.56)

    # First rounded secondary feather lobe
    c2a = pt(0.76, -span_width * 0.52)
    c2b = (pt(0.70, -span_width * 0.84)[0] + ux * tip_sweep * 0.35, pt(0.70, -span_width * 0.84)[1] + uy * tip_sweep * 0.35)
    p3 = pt(0.58, -span_width * 0.78)

    # Second rounded trailing feather lobe
    c3a = (pt(0.52, -span_width * 0.72)[0] - ux * 16.0, pt(0.52, -span_width * 0.72)[1] - uy * 16.0)
    c3b = (pt(0.42, -span_width * 0.96)[0] + ux * tip_sweep * 0.25, pt(0.42, -span_width * 0.96)[1] + uy * tip_sweep * 0.25)
    p4 = pt(0.28, -span_width * 0.82)

    # Smooth rounded lower cuff tucking back into torso
    c4a = pt(0.16, -span_width * 0.74)
    c4b = pt(0.04, -span_width * 0.62)
    p5 = pt(-0.04, -span_width * 0.44)

    # Inner shoulder return edge inside torso
    c5a = pt(-0.08, -span_width * 0.20)
    c5b = pt(-0.06, 6.0)

    return [
        p0,
        c0a, c0b, p1,
        c1a, c1b, p2,
        c2a, c2b, p3,
        c3a, c3b, p4,
        c4a, c4b, p5,
        c5a, c5b, p0,
    ]


def build_morphable_wings() -> dict[str, dict[str, list[tuple[float, float]]]]:
    """Exact matched-topology morphable rounded feathered wings modeled on julang-color-v27."""
    # Near wing rooted smoothly at back shoulder (736, 710)
    near_up = {
        "primary": make_feathered_wing_pts(736, 710, 1082, 490, span_width=185, arch=78, tip_sweep=22),
        "secondary": make_feathered_wing_pts(736, 710, 976, 545, span_width=155, arch=70, tip_sweep=16),
        "cover": make_feathered_wing_pts(736, 710, 886, 602, span_width=122, arch=58, tip_sweep=10),
    }
    near_mid = {
        "primary": make_feathered_wing_pts(736, 710, 1130, 692, span_width=188, arch=64, tip_sweep=24),
        "secondary": make_feathered_wing_pts(736, 710, 1010, 700, span_width=156, arch=58, tip_sweep=18),
        "cover": make_feathered_wing_pts(736, 710, 902, 706, span_width=124, arch=48, tip_sweep=12),
    }
    near_down = {
        "primary": make_feathered_wing_pts(736, 710, 1020, 995, span_width=182, arch=62, tip_sweep=20),
        "secondary": make_feathered_wing_pts(736, 710, 932, 916, span_width=150, arch=54, tip_sweep=15),
        "cover": make_feathered_wing_pts(736, 710, 846, 838, span_width=118, arch=46, tip_sweep=10),
    }

    # Far wing rises gently above upper back shoulder (672, 605) - sleek & curved!
    far_up = {
        "primary": make_feathered_wing_pts(672, 605, 892, 345, span_width=142, arch=64, tip_sweep=18),
        "secondary": make_feathered_wing_pts(672, 605, 822, 412, span_width=120, arch=54, tip_sweep=14),
        "cover": make_feathered_wing_pts(672, 605, 758, 480, span_width=94, arch=42, tip_sweep=9),
    }
    far_mid = {
        "primary": make_feathered_wing_pts(672, 605, 908, 475, span_width=140, arch=52, tip_sweep=16),
        "secondary": make_feathered_wing_pts(672, 605, 834, 512, span_width=118, arch=44, tip_sweep=12),
        "cover": make_feathered_wing_pts(672, 605, 764, 548, span_width=92, arch=34, tip_sweep=8),
    }
    far_down = {
        "primary": make_feathered_wing_pts(672, 605, 854, 712, span_width=132, arch=44, tip_sweep=12),
        "secondary": make_feathered_wing_pts(672, 605, 796, 692, span_width=110, arch=38, tip_sweep=10),
        "cover": make_feathered_wing_pts(672, 605, 742, 668, span_width=86, arch=30, tip_sweep=6),
    }

    # Friendly wave / greeting wing (gentle curved wing lifting smoothly from shoulder!)
    wave_a = {
        "primary": make_feathered_wing_pts(742, 704, 1052, 646, span_width=174, arch=60, tip_sweep=16),
        "secondary": make_feathered_wing_pts(742, 704, 960, 668, span_width=142, arch=52, tip_sweep=12),
        "cover": make_feathered_wing_pts(742, 704, 874, 686, span_width=112, arch=42, tip_sweep=8),
    }
    wave_b = {
        "primary": make_feathered_wing_pts(742, 704, 1020, 526, span_width=174, arch=66, tip_sweep=16),
        "secondary": make_feathered_wing_pts(742, 704, 938, 578, span_width=142, arch=56, tip_sweep=12),
        "cover": make_feathered_wing_pts(742, 704, 862, 626, span_width=112, arch=46, tip_sweep=8),
    }

    return dict(
        near_up=near_up, near_mid=near_mid, near_down=near_down,
        far_up=far_up, far_mid=far_mid, far_down=far_down,
        wave_a=wave_a, wave_b=wave_b,
    )


MORPH_WINGS = build_morphable_wings()


def lerp_pts(a: WingPoly, b: WingPoly, t: float) -> WingPoly:
    t = max(0.0, min(1.0, t))
    return [(pa[0] + (pb[0] - pa[0]) * t, pa[1] + (pb[1] - pa[1]) * t) for pa, pb in zip(a, b)]


# 12 curated semantic poses matching v27 faithfulness + fluid expressions
# eye_mode: "open", "blink", "happy", "curious", "rest"
POSES = [
    ("IDLE", "Siaga (Sesuai v27)", dict(wing_mode="folded", morph=0.0, far_vis=False, head=0.0, hx=0.0, hy=0.0, jaw=0.0, eye_mode="open", px=0.0, py=0.0, folded_rot=0.0, tail=0.0, breath=1.0, feet_tuck=0.0, body_rot=0.0, body_y=0.0)),
    ("BLINK", "Kedip Alami", dict(wing_mode="folded", morph=0.0, far_vis=False, head=1.2, hx=0.0, hy=2.0, jaw=0.0, eye_mode="blink", px=0.0, py=0.0, folded_rot=-1.0, tail=0.5, breath=0.992, feet_tuck=0.0, body_rot=0.0, body_y=2.0)),
    ("WELCOME", "Sambut Hangat", dict(wing_mode="wave", morph=0.72, far_vis=False, head=-5.0, hx=-6.0, hy=-4.0, jaw=13.0, eye_mode="happy", px=-4.0, py=-2.0, folded_rot=0.0, tail=7.0, breath=1.02, feet_tuck=0.0, body_rot=-3.0, body_y=-10.0)),
    ("WAVE", "Melambai", dict(wing_mode="wave", morph=0.92, far_vis=False, head=-4.0, hx=-4.0, hy=-2.0, jaw=5.0, eye_mode="open", px=-5.0, py=0.0, folded_rot=0.0, tail=5.0, breath=1.01, feet_tuck=0.0, body_rot=-2.0, body_y=-4.0)),
    ("FLY_UP", "Terbang (Angkat)", dict(wing_mode="fly", morph=-0.90, far_vis=True, head=6.0, hx=-6.0, hy=4.0, jaw=2.0, eye_mode="open", px=-8.0, py=-2.0, folded_rot=0.0, tail=8.0, breath=0.985, feet_tuck=1.0, body_rot=-16.0, body_y=12.0)),
    ("FLY_DOWN", "Terbang (Kepak)", dict(wing_mode="fly", morph=0.90, far_vis=True, head=4.0, hx=-8.0, hy=-2.0, jaw=4.0, eye_mode="open", px=-8.0, py=-2.0, folded_rot=0.0, tail=-7.0, breath=1.02, feet_tuck=1.0, body_rot=-18.0, body_y=-18.0)),
    ("LAND", "Mendarat", dict(wing_mode="fly", morph=-0.25, far_vis=True, head=3.0, hx=-6.0, hy=4.0, jaw=7.0, eye_mode="open", px=-4.0, py=4.0, folded_rot=0.0, tail=-12.0, breath=0.96, feet_tuck=0.15, body_rot=5.0, body_y=20.0)),
    ("THINK", "Berpikir", dict(wing_mode="folded", morph=0.0, far_vis=False, head=10.0, hx=8.0, hy=-4.0, jaw=0.0, eye_mode="curious", px=11.0, py=-10.0, folded_rot=-5.0, tail=-3.0, breath=1.0, feet_tuck=0.0, body_rot=3.0, body_y=0.0)),
    ("SPEAK", "Berbicara", dict(wing_mode="wave", morph=0.22, far_vis=False, head=-4.0, hx=-8.0, hy=-2.0, jaw=18.0, eye_mode="open", px=-6.0, py=0.0, folded_rot=0.0, tail=4.0, breath=1.01, feet_tuck=0.0, body_rot=-2.0, body_y=-4.0)),
    ("CELEBRATE", "Rayakan!", dict(wing_mode="fly", morph=-0.88, far_vis=True, head=-10.0, hx=-8.0, hy=-10.0, jaw=20.0, eye_mode="happy", px=-4.0, py=-4.0, folded_rot=0.0, tail=13.0, breath=1.04, feet_tuck=0.25, body_rot=-6.0, body_y=-26.0)),
    ("REASSURE", "Tenang / Galat", dict(wing_mode="folded", morph=0.0, far_vis=False, head=12.0, hx=8.0, hy=6.0, jaw=4.0, eye_mode="curious", px=6.0, py=6.0, folded_rot=4.0, tail=-9.0, breath=0.98, feet_tuck=0.0, body_rot=5.0, body_y=6.0)),
    ("REST", "Istirahat / Luring", dict(wing_mode="folded", morph=0.0, far_vis=False, head=9.0, hx=6.0, hy=14.0, jaw=0.0, eye_mode="rest", px=0.0, py=6.0, folded_rot=2.0, tail=-5.0, breath=0.985, feet_tuck=0.0, body_rot=2.0, body_y=12.0)),
]

MOUTH_CAVITY_D = (
    "M 232.0 442.0 "
    "C 305.0 416.0 398.0 404.0 468.0 412.0 "
    "C 476.0 426.0 472.0 448.0 445.0 456.0 "
    "C 376.0 464.0 296.0 460.0 232.0 442.0 Z"
)
MOUTH_TONGUE_D = (
    "M 345.0 438.0 "
    "C 385.0 424.0 434.0 426.0 456.0 440.0 "
    "C 436.0 454.0 385.0 456.0 345.0 438.0 Z"
)
EYE_WHITE_D = (
    "M 559.436723 283.991655 "
    "C 567.377092 283.016701 575.317461 282.041746 583.257830 281.066791 "
    "C 606.280891 278.239915 627.236405 294.612157 630.063281 317.635217 "
    "C 632.419422 336.824443 634.775563 356.013668 637.131703 375.202894 "
    "C 639.958580 398.225954 623.586338 419.181468 600.563277 422.008345 "
    "C 592.622908 422.983299 584.682539 423.958254 576.742170 424.933209 "
    "C 553.719109 427.760085 532.763595 411.387843 529.936719 388.364783 "
    "C 527.580578 369.175557 525.224437 349.986332 522.868297 330.797106 "
    "C 520.041420 307.774046 536.413662 286.818532 559.436723 283.991655 Z"
)
NECK_FILLER_D = (
    "M 488.0 742.0 C 520.0 715.0 660.0 705.0 732.0 740.0 "
    "C 742.0 800.0 698.0 872.0 618.0 882.0 "
    "C 535.0 890.0 478.0 842.0 488.0 742.0 Z"
)
EYE_MASK_FILL_D = "M 495 255 L 665 255 L 665 448 L 495 448 Z"
EYELID_BLINK_ARC_D = "M 536 355 C 556 376 602 374 622 350"
EYELID_HAPPY_ARC_D = "M 538 366 C 558 336 600 334 620 362"
EYELID_CURIOUS_LID_D = "M 510 250 L 655 268 L 655 322 L 510 304 Z"
BROW_CURIOUS_D = "M 532 272 C 562 252 598 250 622 260"


def parse_master(master_path: Path) -> tuple[dict[str, str], dict[str, dict[str, str]]]:
    raw = master_path.read_bytes()
    digest = hashlib.sha256(raw).hexdigest()
    if digest != EXPECTED_MASTER_SHA256:
        raise RuntimeError(f"Master SVG SHA mismatch: {digest} != {EXPECTED_MASTER_SHA256}")

    root = ET.fromstring(raw)
    clips: dict[str, str] = {}
    parts: dict[str, dict[str, str]] = {}
    for elem in root.iter():
        tag = elem.tag.split("}")[-1]
        if tag == "clipPath":
            cid = elem.attrib["id"]
            for child in elem:
                if child.tag.split("}")[-1] == "path":
                    clips[cid] = child.attrib["d"]
        elif tag == "path" and "id" in elem.attrib:
            parts[elem.attrib["id"]] = {
                "d": elem.attrib["d"],
                "fill": elem.attrib.get("fill", "#000000"),
                "clip": elem.attrib.get("clip-path", "").replace("url(#", "").replace(")", ""),
            }
    return clips, parts


def interpolate_wing_tier(
    wing_mode: str, morph: float, is_far: bool
) -> tuple[str, str, str]:
    if wing_mode == "fly":
        if morph <= 0.0:
            t = max(0.0, min(1.0, morph + 1.0))
            a = MORPH_WINGS["far_up" if is_far else "near_up"]
            b = MORPH_WINGS["far_mid" if is_far else "near_mid"]
        else:
            t = max(0.0, min(1.0, morph))
            a = MORPH_WINGS["far_mid" if is_far else "near_mid"]
            b = MORPH_WINGS["far_down" if is_far else "near_down"]
        return (
            build_closed_cubic_d(lerp_pts(a["primary"], b["primary"], t)),
            build_closed_cubic_d(lerp_pts(a["secondary"], b["secondary"], t)),
            build_closed_cubic_d(lerp_pts(a["cover"], b["cover"], t)),
        )
    a = MORPH_WINGS["wave_a"]
    b = MORPH_WINGS["wave_b"]
    t = max(0.0, min(1.0, morph))
    return (
        build_closed_cubic_d(lerp_pts(a["primary"], b["primary"], t)),
        build_closed_cubic_d(lerp_pts(a["secondary"], b["secondary"], t)),
        build_closed_cubic_d(lerp_pts(a["cover"], b["cover"], t)),
    )


def render_rig_svg_body(
    clips: dict[str, str],
    parts: dict[str, dict[str, str]],
    pose: dict,
    include_defs: bool = True,
    mirror_right: bool = False,
) -> tuple[str, str]:
    defs_lines = [f'<clipPath id="clip_eye_white" clipPathUnits="userSpaceOnUse"><path d="{EYE_WHITE_D}" /></clipPath>']
    for cid, cd in clips.items():
        defs_lines.append(f'<clipPath id="{cid}" clipPathUnits="userSpaceOnUse"><path d="{cd}" /></clipPath>')
    defs_xml = "<defs>\n    " + "\n    ".join(defs_lines) + "\n  </defs>" if include_defs else ""

    def p_el(pid: str, extra: str = "") -> str:
        item = parts[pid]
        clip_attr = f' clip-path="url(#{item["clip"]})"' if item["clip"] else ""
        return f'<path id="{pid}" d="{item["d"]}" fill="{item["fill"]}"{clip_attr}{extra} />'

    body_pivot = (670.0, 740.0)
    sx = 1.0 / math.sqrt(max(0.92, pose["breath"]))
    sy = pose["breath"]
    shift_x = 120.0 if (pose["wing_mode"] == "fly" and not mirror_right) else 0.0
    mirror_tf = "translate(1340 0) scale(-1 1) " if mirror_right else ""
    root_tf = (
        f"{mirror_tf}translate({shift_x:.1f} {pose['body_y']:.2f}) "
        f"rotate({pose['body_rot']:.2f} {body_pivot[0]} {body_pivot[1]}) "
        f"translate({body_pivot[0]} {body_pivot[1]}) scale({sx:.4f} {sy:.4f}) "
        f"translate({-body_pivot[0]} {-body_pivot[1]})"
    )
    tail_tf = f"rotate({pose['tail']:.2f} 892 860)"
    tuck_y = -48.0 * pose["feet_tuck"]
    tuck_rot = 28.0 * pose["feet_tuck"]
    foot_l_tf = f"translate({18.0 * pose['feet_tuck']:.2f} {tuck_y:.2f}) rotate({tuck_rot:.2f} 562 1082)"
    foot_r_tf = f"translate({18.0 * pose['feet_tuck']:.2f} {tuck_y:.2f}) rotate({tuck_rot:.2f} 768 1098)"
    head_tf = f"translate({pose['hx']:.2f} {pose['hy']:.2f}) rotate({pose['head']:.2f} 575 520)"
    jaw_tf = f"rotate({-pose['jaw']:.2f} 472 424)"
    pupil_tf = f"translate({pose['px']:.2f} {pose['py']:.2f})"

    # Far wing ONLY rendered when far_vis is true (flight / celebration / landing)
    far_wing_xml = ""
    if pose["far_vis"]:
        fp, fs, fc = interpolate_wing_tier("fly", pose["morph"], is_far=True)
        far_wing_xml = (
            '<g id="layer_far_wing">'
            f'<path id="wing_far_outer" d="{fp}" fill="#2B4159" />'
            f'<path id="wing_far_mid" d="{fs}" fill="#395B74" />'
            f'<path id="wing_far_shoulder" d="{fc}" fill="#517A92" />'
            "</g>"
        )

    # Near wing: exact v27 folded wing in resting states, or morphable organic feathered wing in fly/wave
    if pose["wing_mode"] == "folded":
        wing_tf = f"rotate({pose['folded_rot']:.2f} 748 705)"
        near_wing_xml = (
            f'<g id="layer_wing_near" transform="{wing_tf}">'
            f"{p_el('wing_folded')}{p_el('wing_secondary_field')}{p_el('wing_shoulder_field')}"
            "</g>"
        )
    else:
        np, ns, nc = interpolate_wing_tier(pose["wing_mode"], pose["morph"], is_far=False)
        near_wing_xml = (
            '<g id="layer_wing_near">'
            f'<path id="wing_morph_primary" d="{np}" fill="#344F6B" />'
            f'<path id="wing_morph_secondary" d="{ns}" fill="#466D88" />'
            f'<path id="wing_morph_cover" d="{nc}" fill="#628EA7" />'
            "</g>"
        )

    mouth_xml = ""
    if pose["jaw"] > 2.0:
        mouth_xml = (
            f'<path id="mouth_cavity" d="{MOUTH_CAVITY_D}" fill="#7A2E2E" />'
            f'<path id="mouth_tongue" d="{MOUTH_TONGUE_D}" fill="#E87C68" />'
        )

    eye_mode = pose["eye_mode"]
    if eye_mode in ("blink", "rest"):
        eye_inner_xml = (
            f'<path id="eye_lid_mask" d="{EYE_MASK_FILL_D}" fill="#F6C575" />'
            f'<path id="eye_closed_lash" d="{EYELID_BLINK_ARC_D}" fill="none" stroke="#243448" stroke-width="11" stroke-linecap="round" />'
        )
    elif eye_mode == "happy":
        eye_inner_xml = (
            f'<path id="eye_lid_mask" d="{EYE_MASK_FILL_D}" fill="#F6C575" />'
            f'<path id="eye_happy_arc" d="{EYELID_HAPPY_ARC_D}" fill="none" stroke="#243448" stroke-width="11" stroke-linecap="round" />'
        )
    elif eye_mode == "curious":
        eye_inner_xml = (
            f'<g transform="{pupil_tf}">{p_el("pupil")}{p_el("catchlight")}</g>'
            f'<path id="eye_curious_lid" d="{EYELID_CURIOUS_LID_D}" fill="#F6C575" />'
        )
    else:
        eye_inner_xml = f'<g transform="{pupil_tf}">{p_el("pupil")}{p_el("catchlight")}</g>'

    brow_xml = ""
    if eye_mode in ("curious", "open") and pose["head"] >= 8.0:
        brow_xml = f'<path id="brow_curious" d="{BROW_CURIOUS_D}" fill="none" stroke="#B87E2A" stroke-width="9" stroke-linecap="round" />'

    body_xml = f"""<g id="julang_rig_root" transform="{root_tf}" stroke="none">
    {far_wing_xml}
    <g id="layer_tail" transform="{tail_tf}">
      {p_el('tail_feather_2')}
      {p_el('tail_feather_2_shaft')}
      {p_el('tail_feather_3')}
      {p_el('tail_feather_3_shaft')}
      {p_el('tail_feather_4')}
      {p_el('tail_feather_4_shaft')}
    </g>
    <g id="layer_foot_back_left" transform="{foot_l_tf}">
      {p_el('foot_back_left')}
      {p_el('foot_back_left_shade')}
    </g>
    <g id="layer_foot_front_right" transform="{foot_r_tf}">
      {p_el('foot_front_right')}
      {p_el('foot_front_right_shade')}
    </g>
    <g id="layer_torso">
      {p_el('body')}
      <path id="neck_reconstructed_base" d="{NECK_FILLER_D}" fill="#FFE5AB" clip-path="url(#clip_body)" />
      {p_el('belly_ruff_1')}
      {p_el('belly_ruff_2')}
      {p_el('belly_ruff_3')}
    </g>
    <g id="layer_head" transform="{head_tf}">
      {p_el('head_neck')}
      {p_el('neck_light_field')}
      {p_el('throat')}
      {p_el('throat_side_plane')}
      {mouth_xml}
      <g id="layer_bill_lower" transform="{jaw_tf}">
        {p_el('bill_lower')}
      </g>
      <g id="layer_bill_upper">
        {p_el('bill_upper')}
        {p_el('bill_base_band')}
        {p_el('bill_rust_marking')}
      </g>
      <g id="layer_casque">
        {p_el('casque')}
        {p_el('casque_side_shade')}
      </g>
      {p_el('eye_tip')}
      <g id="layer_eye">
        {p_el('eye_white')}
        <g clip-path="url(#clip_eye_white)">
          {eye_inner_xml}
        </g>
      </g>
      {brow_xml}
    </g>
    {near_wing_xml}
  </g>"""
    return defs_xml, body_xml


# --- Sculpted Nusantara #009353 Parallax Scene Paths (720 x 1280 tileable) ---

def scene_layer_specs() -> dict[str, list[dict[str, str]]]:
    """Returns rich vector layers consumed BOTH by SVG/PNG previews and Android Canvas (zero primitive slop)."""
    distant = [
        # Volcanic saddle ridge (Mt Merapi silhouette behind Yogyakarta/Bali monuments)
        {"id": "volcano_ridge", "fill": "#008249",
         "d": "M 0 855 C 58 830 112 762 162 752 C 186 746 218 796 270 818 C 350 848 415 804 490 778 C 562 752 645 776 720 855 L 720 1280 L 0 1280 Z"},
        # Mist horizon band softly separating mountain ridge and monuments
        {"id": "valley_mist", "fill": "#1AA667",
         "d": "M 0 845 C 165 820 340 865 510 835 C 605 818 670 832 720 845 L 720 1280 L 0 1280 Z"},
        # Stepped Candi Prambanan triad (Siwa main shikhara + Vishnu + Brahma spires with stepped tiers)
        {"id": "candi_prambanan", "fill": "#006638",
         "d": (
             # Left companion shrine
             "M 118 852 L 122 808 L 130 808 L 132 786 L 138 786 L 140 762 L 144 744 L 148 762 L 150 786 L 156 786 L 158 808 L 166 808 L 170 852 "
             # Main central Candi Siwa spire
             "L 178 852 L 182 788 L 190 788 L 192 756 L 200 756 L 202 724 L 209 724 L 211 690 L 216 664 L 221 690 L 223 724 L 230 724 L 232 756 L 240 756 L 242 788 L 250 788 L 254 852 "
             # Right companion shrine
             "L 260 852 L 264 812 L 271 812 L 273 790 L 279 790 L 281 768 L 285 752 L 289 768 L 291 790 L 297 790 L 299 812 L 306 812 L 310 852 Z"
         )},
        # Detailed Balinese Pura Meru (7-tier + 5-tier concave curved roofs) + Candi Bentar split gate
        {"id": "bali_meru_complex", "fill": "#006035",
         "d": (
             # Candi Bentar split gate left/right
             "M 442 855 L 448 800 L 456 800 L 456 855 Z "
             "M 468 855 L 468 800 L 476 800 L 482 855 Z "
             # 7-tier Pura Meru pagoda with flared Balinese eaves
             "M 516 855 L 552 855 L 548 835 L 560 835 C 550 826 544 820 538 818 L 548 818 "
             "C 538 808 532 802 526 798 L 542 798 C 534 788 530 782 526 778 L 540 778 "
             "C 534 768 530 762 528 758 L 540 758 L 534 740 L 542 740 L 536 720 L 544 720 L 542 694 L 546 678 L 550 694 L 548 720 L 556 720 "
             "L 550 740 L 558 740 L 552 758 L 564 758 C 562 762 558 768 552 778 L 566 778 C 562 782 558 788 550 798 L 566 798 "
             "C 560 802 554 808 544 818 L 554 818 C 548 820 542 826 532 835 Z "
             # Smaller 5-tier Meru beside it
             "M 594 855 L 622 855 L 620 838 L 628 838 C 620 828 616 822 612 818 L 622 818 "
             "C 616 808 612 802 610 798 L 620 798 L 614 780 L 620 780 L 618 756 L 622 742 L 626 756 L 624 780 L 630 780 L 624 798 L 634 798 "
             "C 632 802 628 808 622 818 L 632 818 C 628 822 624 828 616 838 L 624 838 Z"
         )},
    ]

    midground = [
        # Layered rainforest canopy hill + organic cloud-like tree crowns
        {"id": "midground_jungle_ridge", "fill": "#005C32",
         "d": "M 0 888 C 72 862 128 866 196 894 C 258 852 332 856 392 888 C 464 850 548 854 612 888 C 655 868 692 872 720 888 L 720 1280 L 0 1280 Z"},
        # Tapered curved Javanese coconut palm Left-Mid
        {"id": "palm_trunk_1", "fill": "#004B28",
         "d": "M 342 930 C 350 865 368 805 398 762 L 407 766 C 378 810 364 868 358 930 Z"},
        {"id": "palm_crown_1", "fill": "#004B28",
         "d": (
             "M 402 764 C 362 742 325 748 296 772 C 330 764 366 764 402 764 Z "
             "M 402 764 C 374 720 342 708 312 718 C 344 724 374 740 402 764 Z "
             "M 402 764 C 414 714 446 704 484 716 C 452 722 426 738 402 764 Z "
             "M 402 764 C 444 742 478 750 502 778 C 468 766 436 764 402 764 Z "
             "M 402 764 C 424 778 440 806 446 832 C 426 808 412 784 402 764 Z"
         )},
        # Slender curved palm silhouette Far Right-Mid
        {"id": "palm_trunk_2", "fill": "#004E2A",
         "d": "M 650 935 C 638 878 622 832 598 796 L 606 792 C 632 828 648 876 662 935 Z"},
        {"id": "palm_crown_2", "fill": "#004E2A",
         "d": (
             "M 602 794 C 566 774 534 780 512 802 C 544 794 574 794 602 794 Z "
             "M 602 794 C 584 756 558 748 534 758 C 558 764 582 776 602 794 Z "
             "M 602 794 C 626 756 658 752 686 768 C 656 772 628 780 602 794 Z "
             "M 602 794 C 638 784 668 796 686 822 C 658 806 630 798 602 794 Z"
         )},
    ]

    edge_trees = [
        # Organic curved left banyan trunk + gnarled bough + hanging liana vines
        {"id": "edge_left_trunk", "fill": "#00391D",
         "d": "M -10 260 C 26 270 42 365 48 480 C 66 462 96 442 138 430 C 100 456 68 485 52 520 C 48 690 56 880 68 1060 L -10 1060 Z"},
        {"id": "edge_left_canopy", "fill": "#004825",
         "d": "M -20 215 C 35 202 88 228 112 276 C 154 274 186 306 184 348 C 182 384 146 410 104 406 C 84 428 48 442 -20 434 Z"},
        {"id": "edge_left_lianas", "fill": "#003E1F",
         "d": (
             "M 96 392 C 92 465 98 538 110 605 C 102 536 98 465 103 392 Z "
             "M 142 388 C 138 448 144 508 152 558 C 146 508 142 448 147 388 Z"
         )},
        # Organic curved right rainforest framing tree + hanging vines
        {"id": "edge_right_trunk", "fill": "#00391D",
         "d": "M 730 220 C 692 238 674 342 668 465 C 646 442 612 422 572 414 C 612 438 646 468 666 502 C 670 685 660 885 648 1060 L 730 1060 Z"},
        {"id": "edge_right_canopy", "fill": "#004825",
         "d": "M 740 190 C 682 182 624 212 602 264 C 556 266 524 302 528 346 C 532 388 572 414 616 406 C 642 432 686 446 740 436 Z"},
        {"id": "edge_right_lianas", "fill": "#003E1F",
         "d": (
             "M 608 395 C 612 468 606 544 592 612 C 600 544 606 468 602 395 Z "
             "M 564 385 C 566 442 560 502 550 552 C 556 502 561 442 558 385 Z"
         )},
    ]

    foreground = [
        # Deep forest foreground floor & undulating mound
        {"id": "fg_floor", "fill": "#00341A",
         "d": "M 0 1004 C 85 972 175 980 258 1006 C 345 966 445 972 532 1002 C 605 970 672 978 720 1002 L 720 1280 L 0 1280 Z"},
        # Sculpted pinnate tropical fern fronds Left + Right
        {"id": "fg_fern_left", "fill": "#00532B",
         "d": (
             "M 46 1020 C 38 965 44 912 72 868 C 52 895 44 920 40 946 L 20 930 L 38 956 L 14 958 L 38 972 L 18 986 L 42 988 "
             "C 44 1000 44 1010 46 1020 Z "
             "M 46 1020 C 56 972 78 924 114 892 C 88 924 72 954 62 980 L 86 966 L 60 990 L 90 992 L 58 1004 Z"
         )},
        # Sculpted split monstera leaf silhouette Center-Left
        {"id": "fg_monstera", "fill": "#004423",
         "d": (
             "M 218 1018 C 194 988 188 948 206 922 L 228 944 L 214 910 C 228 898 250 896 266 908 L 254 938 L 278 918 "
             "C 292 936 292 968 274 996 L 252 978 L 266 1008 C 250 1024 232 1026 218 1018 Z"
         )},
        # Flowing curved elephant-ear / taro leaf + fern cluster Right
        {"id": "fg_taro_right", "fill": "#00532B",
         "d": (
             "M 564 1014 C 552 962 568 914 606 892 C 632 878 656 894 646 924 C 636 954 602 992 564 1014 Z "
             "M 454 1022 C 446 978 456 936 482 908 C 468 944 466 984 470 1022 Z "
             "M 462 1022 C 474 978 494 942 522 920 C 498 954 484 988 478 1022 Z"
         )},
        # Dark anchoring bottom scrim ensuring flawless >=7:1 white/gold legibility
        {"id": "fg_bottom_scrim", "fill": "#002613",
         "d": "M 0 1044 C 180 1026 540 1026 720 1044 L 720 1280 L 0 1280 Z"},
    ]

    return {
        "distant": distant,
        "midground": midground,
        "edgeTrees": edge_trees,
        "foreground": foreground,
    }


def write_master_rig_svg(out_svg: Path, clips: dict[str, str], parts: dict[str, dict[str, str]]) -> None:
    defs_xml, body_xml = render_rig_svg_body(clips, parts, POSES[0][2], include_defs=True)
    svg = (
        "<?xml version='1.0' encoding='utf-8'?>\n"
        '<svg xmlns="http://www.w3.org/2000/svg" viewBox="100 65 1140 1265" width="1140" height="1265" role="img" aria-labelledby="title desc">\n'
        '  <title id="title">Julang Rig Master (Articulated Vector Source)</title>\n'
        '  <desc id="desc">Editable articulated hornbill rig matching julang-color-v27.svg IDLE silhouette 1:1 with morphable 3-tier feathered wings, far shoulder wing, hinged bill, mouth cavity, and curved eyelids.</desc>\n'
        f"  {defs_xml}\n  {body_xml}\n</svg>\n"
    )
    out_svg.parent.mkdir(parents=True, exist_ok=True)
    out_svg.write_text("\n".join(line.rstrip() for line in svg.splitlines()) + "\n", encoding="utf-8")


def write_runtime_assets(
    rig_paths: list[Path],
    scene_json_path: Path,
    clips: dict[str, str],
    parts: dict[str, dict[str, str]],
) -> None:
    morph_serialized = {}
    for k, tier_map in MORPH_WINGS.items():
        morph_serialized[k] = {
            tier: [[round(pt[0], 2), round(pt[1], 2)] for pt in pts]
            for tier, pts in tier_map.items()
        }

    rig_doc = {
        "schemaVersion": 2,
        "masterSvgSha256": EXPECTED_MASTER_SHA256,
        "viewBox": {"minX": 100.0, "minY": 65.0, "width": 1140.0, "height": 1265.0},
        "pivots": {
            "body": {"x": 670.0, "y": 740.0},
            "head": {"x": 575.0, "y": 520.0},
            "jaw": {"x": 472.0, "y": 424.0},
            "wingNear": {"x": 748.0, "y": 705.0},
            "wingFar": {"x": 655.0, "y": 610.0},
            "tail": {"x": 892.0, "y": 860.0},
            "footBackLeft": {"x": 562.0, "y": 1082.0},
            "footFrontRight": {"x": 768.0, "y": 1098.0},
        },
        "clipPaths": clips | {"clip_eye_white": EYE_WHITE_D},
        "parts": parts,
        "reconstructedParts": {
            "neck_reconstructed_base": {"d": NECK_FILLER_D, "fill": "#FFE5AB", "clip": "clip_body"},
            "mouth_cavity": {"d": MOUTH_CAVITY_D, "fill": "#7A2E2E"},
            "mouth_tongue": {"d": MOUTH_TONGUE_D, "fill": "#E87C68"},
            "eye_lid_mask": {"d": EYE_MASK_FILL_D, "fill": "#F6C575", "clip": "clip_eye_white"},
            "eye_closed_lash": {"d": EYELID_BLINK_ARC_D, "fill": "#243448", "clip": "clip_eye_white"},
            "eye_happy_arc": {"d": EYELID_HAPPY_ARC_D, "fill": "#243448", "clip": "clip_eye_white"},
            "eye_curious_lid": {"d": EYELID_CURIOUS_LID_D, "fill": "#F6C575", "clip": "clip_eye_white"},
            "brow_curious": {"d": BROW_CURIOUS_D, "fill": "#B87E2A"},
        },
        "morphWings": morph_serialized,
    }
    encoded_rig = json.dumps(rig_doc, indent=2) + "\n"
    for p in rig_paths:
        p.parent.mkdir(parents=True, exist_ok=True)
        p.write_text(encoded_rig, encoding="utf-8")

    scene_doc = {
        "schemaVersion": 1,
        "viewBox": {"width": 720.0, "height": 1280.0},
        "palette": {
            "skyTop": "#007A44",
            "skyMid": "#009353",
            "skyHorizon": "#22AE6D",
        },
        "layers": scene_layer_specs(),
    }
    scene_json_path.parent.mkdir(parents=True, exist_ok=True)
    scene_json_path.write_text(json.dumps(scene_doc, indent=2) + "\n", encoding="utf-8")


def write_lottie_prototypes(out_dir: Path, parts: dict[str, dict[str, str]]) -> None:
    out_dir.mkdir(parents=True, exist_ok=True)

    def lottie_doc(name: str, rot_a: float, rot_b: float, op: int) -> dict:
        return {
            "v": "5.7.4",
            "fr": 60,
            "ip": 0,
            "op": op,
            "w": 1140,
            "h": 1265,
            "nm": name,
            "ddd": 0,
            "assets": [],
            "layers": [
                {
                    "ddd": 0,
                    "ind": 1,
                    "ty": 4,
                    "nm": "wing_near_prototype",
                    "sr": 1,
                    "ks": {
                        "o": {"a": 0, "k": 100},
                        "r": {"a": 1, "k": [{"t": 0, "s": [rot_a]}, {"t": op // 2, "s": [rot_b]}, {"t": op, "s": [rot_a]}]},
                        "p": {"a": 0, "k": [722, 692, 0]},
                        "a": {"a": 0, "k": [722, 692, 0]},
                        "s": {"a": 0, "k": [100, 100, 100]},
                    },
                    "shapes": [
                        {
                            "ty": "gr",
                            "nm": "wing_proxy",
                            "it": [
                                {"ty": "rc", "d": 1, "s": {"a": 0, "k": [240, 300]}, "p": {"a": 0, "k": [860, 820]}, "r": {"a": 0, "k": 80}},
                                {"ty": "fl", "c": {"a": 0, "k": [0.204, 0.31, 0.42, 1]}, "o": {"a": 0, "k": 100}},
                            ],
                        }
                    ],
                    "ip": 0,
                    "op": op,
                    "st": 0,
                }
            ],
            "metadata": {"prototypePurpose": "W02 [C007] baseline vs Morphable Procedural Canvas Rig", "sourcePartCount": len(parts)},
        }

    (out_dir / "julang_idle_prototype.json").write_text(json.dumps(lottie_doc("Julang_Idle_Prototype", 0.0, -3.0, 120), indent=2) + "\n", encoding="utf-8")
    (out_dir / "julang_fly_prototype.json").write_text(json.dumps(lottie_doc("Julang_Fly_Prototype", -48.0, 34.0, 36), indent=2) + "\n", encoding="utf-8")


def render_scene_svg_groups(offset_frac: float) -> str:
    layers = scene_layer_specs()
    # Landscape scrolls right-to-left (negative dx) while hornbill flies RIGHT!
    dx_far = -((offset_frac * 180.0) % 720.0)
    dx_mid = -((offset_frac * 360.0) % 720.0)
    sway = math.sin(offset_frac * 2.0 * math.pi) * 6.0
    dx_fg = -((offset_frac * 720.0) % 720.0)

    def path_els(items: list[dict[str, str]]) -> str:
        return "".join(f'<path id="{it["id"]}" d="{it["d"]}" fill="{it["fill"]}" />' for it in items)

    d_xml = path_els(layers["distant"])
    m_xml = path_els(layers["midground"])
    t_xml = path_els(layers["edgeTrees"])
    f_xml = path_els(layers["foreground"])

    return (
        f'<g id="layer_distant"><g transform="translate({dx_far:.2f} 0)">{d_xml}</g><g transform="translate({dx_far + 720.0:.2f} 0)">{d_xml}</g></g>'
        f'<g id="layer_midground"><g transform="translate({dx_mid:.2f} 0)">{m_xml}</g><g transform="translate({dx_mid + 720.0:.2f} 0)">{m_xml}</g></g>'
        f'<g id="layer_edge_trees" transform="translate({sway:.2f} 0)">{t_xml}</g>'
        f'<g id="layer_foreground"><g transform="translate({dx_fg:.2f} 0)">{f_xml}</g><g transform="translate({dx_fg + 720.0:.2f} 0)">{f_xml}</g></g>'
    )


def scene_defs_and_backdrop() -> str:
    return (
        '<linearGradient id="sky_grad" x1="0" y1="0" x2="0" y2="1">'
        '<stop offset="0%" stop-color="#007A44" />'
        '<stop offset="52%" stop-color="#009353" />'
        '<stop offset="100%" stop-color="#22AE6D" />'
        "</linearGradient>"
        '<linearGradient id="sun_shaft" x1="0.8" y1="0" x2="0.2" y2="1">'
        '<stop offset="0%" stop-color="#7EE2AE" stop-opacity="0.22" />'
        '<stop offset="100%" stop-color="#7EE2AE" stop-opacity="0.0" />'
        "</linearGradient>"
    )


def write_startup_scene_svg(out_svg: Path, clips: dict[str, str], parts: dict[str, dict[str, str]]) -> None:
    layers = scene_layer_specs()
    defs_xml, body_xml = render_rig_svg_body(clips, parts, POSES[4][2], include_defs=False, mirror_right=True)

    def path_els(items: list[dict[str, str]]) -> str:
        return "\n    ".join(f'<path id="{it["id"]}" d="{it["d"]}" fill="{it["fill"]}" />' for it in items)

    svg = (
        "<?xml version='1.0' encoding='utf-8'?>\n"
        '<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 720 1280" width="720" height="1280" role="img" aria-labelledby="title desc">\n'
        '  <title id="title">Julang #009353 Nusantara Parallax Startup Scene</title>\n'
        '  <desc id="desc">Layered emerald Nusantara forest with Mount Merapi ridge, stepped Candi Prambanan, Balinese Meru &amp; Candi Bentar, arched palms, banyan framing trees, monstera/fern foreground, and stationary right-facing flapping Julang hornbill.</desc>\n'
        "  <defs>\n"
        f"    {scene_defs_and_backdrop()}\n"
        f'    <clipPath id="clip_eye_white" clipPathUnits="userSpaceOnUse"><path d="{EYE_WHITE_D}" /></clipPath>\n'
        + "\n".join(f'    <clipPath id="{cid}" clipPathUnits="userSpaceOnUse"><path d="{cd}" /></clipPath>' for cid, cd in clips.items())
        + "\n  </defs>\n"
        '  <rect x="0" y="0" width="720" height="1280" fill="url(#sky_grad)" />\n'
        '  <polygon points="360,0 720,0 520,860 120,860" fill="url(#sun_shaft)" />\n'
        '  <g id="layer_distant">\n    ' + path_els(layers["distant"]) + "\n  </g>\n"
        '  <g id="layer_midground">\n    ' + path_els(layers["midground"]) + "\n  </g>\n"
        '  <g id="layer_edge_trees">\n    ' + path_els(layers["edgeTrees"]) + "\n  </g>\n"
        '  <g id="bird_stationary_anchor" transform="translate(152 292) scale(0.31)">\n'
        f"    {body_xml}\n"
        "  </g>\n"
        '  <g id="layer_foreground">\n    ' + path_els(layers["foreground"]) + "\n  </g>\n"
        "</svg>\n"
    )
    out_svg.parent.mkdir(parents=True, exist_ok=True)
    out_svg.write_text("\n".join(line.rstrip() for line in svg.splitlines()) + "\n", encoding="utf-8")


def run_magick(args: list[str]) -> None:
    subprocess.run(["magick", *args], check=True)


def make_flight_pose(phase_rad: float) -> dict:
    morph = -math.cos(phase_rad)  # -1 upstroke -> +1 downstroke smoothly
    flap_lag = math.sin(phase_rad - 0.7)
    lift = math.cos(phase_rad)
    return dict(
        wing_mode="fly",
        morph=morph,
        far_vis=True,
        head=5.0 + 1.5 * flap_lag,
        hx=-7.0,
        hy=2.0 + 3.0 * lift,
        jaw=2.0 + max(0.0, 2.5 * math.sin(phase_rad)),
        eye_mode="blink" if abs(phase_rad - 4.7) < 0.32 else "open",
        px=-8.0,
        py=-2.0,
        folded_rot=0.0,
        tail=8.5 * flap_lag,
        breath=1.0 - 0.018 * lift,
        feet_tuck=1.0,
        body_rot=-16.5 + 2.0 * flap_lag,
        body_y=-4.0 + 16.0 * lift,
    )


def render_previews(preview_dir: Path, clips: dict[str, str], parts: dict[str, dict[str, str]]) -> None:
    preview_dir.mkdir(parents=True, exist_ok=True)
    with tempfile.TemporaryDirectory() as tmpdir:
        tmp = Path(tmpdir)

        # 1. 12-pose contact sheet
        pose_tiles: list[Path] = []
        for idx, (pid, label, pdata) in enumerate(POSES):
            defs_xml, body_xml = render_rig_svg_body(clips, parts, pdata, include_defs=True)
            svg_txt = (
                '<svg xmlns="http://www.w3.org/2000/svg" viewBox="60 40 1240 1320" width="320" height="340">'
                '<rect x="60" y="40" width="1240" height="1320" rx="48" fill="#F7F5EE" stroke="#C7D0C9" stroke-width="6" />'
                f"{defs_xml}{body_xml}"
                f'<text x="680" y="1318" text-anchor="middle" font-family="DejaVu Sans" font-size="44" font-weight="bold" fill="#13241D">{html.escape(pid)}: {html.escape(label)}</text>'
                "</svg>"
            )
            svg_f = tmp / f"pose_{idx:02d}.svg"
            png_f = tmp / f"pose_{idx:02d}.png"
            svg_f.write_text(svg_txt, encoding="utf-8")
            run_magick([f"rsvg:{svg_f}", str(png_f)])
            pose_tiles.append(png_f)
        run_magick(["montage", *[str(x) for x in pose_tiles], "-tile", "4x3", "-geometry", "320x340+10+10", "-background", "#E6EFE9", str(preview_dir / "mascot_poses_sheet.png")])

        # 2. 8-frame flight filmstrip & smooth 12-frame flight GIF (facing right, aerodynamic!)
        film_tiles: list[Path] = []
        fly_gif_frames: list[Path] = []
        for i in range(12):
            phase = 2.0 * math.pi * i / 12.0
            p = make_flight_pose(phase)
            defs_xml, body_xml = render_rig_svg_body(clips, parts, p, include_defs=True, mirror_right=True)
            svg_f = tmp / f"fly_{i:02d}.svg"
            png_f = tmp / f"fly_{i:02d}.png"
            svg_f.write_text(
                '<svg xmlns="http://www.w3.org/2000/svg" viewBox="60 40 1240 1320" width="320" height="340">'
                '<rect x="60" y="40" width="1240" height="1320" rx="40" fill="#009353" />'
                f"{defs_xml}{body_xml}</svg>",
                encoding="utf-8",
            )
            run_magick([f"rsvg:{svg_f}", str(png_f)])
            fly_gif_frames.append(png_f)
            if i < 8:
                film_tiles.append(png_f)
        run_magick(["montage", *[str(x) for x in film_tiles], "-tile", "4x2", "-geometry", "300x320+8+8", "-background", "#004C29", str(preview_dir / "mascot_fly_filmstrip.png")])
        run_magick(["-delay", "7", "-loop", "0", *[str(x) for x in fly_gif_frames], str(preview_dir / "mascot_fly_cycle.gif")])

        # 3. 12-frame friendly wave + blink GIF
        wave_frames: list[Path] = []
        for i in range(12):
            ang = 2.0 * math.pi * i / 12.0
            p = dict(
                wing_mode="wave",
                morph=0.5 + 0.5 * math.sin(ang * 2.0),
                far_vis=False,
                head=-4.0 + 2.5 * math.sin(ang),
                hx=-4.0,
                hy=-2.0 + 2.0 * math.cos(ang),
                jaw=6.0 + max(0.0, 9.0 * math.sin(ang)),
                eye_mode="blink" if i in (5, 6) else "happy" if i < 4 else "open",
                px=-4.0,
                py=0.0,
                folded_rot=0.0,
                tail=4.0 * math.sin(ang - 0.5),
                breath=1.01 + 0.012 * math.cos(ang),
                feet_tuck=0.0,
                body_rot=-2.0,
                body_y=-3.0 * abs(math.sin(ang)),
            )
            defs_xml, body_xml = render_rig_svg_body(clips, parts, p, include_defs=True)
            svg_f = tmp / f"wave_{i:02d}.svg"
            png_f = tmp / f"wave_{i:02d}.png"
            svg_f.write_text(
                '<svg xmlns="http://www.w3.org/2000/svg" viewBox="60 40 1240 1320" width="340" height="360">'
                '<rect x="60" y="40" width="1240" height="1320" fill="#F7F5EE" />'
                f"{defs_xml}{body_xml}</svg>",
                encoding="utf-8",
            )
            run_magick([f"rsvg:{svg_f}", str(png_f)])
            wave_frames.append(png_f)
        run_magick(["-delay", "9", "-loop", "0", *[str(x) for x in wave_frames], str(preview_dir / "mascot_wave_cycle.gif")])

        # 4. #009353 Nusantara parallax startup frames (6 sequential contact sheet + GIF)
        startup_pngs: list[Path] = []
        statuses = [
            (0.16, "Memuat katalog situs budaya..."),
            (0.34, "Menyiapkan peta & gaya visual..."),
            (0.54, "Memeriksa prakiraan cuaca lokal..."),
            (0.72, "Menyiapkan maskot & aksesibilitas..."),
            (0.88, "Menyambungkan sesi pengguna..."),
            (1.00, "Siap menjelajah Nusantara!"),
        ]
        for i, (prog, status_txt) in enumerate(statuses):
            phase = 2.0 * math.pi * (i / 6.0)
            p = make_flight_pose(phase)
            defs_xml, body_xml = render_rig_svg_body(clips, parts, p, include_defs=False, mirror_right=True)
            bar_w = int(380 * prog)
            layers_xml = render_scene_svg_groups(i / 6.0)
            # Split bird horizontally anchored at center (translate(135 280) scale(0.34) for 720px frame)
            # Foreground rendered cleanly BELOW bottom-scrim & bird
            svg_txt = (
                '<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 720 1280" width="270" height="480">'
                f"<defs>{scene_defs_and_backdrop()}{defs_xml.replace('<defs>', '').replace('</defs>', '')}"
                + f'<clipPath id="clip_eye_white" clipPathUnits="userSpaceOnUse"><path d="{EYE_WHITE_D}" /></clipPath>'
                + "".join(f'<clipPath id="{cid}" clipPathUnits="userSpaceOnUse"><path d="{cd}" /></clipPath>' for cid, cd in clips.items())
                + "</defs>"
                '<rect x="0" y="0" width="720" height="1280" fill="url(#sky_grad)" />'
                '<polygon points="360,0 720,0 520,860 120,860" fill="url(#sun_shaft)" />'
                # Paint distant, midground, edge trees BEFORE bird, foreground AFTER bird
                + layers_xml.split('<g id="layer_foreground">')[0]
                + f'<g transform="translate(152 292) scale(0.31)">{body_xml}</g>'
                + '<g id="layer_foreground">' + layers_xml.split('<g id="layer_foreground">')[1]
                + '<text x="360" y="1115" text-anchor="middle" font-family="DejaVu Sans" font-size="38" font-weight="bold" fill="#FFFFFF">Julang</text>'
                + '<rect x="170" y="1144" width="380" height="10" rx="5" fill="#004D29" />'
                + f'<rect x="170" y="1144" width="{bar_w}" height="10" rx="5" fill="#FFE5AB" />'
                + f'<text x="360" y="1192" text-anchor="middle" font-family="DejaVu Sans" font-size="21" fill="#E8F5EE">{html.escape(status_txt)}</text>'
                + "</svg>"
            )
            svg_f = tmp / f"startup_{i:02d}.svg"
            png_f = tmp / f"startup_{i:02d}.png"
            svg_f.write_text(svg_txt, encoding="utf-8")
            run_magick([f"rsvg:{svg_f}", str(png_f)])
            startup_pngs.append(png_f)
        run_magick(["montage", *[str(x) for x in startup_pngs], "-tile", "3x2", "-geometry", "270x480+10+10", "-background", "#002211", str(preview_dir / "startup_scene_frames.png")])
        run_magick(["-delay", "14", "-loop", "0", *[str(x) for x in startup_pngs], str(preview_dir / "startup_scene_reel.gif")])

        # 5. Polished circular bust portrait companion variants (right/left, dark reduced motion, HC)
        comp_variants = [
            ("Kanan Bawah (Default) + Snippet", "#F7F5EE", "#FFFFFF", "#007A45", "#13241D", "#C7D0C9", True, "Cuaca cerah di Candi Prambanan!"),
            ("Kiri Bawah (Handedness Left)", "#F7F5EE", "#FFFFFF", "#007A45", "#13241D", "#C7D0C9", False, "Tanya budaya sekitar ke Julang AI"),
            ("Tema Gelap + Statik (Reduced Motion)", "#0F1714", "#17231E", "#4CE09B", "#EDF4F0", "#2F453C", True, "Mode gerak berkurang aktif"),
            ("Kontras Tinggi + Dapat Dimatikan", "#FFFFFF", "#FFFFFF", "#005C33", "#0D1512", "#1A2B24", True, "Sembunyikan atau bisukan kapan saja"),
        ]
        comp_pngs: list[Path] = []
        for idx, (title, bg, surf, pri, ink, outl, on_right, snippet) in enumerate(comp_variants):
            pose = POSES[3][2] if idx != 2 else POSES[0][2]
            defs_xml, body_xml = render_rig_svg_body(clips, parts, pose, include_defs=True)
            cx = 382 if on_right else 78
            cy = 166
            # Frame crisp bust / upper body centered neatly inside 42px circle
            tx = cx - 40
            ty = cy - 41
            pill_x = 24 if on_right else 142
            clip_id = f"clip_badge_{idx}"
            svg_txt = (
                '<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 460 300" width="460" height="300">'
                f"<defs>{defs_xml.replace('<defs>', '').replace('</defs>', '')}"
                f'<clipPath id="{clip_id}"><circle cx="{cx}" cy="{cy}" r="40" /></clipPath></defs>'
                f'<rect x="0" y="0" width="460" height="300" rx="22" fill="{bg}" stroke="{outl}" stroke-width="2" />'
                f'<text x="24" y="38" font-family="DejaVu Sans" font-size="17" font-weight="bold" fill="{ink}">{html.escape(title)}</text>'
                # Realistic search bar silhouette below companion proving zero obstruction
                f'<rect x="24" y="230" width="412" height="46" rx="23" fill="{surf}" stroke="{outl}" stroke-width="1.5" />'
                f'<text x="44" y="259" font-family="DejaVu Sans" font-size="14" fill="{ink}" opacity="0.75">Cari candi, museum, situs budaya...</text>'
                f'<rect x="{pill_x}" y="144" width="292" height="44" rx="16" fill="{surf}" stroke="{pri}" stroke-width="2" />'
                f'<text x="{pill_x + 16}" y="171" font-family="DejaVu Sans" font-size="12.5" font-weight="bold" fill="{ink}">{html.escape(snippet)}</text>'
                f'<circle cx="{cx}" cy="{cy}" r="43" fill="{surf}" stroke="{pri}" stroke-width="3.5" />'
                f'<g clip-path="url(#{clip_id})"><g transform="translate({tx} {ty}) scale(0.077)">{body_xml}</g></g>'
                "</svg>"
            )
            svg_f = tmp / f"comp_{idx}.svg"
            png_f = tmp / f"comp_{idx}.png"
            svg_f.write_text(svg_txt, encoding="utf-8")
            run_magick([f"rsvg:{svg_f}", str(png_f)])
            comp_pngs.append(png_f)
        run_magick(["montage", *[str(x) for x in comp_pngs], "-tile", "2x2", "-geometry", "460x300+12+12", "-background", "#E6EFE9", str(preview_dir / "companion_variants.png")])


def main() -> None:
    repo_root = Path(__file__).resolve().parents[2]
    master = Path(os.environ.get("JULANG_MASTER_SVG", str(DEFAULT_MASTER_SVG)))
    clips, parts = parse_master(master)

    write_master_rig_svg(repo_root / "assets/mascot/rig/julang_rig_master.svg", clips, parts)
    write_runtime_assets(
        [
            repo_root / "assets/mascot/rig/julang_rig_spec.json",
            repo_root / "app/src/main/assets/rework/mascot/julang_rig_v1.json",
        ],
        repo_root / "app/src/main/assets/rework/startup/startup_scene_v1.json",
        clips,
        parts,
    )
    write_lottie_prototypes(repo_root / "assets/mascot/lottie", parts)
    write_startup_scene_svg(repo_root / "assets/startup/scene/startup_parallax_layers.svg", clips, parts)
    render_previews(repo_root / "docs/julang/packages/W02/previews", clips, parts)
    print("W02 reworked assets generated successfully.")


if __name__ == "__main__":
    main()
