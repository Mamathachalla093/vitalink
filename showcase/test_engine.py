"""Behavioural parity tests: the showcase engine must agree with the Java platform's tests."""
import engine as e


def test_critical_spo2_fires_for_every_programme():
    for p in e.PROGRAMS:
        assert "SPO2_CRITICAL" in [a["rule"] for a in e.evaluate(p, "SPO2", 86, 10, [(10, 86)])]


def test_low_spo2_only_for_cardio_respiratory():
    assert [a["rule"] for a in e.evaluate("COPD", "SPO2", 91, 1, [(1, 91)])] == ["SPO2_LOW"]
    assert e.evaluate("DIABETES", "SPO2", 91, 1, [(1, 91)]) == []


def test_heart_failure_weight_trend():
    hist = [(2, 81.0), (26, 81.8), (50, 82.6)]
    fired = e.evaluate("HEART_FAILURE", "BODY_WEIGHT", 83.4, 72, hist)
    assert [a["rule"] for a in fired] == ["HF_WEIGHT_GAIN_72H"]
    assert "2.4" in fired[0]["message"]
    assert e.evaluate("HEART_FAILURE", "BODY_WEIGHT", 83.0, 200, [(10, 80.0)]) == []


def test_sustained_hypertension_needs_three():
    assert e.evaluate("HYPERTENSION", "SYSTOLIC_BP", 162, 3, [(1, 140), (2, 158), (3, 162)]) == []
    assert [a["rule"] for a in e.evaluate("HYPERTENSION", "SYSTOLIC_BP", 162, 3, [(1, 155), (2, 158), (3, 162)])] == ["BP_UNCONTROLLED"]


def test_risk_score_bounds():
    assert e.risk_score({"SPO2": 98, "HEART_RATE": 72, "SYSTOLIC_BP": 120}) == 0
    assert e.risk_score({"SPO2": 89, "HEART_RATE": 135, "SYSTOLIC_BP": 88}) == 1.0


def test_deteriorating_patient_raises_alerts_and_tops_worklist():
    fleet = e.Fleet(seed=1)
    fleet.deteriorate(2)  # Lin C., COPD
    for _ in range(40):
        fleet.tick()
    assert any(a["pid"] == 2 and a["rule"].startswith("SPO2") for a in fleet.alerts)
    assert fleet.worklist()[0]["pid"] == 2


def test_alerts_are_deduplicated():
    fleet = e.Fleet(seed=3)
    fleet.deteriorate(0)
    for _ in range(60):
        fleet.tick()
    crit = [a for a in fleet.alerts if a["pid"] == 0 and a["rule"] == "SPO2_CRITICAL"]
    assert len(crit) == 1  # one page per problem while it stays open
    assert fleet.acknowledge_all() >= 1
    assert not [a for a in fleet.alerts if a["status"] == "OPEN"]


def test_section_aware_chunking_keeps_heading_path():
    doc = "# IFU\n## Alarms\n### E-07 Bluetooth failure\nMove within 3 metres of the hub.\n### E-03 Weak signal\nWarm the hand.\n"
    chunks = e.section_aware(doc)
    assert len(chunks) == 2
    assert chunks[0][0] == "IFU > Alarms > E-07 Bluetooth failure"
    assert "3 metres" in chunks[0][1] and "Warm" not in chunks[0][1]


def test_fixed_window_size_and_overlap():
    text = " ".join(f"Sentence number {i} is here." for i in range(200))
    chunks = [c for _, c in e.fixed_window(text, 300, 60)]
    assert len(chunks) > 10 and all(len(c) <= 300 for c in chunks)
    assert all(chunks[i + 1][:15] in chunks[i] for i in range(len(chunks) - 1))


def test_rrf_rewards_agreement():
    fused = e.rrf([[1, 2, 3], [3, 4, 1]])
    assert fused[0][0] in (1, 3) and fused[-1][0] in (2, 4)


def test_hybrid_retrieval_finds_error_code_and_answers_with_citation():
    idx = e.HybridIndex(e.build_chunks(e.load_documents()))
    res = idx.search("What does error E-07 mean on the pulse oximeter?")
    top = idx.chunks[res["fused"][0][0]]
    assert top.source == "ifu-vl-ox200-pulse-oximeter" and "E-07" in top.text
    answer, cites = idx.answer("What does error E-07 mean?", [i for i, _ in res["fused"]])
    assert "[1]" in answer and cites


def test_golden_set_hybrid_quality_gate():
    idx = e.HybridIndex(e.build_chunks(e.load_documents()))
    scores = e.evaluate_retrieval(idx, e.load_golden_set())
    assert scores["fused"]["Recall@5"] >= 0.8
    assert scores["fused"]["MRR"] >= max(scores["dense"]["MRR"], scores["lexical"]["MRR"]) - 0.1


def test_phi_redaction():
    text, n = e.redact("MRN: AB-12345 DOB 04/12/1951 call 555-123-4567 jo@example.com SSN 123-45-6789")
    assert n == 5 and "12345" not in text and "4567" not in text
