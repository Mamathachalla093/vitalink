"""
Pure-Python twin of VitalLink's core logic, so the showcase runs anywhere (Streamlit Cloud, no Java,
no Kafka, no GPU) and still *behaves* like the real platform:

* clinical rule catalogue + risk score   -> mirrors alerting/ClinicalRule.java, RuleEngine.java, RiskScorer.java
* device fleet simulator                 -> mirrors device-simulator/DeviceFleetSimulator.java
* chunking (fixed window, section-aware) -> mirrors copilot/rag/ChunkingStrategy.java
* hybrid retrieval + RRF + metrics       -> mirrors HybridRetriever.java, ReciprocalRankFusion.java, RetrievalMetrics.java

The "semantic" retriever here is a character n-gram TF-IDF model, a lightweight stand-in for the
nomic-embed-text embeddings used in production, so the demo needs no model download.
"""
from __future__ import annotations

import json
import math
import random
import re
from collections import Counter, defaultdict, deque
from dataclasses import dataclass, field
from pathlib import Path

import numpy as np

# --------------------------------------------------------------------------------------------- vitals
VITALS = {
    "SPO2": {"label": "SpO₂", "short": "SpO₂", "unit": "%", "loinc": "59408-5", "icon": "🫁"},
    "HEART_RATE": {"label": "Heart rate", "short": "HR", "unit": "bpm", "loinc": "8867-4", "icon": "❤️"},
    "SYSTOLIC_BP": {"label": "Systolic BP", "short": "SBP", "unit": "mmHg", "loinc": "8480-6", "icon": "🩸"},
    "BODY_WEIGHT": {"label": "Weight", "short": "kg", "unit": "kg", "loinc": "29463-7", "icon": "⚖️"},
    "GLUCOSE": {"label": "Glucose", "short": "Glu", "unit": "mg/dL", "loinc": "2339-0", "icon": "🍬"},
}
PROGRAMS = ["HEART_FAILURE", "HYPERTENSION", "COPD", "DIABETES", "POST_SURGICAL"]
ALL = set(PROGRAMS)
PROGRAM_LABEL = {"HEART_FAILURE": "Heart failure", "HYPERTENSION": "Hypertension", "COPD": "COPD",
                 "DIABETES": "Diabetes", "POST_SURGICAL": "Post-surgical"}


# ---------------------------------------------------------------------------------------------- rules
@dataclass(frozen=True)
class Rule:
    code: str
    programs: frozenset
    sign: str
    kind: str                 # threshold | trend | sustained
    severity: str             # WARNING | CRITICAL
    below: float | None = None
    above: float | None = None
    max_rise: float | None = None
    window: int = 72          # hours (ticks) for trend rules
    consecutive: int = 3


CATALOGUE = [
    Rule("SPO2_CRITICAL", frozenset(ALL), "SPO2", "threshold", "CRITICAL", below=88),
    Rule("SPO2_LOW", frozenset({"COPD", "HEART_FAILURE", "POST_SURGICAL"}), "SPO2", "threshold", "WARNING", below=92),
    Rule("HR_BRADY", frozenset(ALL), "HEART_RATE", "threshold", "CRITICAL", below=40),
    Rule("HR_TACHY", frozenset(ALL), "HEART_RATE", "threshold", "WARNING", above=130),
    Rule("BP_HYPERTENSIVE_CRISIS", frozenset(ALL), "SYSTOLIC_BP", "threshold", "CRITICAL", above=180),
    Rule("BP_UNCONTROLLED", frozenset({"HYPERTENSION"}), "SYSTOLIC_BP", "sustained", "WARNING", above=150, consecutive=3),
    Rule("HF_WEIGHT_GAIN_72H", frozenset({"HEART_FAILURE"}), "BODY_WEIGHT", "trend", "WARNING", max_rise=2.0, window=72),
    Rule("GLUCOSE_HYPO", frozenset({"DIABETES"}), "GLUCOSE", "threshold", "CRITICAL", below=70),
    Rule("GLUCOSE_HYPER", frozenset({"DIABETES"}), "GLUCOSE", "threshold", "WARNING", above=300),
]


def evaluate(program: str, sign: str, value: float, t: int, history: list[tuple[int, float]]) -> list[dict]:
    """history: [(t, value)] for the same sign, may include the current point."""
    fired = []
    for r in CATALOGUE:
        if program not in r.programs or r.sign != sign:
            continue
        msg = None
        if r.kind == "threshold":
            if r.below is not None and value < r.below:
                msg = f"{VITALS[sign]['label']} {value:.1f}{VITALS[sign]['unit']} < {r.below:g}"
            elif r.above is not None and value > r.above:
                msg = f"{VITALS[sign]['label']} {value:.1f}{VITALS[sign]['unit']} > {r.above:g}"
        elif r.kind == "trend":
            base = [v for (ht, v) in history if t - r.window <= ht < t]
            if base and value - min(base) > r.max_rise:
                msg = f"Weight +{value - min(base):.1f} kg in {r.window}h"
        elif r.kind == "sustained":
            last = sorted([(ht, v) for (ht, v) in history if ht <= t], reverse=True)[: r.consecutive]
            if value > r.above and len(last) == r.consecutive and all(v > r.above for _, v in last):
                msg = f"SBP > {r.above:g} for {r.consecutive} readings"
        if msg:
            fired.append({"rule": r.code, "severity": r.severity, "message": msg})
    return fired


def risk_score(latest: dict[str, float]) -> float:
    """NEWS2-inspired 0..1 deterioration score (mirrors RiskScorer.java)."""
    pts = 0
    s = latest.get("SPO2")
    if s is not None:
        pts += 3 if s <= 91 else 2 if s <= 93 else 1 if s <= 95 else 0
    h = latest.get("HEART_RATE")
    if h is not None:
        pts += 3 if (h <= 40 or h >= 131) else 2 if h >= 111 else 1 if (h <= 50 or h >= 91) else 0
    b = latest.get("SYSTOLIC_BP")
    if b is not None:
        pts += 3 if (b <= 90 or b >= 220) else 2 if b <= 100 else 1 if (b <= 110 or b >= 180) else 0
    return min(1.0, pts / 9.0)


# ------------------------------------------------------------------------------------------ simulator
PATIENTS = [
    ("Maria S.", "HEART_FAILURE", ["SPO2", "HEART_RATE", "BODY_WEIGHT"]),
    ("James O.", "HYPERTENSION", ["SYSTOLIC_BP", "HEART_RATE"]),
    ("Lin C.", "COPD", ["SPO2", "HEART_RATE"]),
    ("Ana R.", "DIABETES", ["GLUCOSE", "HEART_RATE"]),
    ("Tom W.", "POST_SURGICAL", ["SPO2", "HEART_RATE", "SYSTOLIC_BP"]),
    ("Priya K.", "HEART_FAILURE", ["SPO2", "BODY_WEIGHT", "SYSTOLIC_BP"]),
]
BASELINE = {"SPO2": 97.0, "HEART_RATE": 74.0, "SYSTOLIC_BP": 128.0, "BODY_WEIGHT": 81.0, "GLUCOSE": 125.0}
DRIFT = {"SPO2": -0.35, "HEART_RATE": 1.6, "SYSTOLIC_BP": 1.7, "BODY_WEIGHT": 0.06, "GLUCOSE": 6.0}
NOISE = {"SPO2": 0.8, "HEART_RATE": 3.5, "SYSTOLIC_BP": 5.0, "BODY_WEIGHT": 0.15, "GLUCOSE": 12.0}


@dataclass
class Patient:
    pid: int
    name: str
    program: str
    signs: list[str]
    deteriorating: bool = False
    drift_ticks: int = 0
    history: dict = field(default_factory=lambda: defaultdict(lambda: deque(maxlen=200)))

    def latest(self) -> dict[str, float]:
        return {s: h[-1][1] for s, h in self.history.items() if h}


class Fleet:
    """Simulated hour-by-hour telemetry for a small RPM programme."""

    def __init__(self, seed: int = 7):
        self.rng = random.Random(seed)
        self.t = 0
        self.patients = [Patient(i, n, p, s) for i, (n, p, s) in enumerate(PATIENTS)]
        self.alerts: list[dict] = []
        self.events = 0
        for _ in range(24):           # warm-up: a day of history so charts aren't empty
            self.tick(emit_alerts=False)

    def deteriorate(self, pid: int, on: bool = True):
        p = self.patients[pid]
        p.deteriorating = on
        if not on:
            p.drift_ticks = 0

    def tick(self, emit_alerts: bool = True) -> list[dict]:
        self.t += 1
        new = []
        for p in self.patients:
            if p.deteriorating:
                p.drift_ticks = min(p.drift_ticks + 1, 40)
            for s in p.signs:
                if s == "BODY_WEIGHT" and self.t % 4:
                    continue  # scales report less often
                v = BASELINE[s] + DRIFT[s] * p.drift_ticks + self.rng.gauss(0, NOISE[s])
                if s == "SPO2":
                    v = min(100.0, v)
                v = round(v, 1)
                hist = p.history[s]
                hist.append((self.t, v))
                self.events += 1
                if emit_alerts:
                    for a in evaluate(p.program, s, v, self.t, list(hist)):
                        if not self._recent(p.pid, a["rule"]):
                            alert = {**a, "id": len(self.alerts) + 1, "pid": p.pid, "patient": p.name,
                                     "t": self.t, "status": "OPEN"}
                            self.alerts.insert(0, alert)
                            new.append(alert)
        return new

    def _recent(self, pid: int, rule: str, window: int = 24) -> bool:
        """De-duplicate like the platform: never re-page while the same alert is still OPEN,
        and stay quiet for `window` hours after a clinician acknowledged it."""
        return any(a["pid"] == pid and a["rule"] == rule and
                   (a["status"] == "OPEN" or (a["status"] == "ACK" and self.t - a["t"] < window))
                   for a in self.alerts)

    def acknowledge(self, alert_id: int):
        for a in self.alerts:
            if a["id"] == alert_id:
                a["status"] = "ACK"

    def acknowledge_all(self) -> int:
        n = 0
        for a in self.alerts:
            if a["status"] == "OPEN":
                a["status"] = "ACK"
                n += 1
        return n

    def worklist(self) -> list[dict]:
        rows = []
        for p in self.patients:
            latest = p.latest()
            rows.append({
                "pid": p.pid, "Patient": p.name, "Program": PROGRAM_LABEL[p.program],
                "Risk": risk_score(latest),
                **{VITALS[s]["icon"] + " " + VITALS[s]["short"]: latest.get(s) for s in VITALS},
                "🔔": sum(1 for a in self.alerts if a["pid"] == p.pid and a["status"] == "OPEN"),
            })
        return sorted(rows, key=lambda r: (-r["Risk"], -r["🔔"]))


# -------------------------------------------------------------------------------------- knowledge base
KB_DIR = Path(__file__).resolve().parent.parent / "platform" / "src" / "main" / "resources" / "knowledge"


def load_documents() -> dict[str, str]:
    if KB_DIR.exists():
        return {p.stem: p.read_text(encoding="utf-8") for p in sorted(KB_DIR.glob("*.md"))}
    return {"sample": "# Sample\n## Section\nKnowledge base files not found."}


def load_golden_set() -> list[dict]:
    f = KB_DIR / "eval-set.json"
    return json.loads(f.read_text(encoding="utf-8")) if f.exists() else []


@dataclass
class Chunk:
    id: str
    source: str
    section: str | None
    text: str


def fixed_window(text: str, max_chars: int = 1200, overlap: int = 200) -> list[tuple[str | None, str]]:
    clean = re.sub(r"[ \t]+", " ", text).strip()
    out, start = [], 0
    while start < len(clean):
        end = min(start + max_chars, len(clean))
        if end < len(clean):
            cut = max(clean.rfind(".", start + max_chars // 2, end), clean.rfind("\n", start + max_chars // 2, end))
            if cut == -1:
                cut = clean.rfind(" ", start + max_chars // 2, end)
            end = cut + 1 if cut != -1 else end
        piece = clean[start:end].strip()
        if piece:
            out.append((None, piece))
        if end >= len(clean):
            break
        nxt = max(end - overlap, start + 1)
        while nxt < len(clean) and not clean[nxt - 1].isspace():
            nxt += 1
        start = nxt
    return out


def section_aware(text: str, max_chars: int = 1200, overlap: int = 200) -> list[tuple[str | None, str]]:
    out, path, current, last = [], [None] * 5, None, 0
    for m in re.finditer(r"(?m)^(#{1,4})\s+(.+)$", text):
        body = text[last:m.start()]
        if body.strip():
            out += [(current, (current + "\n" if current else "") + c) for _, c in fixed_window(body, max_chars, overlap)]
        level = len(m.group(1))
        path[level] = m.group(2).strip()
        for i in range(level + 1, 5):
            path[i] = None
        current = " > ".join(p for p in path if p)
        last = m.end()
    body = text[last:]
    if body.strip():
        out += [(current, (current + "\n" if current else "") + c) for _, c in fixed_window(body, max_chars, overlap)]
    return out


def build_chunks(docs: dict[str, str], strategy: str = "SECTION_AWARE", size: int = 1200) -> list[Chunk]:
    split = section_aware if strategy == "SECTION_AWARE" else fixed_window
    chunks = []
    for name, text in docs.items():
        for i, (section, body) in enumerate(split(text, size, min(200, size // 4))):
            chunks.append(Chunk(f"{name}#{i}", name, section, body))
    return chunks


# ------------------------------------------------------------------------------------------ retrieval
TOKEN = re.compile(r"[a-z0-9]+(?:-[a-z0-9]+)*")
STOP = set("a an the is are be to of and or in on for with what how do does i my it this that at as by from "
           "should can when which there their them they you your keep our we".split())


def tokenize(text: str) -> list[str]:
    return [t for t in TOKEN.findall(text.lower()) if t not in STOP]


class HybridIndex:
    """Lexical BM25 + 'semantic' char-n-gram TF-IDF cosine, fused with Reciprocal Rank Fusion."""

    def __init__(self, chunks: list[Chunk]):
        self.chunks = chunks
        self.docs_tokens = [tokenize(c.text) for c in chunks]
        self.avgdl = sum(map(len, self.docs_tokens)) / max(1, len(chunks))
        self.df = Counter(t for toks in self.docs_tokens for t in set(toks))
        self.tf = [Counter(toks) for toks in self.docs_tokens]
        # char 3-5 gram tf-idf vectors
        grams = [self._grams(c.text) for c in chunks]
        vocab = {g: i for i, g in enumerate(sorted({g for gs in grams for g in gs}))}
        gdf = Counter(g for gs in grams for g in set(gs))
        n = len(chunks)
        self.vocab, self.idf = vocab, {g: math.log((1 + n) / (1 + d)) + 1 for g, d in gdf.items()}
        self.matrix = np.zeros((n, len(vocab)), dtype=np.float32)
        for r, gs in enumerate(grams):
            for g, c in Counter(gs).items():
                self.matrix[r, vocab[g]] = (1 + math.log(c)) * self.idf[g]
        norms = np.linalg.norm(self.matrix, axis=1, keepdims=True)
        self.matrix /= np.where(norms == 0, 1, norms)

    @staticmethod
    def _grams(text: str) -> list[str]:
        words = " ".join(tokenize(text))
        return [words[i:i + n] for n in (3, 4, 5) for i in range(max(0, len(words) - n + 1))]

    def lexical(self, query: str, k: int = 20, k1: float = 1.5, b: float = 0.75) -> list[tuple[int, float]]:
        q, n, scores = tokenize(query), len(self.chunks), []
        for i, tf in enumerate(self.tf):
            s = 0.0
            for t in q:
                if t in tf:
                    idf = math.log(1 + (n - self.df[t] + 0.5) / (self.df[t] + 0.5))
                    s += idf * tf[t] * (k1 + 1) / (tf[t] + k1 * (1 - b + b * len(self.docs_tokens[i]) / self.avgdl))
            if s > 0:
                scores.append((i, s))
        return sorted(scores, key=lambda x: -x[1])[:k]

    def dense(self, query: str, k: int = 20, threshold: float = 0.05) -> list[tuple[int, float]]:
        v = np.zeros(len(self.vocab), dtype=np.float32)
        for g, c in Counter(self._grams(query)).items():
            if g in self.vocab:
                v[self.vocab[g]] = (1 + math.log(c)) * self.idf[g]
        if not v.any():
            return []
        sims = self.matrix @ (v / np.linalg.norm(v))
        order = np.argsort(-sims)[:k]
        return [(int(i), float(sims[i])) for i in order if sims[i] >= threshold]

    def search(self, query: str, k: int = 20) -> dict[str, list[tuple[int, float]]]:
        dense, lexical = self.dense(query, k), self.lexical(query, k)
        return {"dense": dense, "lexical": lexical, "fused": rrf([[i for i, _ in dense], [i for i, _ in lexical]])[:k]}

    def answer(self, query: str, top: list[int], max_sentences: int = 3) -> tuple[str, list[int]]:
        """Extractive answer: best-matching sentences from the top chunks, with [n] citations.
        (Production uses an LLM grounded on the same chunks; extraction keeps the demo model-free.)"""
        q = set(tokenize(query))
        scored = []
        for rank, idx in enumerate(top[:3]):
            chunk = self.chunks[idx]
            body = chunk.text.split("\n", 1)[-1] if chunk.section else chunk.text
            section_bonus = 0.6 * len(q & set(tokenize(chunk.section or "")))
            for pos, sent in enumerate(_sentences(body)):
                toks = set(tokenize(sent))
                if len(toks) < 3:
                    continue
                score = (len(q & toks) + section_bonus) / (1 + math.log(1 + len(toks))) - 0.15 * rank
                scored.append((score, rank, pos, sent))
        best = sorted([x for x in scored if x[0] > 0], key=lambda x: -x[0])[:max_sentences]
        if not best:
            return "I can't find that in the approved knowledge base.", []
        best.sort(key=lambda x: (x[1], x[2]))  # keep document order for readability
        ranks = sorted({r for _, r, _, _ in best})
        renum = {r: i + 1 for i, r in enumerate(ranks)}
        return " ".join(f"{s} [{renum[r]}]" for _, r, _, s in best), [top[r] for r in ranks]


def _sentences(body: str) -> list[str]:
    """Re-flow wrapped lines into paragraphs/list items, then split into sentences."""
    items, buf = [], []
    for line in body.splitlines():
        stripped = line.strip()
        if not stripped or stripped.startswith(("#", ">")):
            if buf:
                items.append(" ".join(buf)); buf = []
            continue
        if re.match(r"^(-|\*|\d+\.)\s+", stripped) and buf:
            items.append(" ".join(buf)); buf = []
        buf.append(re.sub(r"^(-|\*|\d+\.)\s+", "", stripped))
    if buf:
        items.append(" ".join(buf))
    return [s.strip() for item in items for s in re.split(r"(?<=[.!?])\s+", item) if s.strip()]


def rrf(rankings: list[list[int]], k: int = 60) -> list[tuple[int, float]]:
    scores: dict[int, float] = defaultdict(float)
    for ranking in rankings:
        for rank, doc in enumerate(ranking):
            scores[doc] += 1.0 / (k + rank + 1)
    return sorted(scores.items(), key=lambda x: -x[1])


def recall_at_k(retrieved: list[str], relevant: set[str], k: int) -> float:
    return 1.0 if not relevant else len([r for r in retrieved[:k] if r in relevant]) / len(relevant)


def reciprocal_rank(retrieved: list[str], relevant: set[str]) -> float:
    for i, r in enumerate(retrieved):
        if r in relevant:
            return 1.0 / (i + 1)
    return 0.0


def evaluate_retrieval(index: HybridIndex, golden: list[dict]) -> dict[str, dict[str, float]]:
    totals = {m: {"Recall@5": 0.0, "MRR": 0.0} for m in ("dense", "lexical", "fused")}
    for q in golden:
        res, relevant = index.search(q["question"]), set(q["relevantSources"])
        for mode, hits in res.items():
            sources = list(dict.fromkeys(index.chunks[i].source for i, _ in hits))
            totals[mode]["Recall@5"] += recall_at_k(sources, relevant, 5)
            totals[mode]["MRR"] += reciprocal_rank(sources, relevant)
    n = max(1, len(golden))
    return {m: {k: v / n for k, v in d.items()} for m, d in totals.items()}


# ------------------------------------------------------------------------------- PHI redaction (demo)
PHI_RULES = [
    ("[SSN]", r"\b\d{3}-\d{2}-\d{4}\b"),
    ("[EMAIL]", r"\b[\w.%+-]+@[\w.-]+\.[A-Za-z]{2,}\b"),
    ("[PHONE]", r"(?<!\w)(\+?1[ .-]?)?\(?\d{3}\)?[ .-]\d{3}[ .-]\d{4}\b"),
    ("[MRN]", r"(?i)\bMRN[:#\s]*[A-Z0-9-]{4,}\b"),
    ("[DATE]", r"\b(0?[1-9]|1[0-2])/(0?[1-9]|[12]\d|3[01])/(19|20)\d{2}\b"),
]


def redact(text: str) -> tuple[str, int]:
    count = 0
    for tag, pattern in PHI_RULES:
        text, n = re.subn(pattern, tag, text)
        count += n
    return text, count


# ========================================================== BILLING & ENGAGEMENT RADAR (parity port)
# Mirrors com.vitalink.engagement.BillingReadinessEngine. 2026 Medicare RPM codes:
#   device supply 99454 (16+ reading days) / 99445 (2-15 days); management 99457 (20+ min) / 99470 (10-19 min),
#   management codes need a real-time interactive contact.
FEES_2026 = {"99454": 48.0, "99445": 48.0, "99457": 54.0, "99470": 26.0}
PROGRAM_RISK = {"HEART_FAILURE": 25, "COPD": 20, "POST_SURGICAL": 20, "HYPERTENSION": 10, "DIABETES": 10}
STATUS_ORDER = ["SILENT", "AT_RISK", "NEEDS_CARE_TIME", "ON_TRACK"]


def _jround(x: float) -> int:
    """Java Math.round (half up), not Python's banker's rounding."""
    return math.floor(x + 0.5)


def device_code(days: int) -> str | None:
    return "99454" if days >= 16 else "99445" if days >= 2 else None


def management_code(minutes: int, interactive: bool) -> str | None:
    if not interactive:
        return None
    return "99457" if minutes >= 20 else "99470" if minutes >= 10 else None


def billing_readiness(p: dict, day_of_month: int, days_in_month: int, fees: dict = FEES_2026) -> dict:
    """p: name, given, program, age, reading_days, hours_since_last (None = never), minutes, interactive."""
    elapsed = max(1, min(day_of_month, days_in_month))
    left = days_in_month - elapsed
    days = max(0, min(p["reading_days"], elapsed))
    projected = min(days + left, days + _jround(days / elapsed * left))
    silent_days = None if p["hours_since_last"] is None else max(0, int(p["hours_since_last"] // 24))
    silent = silent_days is None or silent_days >= 3
    dev, proj = device_code(days), device_code(projected)
    pace_short = days < 16 <= days + left and projected < 16
    mgmt = management_code(p["minutes"], p["interactive"])
    care_short = mgmt != "99457"

    reasons, score = [], 0
    if silent_days is None:
        score += 30; reasons.append("No readings received yet")
    elif silent_days >= 3:
        score += 30; reasons.append(f"No readings for {silent_days} days: device may be off or patient disengaged")
    elif silent_days == 2:
        score += 15; reasons.append("No readings for 2 days")
    pts = PROGRAM_RISK.get(p["program"], 10)
    score += pts
    if pts >= 20:
        reasons.append(f"High-risk program: {PROGRAM_LABEL[p['program']]}")
    if p["age"] >= 75:
        score += 10; reasons.append(f"Age {p['age']}")
    elif p["age"] >= 65:
        score += 5
    if pace_short:
        score += 20
        reasons.append(f"{days} reading days so far; needs {16 - days} more in the {left} days left for the 16-day code")
    if care_short and left > 0:
        score += 10
        reasons.append("No real-time call with the patient yet this period" if not p["interactive"]
                       else f"{p['minutes']} care-team minutes logged; {20 - p['minutes']} more for the 20-minute code")
    if dev is None and days + left >= 2:
        score += 5; reasons.append("Not billable yet this period (fewer than 2 reading days)")
    score = min(100, score)

    status = "SILENT" if silent else "AT_RISK" if pace_short else "NEEDS_CARE_TIME" if care_short else "ON_TRACK"
    fee = lambda c: fees[c] if c else 0.0
    earned = fee(dev) + fee(mgmt)
    at_risk = 0.0
    if left > 0:
        best = "99454" if days + left >= 16 else device_code(days + left)
        at_risk += max(0.0, fee(best) - fee(dev))
        if care_short:
            at_risk += max(0.0, fees["99457"] - fee(mgmt))
    action = {
        "SILENT": "Call today: check the device, batteries and connection",
        "AT_RISK": f"Send a reading reminder: {16 - days} more reading days needed",
        "NEEDS_CARE_TIME": (f"Schedule a check-in call ({20 - p['minutes']} more minutes needed)" if p["interactive"]
                            else "Schedule a live check-in call (phone or video)"),
        "ON_TRACK": "No action needed",
    }[status]
    hi = f"Hi {p.get('given') or 'there'}, "
    message = hi + {   # privacy: never names the condition or care program
        "SILENT": "we haven't received your readings for a few days. Please take one today, "
                  "or reply HELP if your device isn't working.",
        "AT_RISK": "a quick reading each day helps your care team keep an eye on you. "
                   "Please take today's reading when you can.",
        "NEEDS_CARE_TIME": "your care team would like a short check-in call this week. Reply with a good time.",
        "ON_TRACK": "thanks for keeping up with your readings!",
    }[status]
    return {"name": p["name"], "program": p["program"], "reading_days": days, "days_left": left,
            "projected_days": projected, "days_since_last": silent_days, "device_code": dev, "projected_code": proj,
            "minutes": p["minutes"], "management_code": mgmt, "status": status, "priority": score,
            "reasons": reasons, "action": action, "message": message,
            "earned": round(earned, 2), "at_risk": round(at_risk, 2)}


def billing_radar(patients: list[dict], day_of_month: int, days_in_month: int, fees: dict = FEES_2026) -> list[dict]:
    rows = [billing_readiness(p, day_of_month, days_in_month, fees) for p in patients]
    return sorted(rows, key=lambda r: (-r["priority"], -r["at_risk"], r["name"]))


def billing_summary(rows: list[dict]) -> dict:
    s = {k: sum(r["status"] == k for r in rows) for k in STATUS_ORDER}
    s.update(patients=len(rows), earned=round(sum(r["earned"] for r in rows), 2),
             at_risk=round(sum(r["at_risk"] for r in rows), 2))
    return s


# Demo cohort for the showcase tab (synthetic; no real patient data). State as of day 10 of a 31-day month.
COHORT = [
    {"name": "S., Maria", "given": "Maria", "program": "HEART_FAILURE", "age": 78, "reading_days": 6, "hours_since_last": 96, "minutes": 0, "interactive": False},
    {"name": "C., Lin", "given": "Lin", "program": "COPD", "age": 70, "reading_days": 0, "hours_since_last": None, "minutes": 0, "interactive": False},
    {"name": "O., James", "given": "James", "program": "HYPERTENSION", "age": 60, "reading_days": 4, "hours_since_last": 20, "minutes": 25, "interactive": True},
    {"name": "R., Ana", "given": "Ana", "program": "DIABETES", "age": 55, "reading_days": 10, "hours_since_last": 5, "minutes": 12, "interactive": True},
    {"name": "W., Tom", "given": "Tom", "program": "POST_SURGICAL", "age": 50, "reading_days": 10, "hours_since_last": 3, "minutes": 22, "interactive": True},
    {"name": "P., Grace", "given": "Grace", "program": "HEART_FAILURE", "age": 82, "reading_days": 9, "hours_since_last": 30, "minutes": 14, "interactive": True},
    {"name": "N., David", "given": "David", "program": "COPD", "age": 67, "reading_days": 5, "hours_since_last": 50, "minutes": 0, "interactive": False},
    {"name": "K., Priya", "given": "Priya", "program": "DIABETES", "age": 48, "reading_days": 9, "hours_since_last": 8, "minutes": 21, "interactive": True},
    {"name": "B., Luis", "given": "Luis", "program": "HYPERTENSION", "age": 73, "reading_days": 3, "hours_since_last": 12, "minutes": 5, "interactive": True},
    {"name": "H., Ruth", "given": "Ruth", "program": "POST_SURGICAL", "age": 76, "reading_days": 1, "hours_since_last": 80, "minutes": 0, "interactive": False},
    {"name": "T., Omar", "given": "Omar", "program": "HYPERTENSION", "age": 58, "reading_days": 10, "hours_since_last": 2, "minutes": 30, "interactive": True},
    {"name": "M., Elena", "given": "Elena", "program": "HEART_FAILURE", "age": 69, "reading_days": 8, "hours_since_last": 14, "minutes": 20, "interactive": True},
]
