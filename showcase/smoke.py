"""Headless render of the Streamlit app in several states; fails CI on any exception.

(State is preset through session_state rather than simulated clicks: Streamlit's AppTest
harness mis-serialises single-select pills/segmented controls on re-run.)
"""
from streamlit.testing.v1 import AppTest

import engine


def render(**state):
    at = AppTest.from_file("streamlit_app.py", default_timeout=120)
    for k, v in state.items():
        at.session_state[k] = v
    at.run()
    assert not at.exception, at.exception
    return at


render()

fleet = engine.Fleet()
fleet.deteriorate(0)
fleet.deteriorate(2)
for _ in range(40):
    fleet.tick()
assert fleet.alerts
render(fleet=fleet, flow_step=5, layers=["🧠 AI", "🔀 Messaging"], rag_q="MRN: AB-12345 says the oximeter shows E-07")
cohort = [dict(p) for p in engine.COHORT]
cohort[0].update(minutes=30, interactive=True)
render(cohort=cohort, bill_day=31)
render(bill_day=1)
print("Smoke test passed")
