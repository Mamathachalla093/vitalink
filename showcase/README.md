# VitalLink · interactive showcase

**Live:** https://vitalink-care.streamlit.app

A one-link demo of the platform for recruiters and hiring managers. It runs the same rule engine, risk score,
chunking, hybrid retrieval and **billing radar** logic as the Java platform, reimplemented in Python so it can run
on Streamlit Community Cloud. `test_engine.py` checks that both give the same answers.

```bash
pip install -r showcase/requirements.txt
streamlit run showcase/streamlit_app.py
```

**Deploy:** share.streamlit.io → *Create app* → repo `Mamathachalla093/vitalink`, branch `main`,
main file `showcase/streamlit_app.py` → *Deploy*.
