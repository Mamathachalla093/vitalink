@echo off
title VitalLink demo
cd /d "%~dp0"
set "PY=%LOCALAPPDATA%\Programs\Python\Python312\python.exe"
if not exist "%PY%" set "PY=py"
rem Skip Streamlit's one-time email prompt
if not exist "%USERPROFILE%\.streamlit\credentials.toml" (
  mkdir "%USERPROFILE%\.streamlit" 2>nul
  echo [general]> "%USERPROFILE%\.streamlit\credentials.toml"
  echo email = "">> "%USERPROFILE%\.streamlit\credentials.toml"
)
echo Installing / checking packages...
"%PY%" -m pip install -q --disable-pip-version-check -r showcase\requirements.txt
echo.
echo Starting VitalLink at http://localhost:8501  (keep this window open)
"%PY%" -m streamlit run showcase\streamlit_app.py --browser.gatherUsageStats false
pause
