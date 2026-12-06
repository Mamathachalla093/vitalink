"""Renders the README images from the REAL engine output (showcase/engine.py, parity-tested against the Java engine).

    python scripts/render_readme_assets.py        # writes docs/assets/billing-radar.png and radar-demo.gif
"""
from __future__ import annotations

import copy
import sys
from pathlib import Path

import matplotlib
matplotlib.use("Agg")
import matplotlib.pyplot as plt
from matplotlib.patches import FancyBboxPatch
from PIL import Image

ROOT = Path(__file__).resolve().parent.parent
sys.path.insert(0, str(ROOT / "showcase"))
import engine as e  # noqa: E402

OUT = ROOT / "docs" / "assets"
BG, PANEL, INK, MUTED = "#0b1220", "#111a2e", "#e6edf6", "#8b9bb4"
COLOR = {"SILENT": "#ef4444", "AT_RISK": "#f59e0b", "NEEDS_CARE_TIME": "#6366f1", "ON_TRACK": "#14b8a6"}
LABEL = {"SILENT": "Silent", "AT_RISK": "At risk", "NEEDS_CARE_TIME": "Needs care time", "ON_TRACK": "On track"}
plt.rcParams.update({"font.family": "DejaVu Sans", "text.color": INK, "axes.labelcolor": INK,
                     "xtick.color": MUTED, "ytick.color": MUTED})


def card(fig, x, y, w, h, title, value, color):
    ax = fig.add_axes([x, y, w, h]); ax.axis("off")
    ax.add_patch(FancyBboxPatch((0, 0), 1, 1, boxstyle="round,pad=0,rounding_size=0.08", fc=PANEL, ec="#1f2a44",
                                transform=ax.transAxes))
    ax.text(0.08, 0.68, title, fontsize=10.5, color=MUTED, transform=ax.transAxes)
    ax.text(0.08, 0.22, value, fontsize=21, fontweight="bold", color=color, transform=ax.transAxes)


def frame(cohort, day, caption, highlight=None, path=None):
    rows = e.billing_radar(cohort, day, 31)
    s = e.billing_summary(rows)
    fig = plt.figure(figsize=(12.8, 7.2), dpi=100, facecolor=BG)
    fig.text(0.03, 0.94, "Billing & Engagement Radar", fontsize=20, fontweight="bold")
    fig.text(0.03, 0.905, f"Day {day} of 31 · {s['patients']} monitored patients · 2026 Medicare RPM codes",
             fontsize=11, color=MUTED)
    fig.text(0.97, 0.935, caption, fontsize=12.5, color="#5eead4", ha="right", fontweight="bold")
    for i, (t, v, c) in enumerate([("Earned so far", f"${s['earned']:,.0f}", "#14b8a6"),
                                   ("Revenue at risk", f"${s['at_risk']:,.0f}", "#f59e0b"),
                                   ("Silent patients", str(s["SILENT"]), "#ef4444"),
                                   ("On track", f"{s['ON_TRACK']}/{s['patients']}", "#14b8a6")]):
        card(fig, 0.03 + i * 0.165, 0.76, 0.15, 0.11, t, v, c)

    ax = fig.add_axes([0.03, 0.04, 0.62, 0.68]); ax.axis("off")
    ax.set_xlim(0, 1); ax.set_ylim(0, len(rows) + 1.2)
    heads = [(0.0, "Pri"), (0.07, "Patient"), (0.25, "Status"), (0.44, "Days"), (0.53, "Codes"), (0.68, "At risk"),
             (0.79, "Do this")]
    for x, h in heads:
        ax.text(x, len(rows) + 0.5, h, fontsize=10, color=MUTED, fontweight="bold")
    for i, r in enumerate(rows):
        y = len(rows) - i - 0.3
        if r["name"] == highlight:
            ax.add_patch(FancyBboxPatch((-0.01, y - 0.38), 1.02, 0.82, boxstyle="round,pad=0,rounding_size=0.05",
                                        fc="#14b8a633", ec="#14b8a6", clip_on=False))
        ax.add_patch(FancyBboxPatch((0, y - 0.18), 0.05 * r["priority"] / 100 + 0.002, 0.36,
                                    boxstyle="square,pad=0", fc=COLOR[r["status"]]))
        ax.text(0.0, y + 0.22, str(r["priority"]), fontsize=7.5, color=MUTED)
        ax.text(0.07, y, r["name"], fontsize=10.5, va="center")
        ax.text(0.25, y, "● " + LABEL[r["status"]], fontsize=10, va="center", color=COLOR[r["status"]])
        ax.text(0.44, y, f"{r['reading_days']}→{r['projected_days']}", fontsize=10, va="center")
        ax.text(0.53, y, f"{r['device_code'] or '—'} · {r['management_code'] or '—'}", fontsize=9.5, va="center")
        ax.text(0.68, y, f"${r['at_risk']:.0f}" if r["at_risk"] else "—", fontsize=10.5, va="center",
                color="#f59e0b" if r["at_risk"] else MUTED)
        act = r["action"] if len(r["action"]) <= 34 else r["action"][:33] + "…"
        ax.text(0.79, y, act, fontsize=8.6, va="center", color=INK)

    pie = fig.add_axes([0.68, 0.43, 0.29, 0.30])
    vals = [s[k] for k in e.STATUS_ORDER]
    pie.pie([v or 0.0001 for v in vals], colors=[COLOR[k] for k in e.STATUS_ORDER], startangle=90, counterclock=False,
            wedgeprops=dict(width=0.32, edgecolor=BG))
    pie.text(0, 0, f"{s['patients']}\npatients", ha="center", va="center", fontsize=12, fontweight="bold")
    for i, k in enumerate(e.STATUS_ORDER):
        fig.text(0.70 + (i % 2) * 0.14, 0.395 - (i // 2) * 0.03, f"● {LABEL[k]}  {vals[i]}", color=COLOR[k], fontsize=10)

    bar = fig.add_axes([0.73, 0.05, 0.24, 0.27], facecolor=BG)
    names = [r["name"] for r in rows][::-1]
    bar.barh(names, [r["earned"] for r in rows][::-1], color="#14b8a6", label="Earned")
    bar.barh(names, [r["at_risk"] for r in rows][::-1], left=[r["earned"] for r in rows][::-1], color="#f59e0b",
             label="At risk")
    bar.tick_params(labelsize=7.5); bar.xaxis.set_major_formatter("${x:.0f}")
    for sp in bar.spines.values(): sp.set_visible(False)
    bar.legend(loc="upper center", bbox_to_anchor=(0.45, 1.13), ncol=2, fontsize=8.5, frameon=False, labelcolor=INK)
    out = path or OUT / "_frame.png"
    fig.savefig(out, facecolor=BG); plt.close(fig)
    return Image.open(out).convert("RGB"), s


def main():
    OUT.mkdir(parents=True, exist_ok=True)
    cohort = copy.deepcopy(e.COHORT)
    _, s0 = frame(cohort, 10, "Real engine output", path=OUT / "billing-radar.png")

    steps = [("Monday morning: who needs us today?", None, lambda c: None)]
    def call(name, minutes):
        def f(c):
            p = next(p for p in c if p["name"] == name); p["minutes"] += minutes; p["interactive"] = True
        return f
    def reading(name):
        def f(c):
            p = next(p for p in c if p["name"] == name); p["reading_days"] += 1; p["hours_since_last"] = 0
        return f
    steps += [("Nurse calls Maria: device fixed, 20 min", "S., Maria", lambda c: (reading("S., Maria")(c), call("S., Maria", 20)(c))),
              ("Lin's first reading arrives", "C., Lin", reading("C., Lin")),
              ("8-minute check-in call with Ana", "R., Ana", call("R., Ana", 8)),
              ("Grace: 6 more minutes on a video call", "P., Grace", call("P., Grace", 6)),
              ("David answers the reminder", "N., David", lambda c: (reading("N., David")(c), call("N., David", 20)(c)))]
    frames = []
    for caption, who, act in steps:
        act(cohort)
        img, s = frame(cohort, 10, caption, highlight=who)
        frames.append(img.resize((1100, 619), Image.LANCZOS))
    frames[0].save(OUT / "radar-demo.gif", save_all=True, append_images=frames[1:], duration=[2600] * len(frames),
                   loop=0, optimize=True)
    (OUT / "_frame.png").unlink(missing_ok=True)
    print(f"start: earned ${s0['earned']:.0f}, at risk ${s0['at_risk']:.0f} -> end: earned ${s['earned']:.0f}, "
          f"at risk ${s['at_risk']:.0f}")


if __name__ == "__main__":
    main()
