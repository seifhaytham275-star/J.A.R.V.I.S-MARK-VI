@echo off
cd /d "%~dp0"
if not exist .venv\Scripts\activate.bat (
  echo Run run_windows.bat once first.
  pause
  exit /b 1
)
call .venv\Scripts\activate
pip install -r requirements.txt
pyinstaller --noconfirm --clean --windowed --name "JARVIS MARK VI" --add-data "config;config" main.py
echo Build complete: dist\JARVIS MARK VI\
pause
