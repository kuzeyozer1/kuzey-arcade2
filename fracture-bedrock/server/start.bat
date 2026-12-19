@echo off
title Fracture SMP Bedrock Server
cd /d "%~dp0"

if not exist bedrock_server.exe (
  echo The Bedrock server is downloaded from minecraft.net the first time.
  echo By using it you agree to the Minecraft EULA and Privacy Policy:
  echo https://aka.ms/MinecraftEULA  and  https://go.microsoft.com/fwlink/?LinkId=521839
  set /p AGREE="Do you agree? Type Y and press Enter: "
  call :download
)

echo Starting the server... When it says "Server started", join it.
echo Type "stop" here to stop the server.
bedrock_server.exe
pause
exit /b

:download
if /i not "%AGREE%"=="Y" (
  echo You need to agree to run the server.
  pause
  exit
)
powershell -NoProfile -ExecutionPolicy Bypass -File download-server.ps1
if not exist bedrock_server.exe (
  echo The download did not work. Check your internet connection and try again.
  pause
  exit
)
exit /b
