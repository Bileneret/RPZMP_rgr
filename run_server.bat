@echo off
cd /d "%~dp0"
echo Starting IoT Lighting Rgr Mock Server on port 8082...
echo Tip: run "adb reverse tcp:8082 tcp:8082" for USB/Wi-Fi debug device access.
python tools\mock_server.py --port 8082 %*
