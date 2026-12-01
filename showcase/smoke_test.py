"""Renders the Streamlit app headlessly and drives the key interactions; fails CI on any exception."""
from streamlit.testing.v1 import AppTest

at = AppTest.from_file("streamlit_app.py", default_timeout=120).run()
assert not at.exception, at.exception

# Advance the simulation and make sure alerts/worklist still render
for b in at.button:
    if "+6 hours" in b.label:
        for _ in range(4):
            b.click().run()
        break
assert not at.exception, at.exception

# Step the event-flow animation
for b in at.button:
    if b.key == "flow_next":
        b.click().run()
        break
assert not at.exception, at.exception

# Ask the copilot a custom question (with PHI to exercise redaction)
at.text_input[0].input("MRN: AB-12345 says the oximeter shows E-07").run()
assert not at.exception, at.exception
print("Smoke test passed:", len(at.tabs), "tabs rendered")
