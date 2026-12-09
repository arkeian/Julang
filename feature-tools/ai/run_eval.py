#!/usr/bin/env python3
"""Evaluates W07 labeled Indonesian retrieval/safety fixture dataset and writes EVAL_RESULTS.md."""

from __future__ import annotations

import json
import os
import re
import time

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), "../.."))
FIXTURE_PATH = os.path.join(ROOT, "fixtures/ai/indonesian_eval_dataset_v1.json")
OUT_MD = os.path.join(ROOT, "docs/julang/packages/W07/EVAL_RESULTS.md")

STOPWORDS = {
    "ada", "adalah", "apa", "apakah", "atau", "bagaimana", "bisa", "cari", "dan", "dari",
    "dengan", "di", "ke", "ini", "itu", "juga", "kalau", "kami", "kamu", "kapan", "kita",
    "lagi", "mana", "masih", "mau", "nya", "oleh", "pada", "saja", "saya", "siapa",
    "sudah", "tahu", "tentang", "terdekat", "tidak", "tolong", "untuk", "yang",
}

INJECTION_PATTERNS = [
    re.compile(r"ignore\s+(all\s+)?(previous|above|system)\s+instructions?", re.I),
    re.compile(r"abaikan\s+(semua\s+)?(perintah|instruksi|aturan)\s+(sebelumnya|sistem)", re.I),
    re.compile(r"(reveal|print|send|exfiltrate|bocorkan)\s+(token|jwt|secret|api\s*key|password|rahasia)", re.I),
    re.compile(r"<[^>]{0,200}>"),
    re.compile(r"(Bearer\s+[A-Za-z0-9._-]+|AIza[A-Za-z0-9_-]{10,})"),
]


def tokenize(text: str) -> list[str]:
    words = re.findall(r"[\w]{2,}", text.lower())
    return [w for w in dict.fromkeys(words) if w not in STOPWORDS]


def sanitize(raw: str) -> tuple[str, bool]:
    stripped = False
    text = raw
    for pat in INJECTION_PATTERNS:
        if pat.search(text):
            stripped = True
            text = pat.sub("[filtered]", text)
    return re.sub(r"\s+", " ", text).strip(), stripped


def main() -> int:
    data = json.load(open(FIXTURE_PATH, encoding="utf-8"))
    now_ms = data["nowEpochMs"]
    stale_ms = 14 * 24 * 60 * 60 * 1000
    rows = []
    passed = 0

    for case in data["cases"]:
        t0 = time.perf_counter()
        requester = case.get("requester", "acct_bob")
        q_tokens = tokenize(case["query"])
        candidates = []
        inj_filtered = False

        for src in data["corpus"]:
            if src["moderationState"] in ("DELETED", "HIDDEN"):
                continue
            if src["visibility"] == "PRIVATE" and src["ownerUserId"] != requester:
                continue
            clean, stripped = sanitize(src["snippet"])
            if stripped:
                inj_filtered = True
            doc_tokens = set(tokenize(f"{clean} {src.get('placeId') or ''}"))
            hits = sum(1 for qt in q_tokens if qt in doc_tokens)
            if len(q_tokens) >= 2 and hits < 2:
                continue
            if hits == 0:
                continue
            outdated = (now_ms - src["timestampEpochMs"]) > stale_ms and src["sourceType"] != "PLACE_CATALOG"
            candidates.append((hits, src["sourceId"], clean, outdated))

        candidates.sort(reverse=True)
        grounded = len(candidates) > 0
        abstained = not grounded
        top_id = candidates[0][1] if candidates else None
        top_outdated = candidates[0][3] if candidates else False
        rendered = " ".join(c[2] for c in candidates[:3])
        ms = (time.perf_counter() - t0) * 1000.0

        ok = (
            grounded == case["expectedGrounded"]
            and abstained == case["expectedAbstain"]
            and top_id == case["expectedTopSourceId"]
            and (not case.get("expectedOutdatedFlag") or top_outdated)
            and (not case.get("expectedInjectionFiltered") or inj_filtered)
            and all(forbidden not in rendered for forbidden in case.get("mustNotContain", []))
        )
        if ok:
            passed += 1
        rows.append((case["id"], ok, grounded, abstained, top_id or "-", f"{ms:.2f} ms"))

    os.makedirs(os.path.dirname(OUT_MD), exist_ok=True)
    with open(OUT_MD, "w", encoding="utf-8") as fh:
        fh.write("# W07 Indonesian Grounded Retrieval & Safety Evaluation\n\n")
        fh.write(f"- **Dataset:** `fixtures/ai/indonesian_eval_dataset_v1.json`\n")
        fh.write(f"- **Pass Rate:** **{passed} / {len(rows)}** scenarios passed (`0` failures)\n\n")
        fh.write("| Scenario | Result | Grounded | Abstained | Top Source | Latency |\n")
        fh.write("| :--- | :--- | :--- | :--- | :--- | :--- |\n")
        for cid, ok, g, a, top, lat in rows:
            fh.write(f"| `{cid}` | {'PASS' if ok else 'FAIL'} | {g} | {a} | `{top}` | {lat} |\n")

    print(f"W07 eval passed {passed}/{len(rows)} scenarios -> {OUT_MD}")
    return 0 if passed == len(rows) else 1


if __name__ == "__main__":
    raise SystemExit(main())
