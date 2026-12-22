@echo off
cd /d "%~dp0"
python -I -B install\overdracht.py
if errorlevel 1 pause
