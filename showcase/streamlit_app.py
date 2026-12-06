"""VitalLink — interactive showcase.  Run:  streamlit run showcase/streamlit_app.py"""
from __future__ import annotations

import json
import re
from pathlib import Path

import pandas as pd
import plotly.graph_objects as go
import streamlit as st
from plotly.subplots import make_subplots

import engine as e

REPO = "https://github.com/Mamathachalla093/vitalink"
ROOT = Path(__file__).resolve().parent.parent
TEAL, AMBER, RED, INK, MUTED, PANEL = "#14b8a6", "#f59e0b", "#ef4444", "#e6edf6", "#8b9bb4", "#111a2e"

st.set_page_config(page_title="VitalLink · Connected Care", page_icon="🩺", layout="wide")

st.markdown(f"""
<style>
  .block-container {{ padding-top: 1.6rem; max-width: 1400px; }}
  .hero h1 {{ font-size: 2.6rem; margin: 0; letter-spacing: -0.02em; }}
  .hero .tag {{ color: {MUTED}; font-size: 1.05rem; margin-top: .2rem; }}
  .chip {{ display:inline-block; padding:3px 10px; margin:3px 4px 3px 0; border-radius:999px; font-size:.78rem;
          background:rgba(20,184,166,.12); color:{TEAL}; border:1px solid rgba(20,184,166,.35); }}
  .badge {{ display:inline-block; padding:2px 9px; border-radius:6px; font-weight:700; font-size:.72rem; color:#fff; }}
  .CRITICAL {{ background:{RED}; }} .WARNING {{ background:{AMBER}; }} .ACK {{ background:#475569; }}
  .card {{ background:{PANEL}; border:1px solid #1f2a44; border-radius:12px; padding:12px 14px; margin-bottom:8px; }}
  .card .t {{ color:{MUTED}; font-size:.78rem; }}
  .answer {{ background:linear-gradient(135deg, rgba(20,184,166,.14), rgba(20,184,166,.03));
            border:1px solid rgba(20,184,166,.4); border-radius:14px; padding:16px 18px; font-size:1.05rem; line-height:1.55; }}
  .chunk {{ display:inline; padding:2px 3px; border-radius:4px; line-height:1.9; font-size:.86rem; }}
  .redacted {{ background:{TEAL}; color:#04221f; padding:0 4px; border-radius:4px; font-weight:700; }}
  div[data-testid="stMetricValue"] {{ font-size: 1.9rem; }}
</style>
""", unsafe_allow_html=True)


# ------------------------------------------------------------------------------------------- state
def state():
    ss = st.session_state
    ss.setdefault("fleet", e.Fleet())
    ss.setdefault("running", False)
    ss.setdefault("flow_step", 0)
    ss.setdefault("flow_play", False)
    ss.setdefault("cohort", [dict(p) for p in e.COHORT])
    return ss


ss = state()


@st.cache_resource(show_spinner=False)
def index_for(strategy: str, size: int) -> e.HybridIndex:
    return e.HybridIndex(e.build_chunks(e.load_documents(), strategy, size))


@st.cache_data(show_spinner=False)
def golden():
    return e.load_golden_set()


def badge(sev: str) -> str:
    return f'<span class="badge {sev}">{sev}</span>'


# -------------------------------------------------------------------------------------------- hero
left, right = st.columns([3, 2], vertical_alignment="center")
with left:
    st.markdown('<div class="hero"><h1>🩺 VitalLink</h1>'
                '<div class="tag">Remote patient monitoring · event-driven alerts · RAG clinical copilot</div></div>',
                unsafe_allow_html=True)
    st.markdown("".join(f'<span class="chip">{t}</span>' for t in [
        "Java 21", "Spring Boot", "GraphQL", "Kafka", "RabbitMQ", "PostgreSQL + pgvector", "MongoDB",
        "Spring AI", "LangChain4j", "Angular", "React", "Docker", "Kubernetes", "CI/CD", "SAFe"]), unsafe_allow_html=True)
with right:
    m1, m2, m3, m4 = st.columns(4)
    m1.metric("Contexts", 6, help="DDD bounded contexts")
    m2.metric("Topics", 3, help="Kafka topics")
    m3.metric("AI engines", 2, help="Spring AI + LangChain4j")
    m4.metric("Rules", len(e.CATALOGUE), help="Clinical alert rules")
    b1, b2 = st.columns(2)
    b1.link_button("⭐ Source on GitHub", REPO, use_container_width=True)
    b2.link_button("📐 Architecture docs", f"{REPO}/blob/main/docs/architecture.md", use_container_width=True)

tabs = st.tabs(["📡 Live monitor", "💰 Billing radar", "🔀 Event flow", "🧪 Rule lab", "🧠 RAG copilot", "🏗️ Architecture", "🎯 Role fit"])


# ================================================================================== 1. LIVE MONITOR
with tabs[0]:
    fleet: e.Fleet = ss.fleet
    c1, c2, c3 = st.columns(3, vertical_alignment="center")
    c1.toggle("▶ Live", key="running", help="Stream one simulated hour of telemetry per second")
    if c2.button("⏭ +6 h", use_container_width=True, help="Fast-forward six simulated hours"):
        for _ in range(6):
            fleet.tick()
    if c3.button("↺ Reset", use_container_width=True):
        ss.fleet = fleet = e.Fleet()
        ss["deteriorate"] = []
    names = [p.name for p in fleet.patients]
    chosen = st.pills("🔥 Make patients deteriorate", names, selection_mode="multi", key="deteriorate")
    for p in fleet.patients:
        fleet.deteriorate(p.pid, p.name in (chosen or []))

    @st.fragment(run_every=1.0 if ss.running else None)
    def live_panel():
        fl: e.Fleet = ss.fleet
        if ss.running:
            for a in fl.tick()[:3]:
                st.toast(f"{'🚨' if a['severity'] == 'CRITICAL' else '⚠️'} {a['patient']} · {a['rule']}")
        open_alerts = [a for a in fl.alerts if a["status"] == "OPEN"]
        k1, k2, k3, k4, k5 = st.columns(5)
        k1.metric(f"🕒 Day {fl.t // 24 + 1}", f"{fl.t % 24:02d}:00")
        k2.metric("📨 Events", f"{fl.events / 1000:.1f}k" if fl.events >= 10_000 else f"{fl.events:,}")
        k3.metric("🔔 Open", len(open_alerts))
        k4.metric("🚨 Critical", sum(a["severity"] == "CRITICAL" for a in open_alerts))
        k5.metric("✅ Ack'd", sum(a["status"] == "ACK" for a in fl.alerts))

        board, feed = st.columns([3, 2])
        with board:
            df = pd.DataFrame(fl.worklist())
            df["Risk"] = (df["Risk"] * 100).round()
            vital_cols = [c for c in df.columns if c[:1] in "🫁❤🩸⚖🍬"]
            for c in vital_cols:  # show "—" for vitals this patient's devices don't measure
                df[c] = df[c].map(lambda v: "—" if v is None or pd.isna(v) else f"{v:.1f}")
            st.dataframe(df.drop(columns=["pid"]), hide_index=True, use_container_width=True, column_config={
                "Risk": st.column_config.ProgressColumn("Risk", min_value=0, max_value=100, format="%d%%"),
            })
            pick = st.radio("Trend", names, horizontal=True, key="trend_patient", label_visibility="collapsed")
            patient = next(p for p in fl.patients if p.name == pick)
            signs = [s for s in patient.signs if patient.history[s]]
            fig = make_subplots(rows=1, cols=len(signs), subplot_titles=[e.VITALS[s]["icon"] + " " + e.VITALS[s]["label"] for s in signs])
            for i, s in enumerate(signs, start=1):
                xs, ys = zip(*patient.history[s])
                fig.add_trace(go.Scatter(x=list(xs), y=list(ys), mode="lines", line=dict(color=TEAL, width=2.5),
                                         fill="tozeroy", fillcolor="rgba(20,184,166,.08)", showlegend=False), 1, i)
                for r in e.CATALOGUE:
                    if r.sign == s and patient.program in r.programs and r.kind == "threshold":
                        lvl = r.below if r.below is not None else r.above
                        fig.add_hline(y=lvl, line_dash="dot", line_color=RED if r.severity == "CRITICAL" else AMBER, row=1, col=i)
                lo, hi = min(ys), max(ys)
                fig.update_yaxes(range=[lo - (hi - lo) * .4 - 1, hi + (hi - lo) * .4 + 1], row=1, col=i)
            fig.update_layout(height=230, margin=dict(l=10, r=10, t=30, b=10), template="plotly_dark",
                              paper_bgcolor="rgba(0,0,0,0)", plot_bgcolor="rgba(0,0,0,0)")
            st.plotly_chart(fig, use_container_width=True, key="trend_chart")
        with feed:
            h, b = st.columns([3, 2], vertical_alignment="center")
            h.markdown("##### 🔔 Alert feed")
            if open_alerts and b.button("✅ Ack all", key="ack-all", use_container_width=True):
                fl.acknowledge_all()
                st.rerun(scope="fragment")
            if not fl.alerts:
                st.info("Pick a patient under 🔥, then switch on ▶ Live", icon="👆")
            for a in fl.alerts[:7]:
                with st.container(border=True):
                    top, btn = st.columns([4, 1.3], vertical_alignment="center")
                    status = "ACK" if a["status"] == "ACK" else a["severity"]
                    top.markdown(f'{badge(status)} **{a["patient"]}** · `{a["rule"]}`<br>'
                                 f'<span class="t">{a["message"]} · t+{a["t"]}h</span>', unsafe_allow_html=True)
                    if a["status"] == "OPEN" and btn.button("Ack", key=f"ack-{a['id']}", use_container_width=True):
                        fl.acknowledge(a["id"])
                        st.rerun(scope="fragment")

    live_panel()

# =============================================================================== 2. BILLING RADAR
STATUS_COLOR = {"SILENT": RED, "AT_RISK": AMBER, "NEEDS_CARE_TIME": "#6366f1", "ON_TRACK": TEAL}
STATUS_LABEL = {"SILENT": "🔴 Silent", "AT_RISK": "🟠 At risk", "NEEDS_CARE_TIME": "🟣 Needs care time", "ON_TRACK": "🟢 On track"}

with tabs[1]:
    st.caption("Same logic as `BillingReadinessEngine.java`, using the 2026 Medicare RPM codes. "
               "It ranks who to contact today, and shows how much monthly revenue each contact protects.")
    c1, c2, c3, c4 = st.columns([2, 2, 2, 1], vertical_alignment="bottom")
    day = c1.slider("📅 Day of the billing month", 1, 31, 10, key="bill_day")
    with c2.popover("💲 Locality rates", use_container_width=True):
        fees = {"99454": st.slider("99454 · 16+ reading days", 20, 80, 48),
                "99445": st.slider("99445 · 2–15 reading days", 20, 80, 48),
                "99457": st.slider("99457 · 20+ care minutes", 20, 90, 54),
                "99470": st.slider("99470 · 10–19 care minutes", 10, 60, 26)}
    clinic = c3.slider("🏥 Scale to a clinic of", 50, 2000, 500, step=50, key="bill_scale")
    if c4.button("↺ Reset", use_container_width=True, key="bill_reset"):
        ss.cohort = [dict(p) for p in e.COHORT]
    rows = e.billing_radar(ss.cohort, day, 31, fees)
    s = e.billing_summary(rows)

    k1, k2, k3, k4, k5 = st.columns(5)
    k1.metric("💵 Earned so far", f"${s['earned']:,.0f}")
    k2.metric("⚠️ Revenue at risk", f"${s['at_risk']:,.0f}", help="Recoverable this month if the team acts")
    k3.metric("🔴 Silent", s["SILENT"])
    k4.metric("🟢 On track", f"{s['ON_TRACK']}/{s['patients']}")
    per_patient = s["at_risk"] / max(1, s["patients"])
    k5.metric(f"📈 At {clinic:,} patients / yr", f"${per_patient * clinic * 12:,.0f}",
              help="Revenue at risk per patient in this cohort × clinic size × 12 months")

    left, right = st.columns([3, 2])
    with left:
        df = pd.DataFrame([{"Priority": r["priority"], "Patient": r["name"], "Status": STATUS_LABEL[r["status"]],
                            "Days": f"{r['reading_days']} → {r['projected_days']}",
                            "Device": r["device_code"] or "—", "Minutes": r["minutes"],
                            "Care code": r["management_code"] or "—", "At risk": r["at_risk"],
                            "Do this": r["action"]} for r in rows])
        st.dataframe(df, hide_index=True, use_container_width=True, height=460, column_config={
            "Priority": st.column_config.ProgressColumn("Priority", min_value=0, max_value=100, format="%d"),
            "At risk": st.column_config.NumberColumn("At risk", format="$%.0f"),
        })
    with right:
        counts = [s[k] for k in e.STATUS_ORDER]
        donut = go.Figure(go.Pie(labels=[STATUS_LABEL[k] for k in e.STATUS_ORDER], values=counts, hole=.62,
                                 marker=dict(colors=[STATUS_COLOR[k] for k in e.STATUS_ORDER]), sort=False))
        donut.update_layout(height=220, margin=dict(l=0, r=0, t=10, b=0), template="plotly_dark",
                            paper_bgcolor="rgba(0,0,0,0)", showlegend=True,
                            annotations=[dict(text=f"<b>{s['patients']}</b><br>patients", showarrow=False, font_size=15)])
        st.plotly_chart(donut, use_container_width=True, key="bill_donut")
        money = go.Figure([
            go.Bar(name="Earned", y=[r["name"] for r in rows][::-1], x=[r["earned"] for r in rows][::-1],
                   orientation="h", marker_color=TEAL),
            go.Bar(name="At risk", y=[r["name"] for r in rows][::-1], x=[r["at_risk"] for r in rows][::-1],
                   orientation="h", marker_color=AMBER)])
        money.update_layout(barmode="stack", height=250, margin=dict(l=0, r=10, t=10, b=0), template="plotly_dark",
                            paper_bgcolor="rgba(0,0,0,0)", plot_bgcolor="rgba(0,0,0,0)", xaxis_tickprefix="$",
                            legend=dict(orientation="h", y=1.12))
        st.plotly_chart(money, use_container_width=True, key="bill_money")

    st.markdown("**Act on a patient** and watch the radar re-rank")
    a1, a2, a3, a4 = st.columns([2, 1, 1, 3], vertical_alignment="bottom")
    who = a1.selectbox("Patient", [r["name"] for r in rows], key="bill_who")
    target = next(p for p in ss.cohort if p["name"] == who)
    if a2.button("📞 Log 10-min call", use_container_width=True, key="bill_call"):
        target["minutes"] += 10
        target["interactive"] = True
        st.toast(f"Logged a 10-minute call with {who}")
        st.rerun()
    if a3.button("📲 Reading received", use_container_width=True, key="bill_read"):
        target["reading_days"] = min(day, target["reading_days"] + 1)
        target["hours_since_last"] = 0
        st.toast(f"New reading from {who}")
        st.rerun()
    picked = next(r for r in rows if r["name"] == who)
    with a4.container():
        st.markdown(f'<div class="card"><div class="t">Privacy-safe text to send (no condition named)</div>'
                    f'{picked["message"]}</div>', unsafe_allow_html=True)
    if picked["reasons"]:
        st.markdown("".join(f'<span class="chip">{r}</span>' for r in picked["reasons"]), unsafe_allow_html=True)


# ==================================================================================== 3. EVENT FLOW
FLOW = [
    ("device", "Pulse oximeter publishes a reading", "device.telemetry.v1",
     {"messageId": "7f3c…", "deviceSerial": "OX-0001", "vitalSign": "SPO2", "value": 86.0}),
    ("ingest", "Telemetry context: dedupe · plausibility · device ACTIVE?", "TelemetryIngestionService",
     {"result": "ACCEPTED", "loinc": "59408-5", "unit": "%"}),
    ("outbox", "Observation + event saved in ONE transaction", "outbox_event (Postgres)",
     {"eventType": "ObservationRecorded", "publishedAt": None}),
    ("kafka", "Outbox relay → Kafka (keyed by patient = ordered)", "clinical.events.v1",
     {"key": "patient-42", "partition": 7}),
    ("rules", "Alerting context runs the rule engine on 72h history", "RuleEngine",
     {"fired": ["SPO2_CRITICAL"], "dedupWindow": "30m"}),
    ("alerts", "AlertRaised fans out to 3 independent consumers", "clinical.alerts.v1",
     {"severity": "CRITICAL", "consumers": ["notifications", "live-ui", "audit"]}),
    ("rabbit", "RabbitMQ routes by severity → pager (DLQ on failure)", "alert.critical.demo-health",
     {"queue": "notify.pager", "ttl": "15m"}),
    ("ui", "GraphQL subscription pushes to every clinician's screen", "subscription alertRaised",
     {"transport": "graphql-ws", "latency": "< 1 s"}),
    ("audit", "Every event lands in the HIPAA audit trail", "MongoDB audit_log",
     {"action": "AlertRaised", "actor": "system"}),
]
NODES = {
    "device": ("📟 Device", "Edge"), "ingest": ("📥 Telemetry", "Platform"), "outbox": ("🗄️ Outbox", "Platform"),
    "kafka": ("🔀 Kafka", "Messaging"), "rules": ("🧮 Rule engine", "Platform"), "alerts": ("📣 Alerts topic", "Messaging"),
    "rabbit": ("🐇 RabbitMQ", "Messaging"), "ui": ("🖥️ Care console", "Clients"), "audit": ("📜 Audit (Mongo)", "Data"),
}
EDGES = [("device", "ingest"), ("ingest", "outbox"), ("outbox", "kafka"), ("kafka", "rules"), ("rules", "alerts"),
         ("alerts", "rabbit"), ("alerts", "ui"), ("alerts", "audit")]


def flow_dot(step: int) -> str:
    active = {FLOW[i][0] for i in range(step + 1)}
    current = FLOW[step][0]
    lines = ['digraph G { rankdir=LR; bgcolor="transparent"; nodesep=0.35; ranksep=0.55;',
             'node [shape=box style="rounded,filled" fontname="Helvetica" fontsize=13 penwidth=2 margin="0.25,0.12"];',
             'edge [penwidth=2 arrowsize=0.8];']
    for nid, (label, _) in NODES.items():
        if nid == current:
            lines.append(f'{nid} [label="{label}" fillcolor="{TEAL}" fontcolor="#04221f" color="{TEAL}"];')
        elif nid in active:
            lines.append(f'{nid} [label="{label}" fillcolor="#123b39" fontcolor="{INK}" color="{TEAL}"];')
        else:
            lines.append(f'{nid} [label="{label}" fillcolor="#151d31" fontcolor="#5b6b85" color="#24314d"];')
    for a, b in EDGES:
        on = a in active and b in active
        lines.append(f'{a} -> {b} [color="{TEAL if on else "#2a3654"}"];')
    return "\n".join(lines + ["}"])


with tabs[2]:
    a, b, c, d = st.columns([1, 1, 1.4, 5], vertical_alignment="center")
    if a.button("◀", use_container_width=True, key="flow_prev"):
        ss.flow_step = max(0, ss.flow_step - 1)
    if b.button("▶", use_container_width=True, key="flow_next"):
        ss.flow_step = min(len(FLOW) - 1, ss.flow_step + 1)
    c.toggle("Auto-play", key="flow_play")
    d.progress((ss.flow_step + 1) / len(FLOW), text=f"Step {ss.flow_step + 1} / {len(FLOW)}")

    @st.fragment(run_every=1.6 if ss.flow_play else None)
    def flow_panel():
        if ss.flow_play:
            ss.flow_step = (ss.flow_step + 1) % len(FLOW)
        node, title, where, payload = FLOW[ss.flow_step]
        st.graphviz_chart(flow_dot(ss.flow_step), use_container_width=True)
        x, y = st.columns([3, 2])
        x.markdown(f"### {NODES[node][0]}  \n**{title}**")
        x.markdown(f'<span class="chip">{where}</span>', unsafe_allow_html=True)
        y.json(payload, expanded=True)

    flow_panel()


# ===================================================================================== 4. RULE LAB
with tabs[3]:
    program = st.segmented_control("Care programme", e.PROGRAMS, default="HEART_FAILURE",
                                   format_func=lambda p: e.PROGRAM_LABEL[p], key="lab_program") or "HEART_FAILURE"
    sl, out = st.columns([3, 2])
    with sl:
        spo2 = st.slider("🫁 SpO₂ (%)", 80, 100, 96)
        hr = st.slider("❤️ Heart rate (bpm)", 30, 170, 78)
        sbp = st.slider("🩸 Systolic BP (mmHg) · last 3 readings", 80, 220, 132)
        gain = st.slider("⚖️ Weight change in 72 h (kg)", -1.0, 4.0, 0.4, 0.1)
        glu = st.slider("🍬 Glucose (mg/dL)", 40, 400, 130)
    fired = []
    fired += e.evaluate(program, "SPO2", spo2, 1, [(1, spo2)])
    fired += e.evaluate(program, "HEART_RATE", hr, 1, [(1, hr)])
    fired += e.evaluate(program, "SYSTOLIC_BP", sbp, 3, [(1, sbp), (2, sbp), (3, sbp)])
    fired += e.evaluate(program, "BODY_WEIGHT", 80 + gain, 72, [(1, 80.0)])
    fired += e.evaluate(program, "GLUCOSE", glu, 1, [(1, glu)])
    risk = e.risk_score({"SPO2": spo2, "HEART_RATE": hr, "SYSTOLIC_BP": sbp})
    with out:
        gauge = go.Figure(go.Indicator(
            mode="gauge+number", value=round(risk * 100), number={"suffix": "%", "font": {"size": 46}},
            title={"text": "Deterioration risk"},
            gauge={"axis": {"range": [0, 100]}, "bar": {"color": RED if risk >= .5 else AMBER if risk > .2 else TEAL},
                   "bgcolor": PANEL, "steps": [{"range": [0, 20], "color": "#10302e"}, {"range": [20, 50], "color": "#3a2e10"},
                                               {"range": [50, 100], "color": "#3b1414"}]}))
        gauge.update_layout(height=250, margin=dict(l=20, r=20, t=50, b=0), paper_bgcolor="rgba(0,0,0,0)", font_color=INK)
        st.plotly_chart(gauge, use_container_width=True, key="gauge")
        if not fired:
            st.success("No alerts — patient within protocol", icon="✅")
        for f in sorted(fired, key=lambda f: f["severity"] != "CRITICAL"):
            st.markdown(f'<div class="card">{badge(f["severity"])} <b>{f["rule"]}</b><div class="t">{f["message"]}</div></div>',
                        unsafe_allow_html=True)
    with st.expander("🔗 Same reading as an HL7 FHIR R4 Observation (EHR-ready)"):
        st.json({"resourceType": "Observation", "status": "final",
                 "category": [{"coding": [{"system": "http://terminology.hl7.org/CodeSystem/observation-category", "code": "vital-signs"}]}],
                 "code": {"coding": [{"system": "http://loinc.org", "code": "59408-5", "display": "SpO2"}]},
                 "valueQuantity": {"value": spo2, "unit": "%", "system": "http://unitsofmeasure.org", "code": "%"}})


# ================================================================================= 5. RAG COPILOT
with tabs[4]:
    gs = golden()
    presets = [q["question"] for q in gs[:6]] or ["What does error E-07 mean on the pulse oximeter?"]
    preset = st.pills("Try a question", presets, default=presets[0], key="rag_preset")
    question = st.text_input("…or ask your own", placeholder="e.g. patient keeps getting weak signal",
                             label_visibility="collapsed", key="rag_q") or preset or presets[0]
    o1, o2 = st.columns([2, 3])
    strategy = o1.segmented_control("Chunking", ["SECTION_AWARE", "FIXED_TOKEN"], default="SECTION_AWARE",
                                    format_func=lambda s: "Section-aware" if s == "SECTION_AWARE" else "Fixed window",
                                    key="rag_strategy") or "SECTION_AWARE"
    size = o2.slider("Chunk size (chars)", 300, 1500, 900, 100, key="rag_size")

    idx = index_for(strategy, size)
    clean_q, n_redacted = e.redact(question)
    res = idx.search(clean_q)
    fused_ids = [i for i, _ in res["fused"]]
    answer, cited = idx.answer(clean_q, fused_ids)
    cite_html = "".join(f'<span class="chip">[{n + 1}] {idx.chunks[i].source} · {(idx.chunks[i].section or "").split(" > ")[-1]}</span>'
                        for n, i in enumerate(cited))
    st.markdown(f'<div class="answer">💬 {answer}<div style="margin-top:10px">{cite_html}</div></div>', unsafe_allow_html=True)
    if n_redacted:
        st.caption(f"🛡️ {n_redacted} PHI item(s) redacted before retrieval")

    st.markdown("##### Why these sources? Retrieval, side by side")
    cols = st.columns(3)
    for col, (mode, title) in zip(cols, [("dense", "🧭 Semantic"), ("lexical", "🔤 Keyword (BM25)"), ("fused", "⚡ Hybrid (RRF)")]):
        hits = res[mode][:5]
        labels = [f"{idx.chunks[i].source.split('-', 1)[-1][:18]} · {(idx.chunks[i].section or 'body').split(' > ')[-1][:22]}" for i, _ in hits]
        vals = [s for _, s in hits]
        colors = [TEAL if hits and i == fused_ids[0] else "#33507a" for i, _ in hits]
        fig = go.Figure(go.Bar(x=vals[::-1], y=labels[::-1], orientation="h", marker_color=colors[::-1]))
        fig.update_layout(title=title, height=280, margin=dict(l=0, r=10, t=40, b=0), template="plotly_dark",
                          paper_bgcolor="rgba(0,0,0,0)", plot_bgcolor="rgba(0,0,0,0)", xaxis=dict(showticklabels=False))
        col.plotly_chart(fig, use_container_width=True, key=f"bars-{mode}")

    ev, ch, ph = st.columns(3)
    with ev:
        with st.popover("📊 Evaluate on golden set", use_container_width=True):
            scores = e.evaluate_retrieval(idx, gs)
            fig = go.Figure([go.Bar(name=m, x=["Semantic", "Keyword", "Hybrid"],
                                    y=[scores[k][m] for k in ("dense", "lexical", "fused")],
                                    marker_color=c, text=[f"{scores[k][m]:.2f}" for k in ("dense", "lexical", "fused")])
                             for m, c in (("Recall@5", TEAL), ("MRR", "#60a5fa"))])
            fig.update_layout(barmode="group", height=300, template="plotly_dark", yaxis_range=[0, 1.1],
                              paper_bgcolor="rgba(0,0,0,0)", margin=dict(l=0, r=0, t=10, b=0))
            st.plotly_chart(fig, use_container_width=True, key="eval")
            st.caption(f"{len(gs)} questions · the CI gate requires hybrid Recall@5 ≥ 0.8")
    with ch:
        with st.popover("🧩 See the chunks", use_container_width=True):
            docs = e.load_documents()
            doc = st.selectbox("Document", list(docs), key="chunk_doc")
            palette = ["#134e4a", "#1e3a5f", "#4a2c5e", "#5e3a1e", "#2d4a1e"]
            parts = [c for c in idx.chunks if c.source == doc]
            html = "".join(f'<span class="chunk" style="background:{palette[k % 5]}">{c.text[:400]}</span> ' for k, c in enumerate(parts))
            st.markdown(f"**{len(parts)} chunks**<br>{html}", unsafe_allow_html=True)
    with ph:
        with st.popover("🛡️ PHI guardrail", use_container_width=True):
            raw = st.text_input("Text sent to the model", "Pt MRN: AB-12345, DOB 04/12/1951, call 555-123-4567", key="phi")
            red, n = e.redact(raw)
            st.markdown(re.sub(r"\[(SSN|EMAIL|PHONE|MRN|DATE)\]", r'<span class="redacted">\1</span>', red), unsafe_allow_html=True)
            st.metric("Identifiers removed", n)


# ================================================================================ 6. ARCHITECTURE
LAYERS = {
    "☕ Java / Spring": ["platform", "graphql", "rules", "copilot", "fhir"],
    "🗄️ Data": ["pg", "vec", "mongo"],
    "🔀 Messaging": ["kafka", "rabbit"],
    "🧠 AI": ["copilot", "ollama", "vec"],
    "🖥️ Frontend": ["angular", "react"],
    "🚀 DevOps": ["k8s", "ci", "obs"],
}
ARCH_NODES = {
    "devices": "📟 Devices", "kafka": "🔀 Kafka", "platform": "☕ Spring Boot 3.5\nJava 21 · virtual threads",
    "graphql": "◈ GraphQL API\nqueries · mutations · subscriptions", "rules": "🧮 Rule engine",
    "copilot": "🧠 Copilot\nSpring AI | LangChain4j", "fhir": "🔗 FHIR R4 API", "pg": "🐘 PostgreSQL",
    "vec": "🧭 pgvector + tsvector", "mongo": "🍃 MongoDB audit", "rabbit": "🐇 RabbitMQ",
    "ollama": "🦙 Ollama LLM", "angular": "🅰️ Angular console", "react": "⚛️ React knowledge ops",
    "k8s": "☸️ Kubernetes", "ci": "🔁 GitHub Actions\nGitLab CI", "obs": "📈 Prometheus · OTel",
}
ARCH_EDGES = [("devices", "kafka"), ("kafka", "platform"), ("platform", "kafka"), ("platform", "rules"),
              ("platform", "pg"), ("platform", "mongo"), ("platform", "rabbit"), ("graphql", "platform"),
              ("copilot", "vec"), ("copilot", "ollama"), ("platform", "copilot"), ("fhir", "platform"),
              ("angular", "graphql"), ("react", "copilot"), ("k8s", "platform"), ("ci", "k8s"), ("obs", "platform")]

with tabs[5]:
    focus = st.pills("Highlight a layer", list(LAYERS), selection_mode="multi", key="layers")
    lit = {n for layer in (focus or []) for n in LAYERS[layer]}
    dot = ['digraph A { rankdir=LR; bgcolor="transparent"; nodesep=0.3; ranksep=0.6;',
           'node [shape=box style="rounded,filled" fontname="Helvetica" fontsize=12 penwidth=1.6 margin="0.2,0.1"];',
           'edge [color="#3b4c70" penwidth=1.4 arrowsize=0.7];']
    for nid, label in ARCH_NODES.items():
        on = not lit or nid in lit
        fill, font, border = (TEAL, "#04221f", TEAL) if (lit and nid in lit) else (("#162138", INK, "#2c3c60") if on else ("#10172a", "#4b5a75", "#1c2740"))
        label = label.replace("\n", "\\n")
        dot.append(f'{nid} [label="{label}" fillcolor="{fill}" fontcolor="{font}" color="{border}"];')
    dot += [f"{a} -> {b};" for a, b in ARCH_EDGES] + ["}"]
    st.graphviz_chart("\n".join(dot), use_container_width=True)
    q1, q2, q3, q4 = st.columns(4)
    q1.metric("Outbox", "0 lost events", help="Transactional outbox + idempotent consumers")
    q2.metric("N+1 queries", "0", help="@BatchMapping DataLoaders")
    q3.metric("Architecture rules", "5", help="ArchUnit tests enforce context boundaries")
    q4.metric("Tenant isolation", "every query", help="JWT tenant claim → context propagation")


# ==================================================================================== 7. ROLE FIT
EVIDENCE = {
    "GraphQL": ("platform/src/main/resources/graphql/schema.graphqls", r"^type Subscription", 4, "graphql"),
    "Java 21 sealed + switch": ("platform/src/main/java/com/vitalink/shared/TopicRouter.java", r"public String topicFor", 12, "java"),
    "Event-driven (outbox)": ("platform/src/main/java/com/vitalink/shared/EventPublisher.java", r"@Transactional\(propagation", 13, "java"),
    "Domain-driven design": ("platform/src/main/java/com/vitalink/device/Device.java", r"public void assignTo", 20, "java"),
    "Kafka": ("platform/src/main/java/com/vitalink/alerting/AlertService.java", r"@KafkaListener", 8, "java"),
    "RabbitMQ": ("platform/src/main/java/com/vitalink/notification/RabbitConfig.java", r"@Bean Queue pagerQueue", 10, "java"),
    "Spring AI RAG": ("platform/src/main/java/com/vitalink/copilot/engine/SpringAiCopilot.java", r"public CopilotAnswer ask", 26, "java"),
    "LangChain4j": ("platform/src/main/java/com/vitalink/config/LangChain4jConfig.java", r"public interface ClinicalAssistant", 5, "java"),
    "Hybrid retrieval + RRF": ("platform/src/main/java/com/vitalink/copilot/rag/ReciprocalRankFusion.java", r"public static List", 14, "java"),
    "Angular": ("web-angular/src/app/dashboard/dashboard.component.ts", r"export class DashboardComponent", 24, "typescript"),
    "React": ("admin-react/src/App.tsx", r"export function App", 14, "tsx"),
    "Kubernetes": ("deploy/k8s/base/hpa.yaml", r"^apiVersion", 9, "yaml"),
    "CI/CD": (".github/workflows/ci.yml", r"^jobs:", 14, "yaml"),
    "Healthcare · FHIR": ("platform/src/main/java/com/vitalink/fhir/FhirObservationController.java", r"static Map<String, Object> toFhir", 18, "java"),
    "Testing": ("platform/src/test/java/com/vitalink/architecture/ArchitectureTest.java", r"@ArchTest", 12, "java"),
}
ROLES = {
    "AKAASA · Java Full Stack (healthcare SaaS)": {
        "radar": {"Java 21 / Spring": 1, "GraphQL": 1, "Angular": 1, "Kafka / EDA": 1, "DDD": 1, "Postgres": 1,
                  "Docker / K8s": 1, "Healthcare": 1, "SAFe / GitLab": 1},
        "skills": ["GraphQL", "Java 21 sealed + switch", "Domain-driven design", "Event-driven (outbox)", "Kafka",
                   "Angular", "Kubernetes", "Healthcare · FHIR", "CI/CD"]},
    "BeaconFire · Java Full Stack + AI": {
        "radar": {"Java / Spring": 1, "SQL + NoSQL": 1, "Kafka + RabbitMQ": 1, "Angular + React": 1, "Spring AI": 1,
                  "LangChain4j": 1, "Vector DB": 1, "Chunking / rerank": 1, "Testing / CI": 1},
        "skills": ["Spring AI RAG", "LangChain4j", "Hybrid retrieval + RRF", "RabbitMQ", "Kafka", "React", "Angular",
                   "Testing", "CI/CD"]},
}


def snippet(path: str, marker: str, lines: int) -> str:
    f = ROOT / path
    if not f.exists():
        return f"// see {path} on GitHub"
    src = f.read_text(encoding="utf-8").splitlines()
    start = next((i for i, l in enumerate(src) if re.search(marker, l)), 0)
    return "\n".join(src[start:start + lines])


with tabs[6]:
    role = st.segmented_control("Role", list(ROLES), default=list(ROLES)[0], key="role") or list(ROLES)[0]
    spec = ROLES[role]
    rad, code = st.columns([2, 3])
    with rad:
        cats = list(spec["radar"])
        fig = go.Figure(go.Scatterpolar(r=[100] * len(cats) + [100], theta=cats + cats[:1], fill="toself",
                                        line_color=TEAL, fillcolor="rgba(20,184,166,.25)"))
        fig.update_layout(polar=dict(radialaxis=dict(visible=False, range=[0, 100]), bgcolor="rgba(0,0,0,0)"),
                          height=380, margin=dict(l=40, r=40, t=20, b=20), paper_bgcolor="rgba(0,0,0,0)",
                          font_color=INK, showlegend=False)
        st.plotly_chart(fig, use_container_width=True, key="radar")
        st.metric("JD requirements covered", "100%", help="Line-by-line map in docs/jd-coverage.md")
    with code:
        skill = st.pills("Show me the code", spec["skills"], default=spec["skills"][0], key=f"skill-{role}") or spec["skills"][0]
        path, marker, n, lang = EVIDENCE[skill]
        st.code(snippet(path, marker, n), language=lang, line_numbers=True)
        st.link_button(f"Open {Path(path).name} on GitHub ↗", f"{REPO}/blob/main/{path}")

st.divider()
st.caption("Synthetic data only · not a medical device · built by Mamatha Challa · "
           f"[GitHub]({REPO}) · this demo runs the platform's rule engine and retrieval logic in Python")
