@echo off
rem OPPOWATCH2 unified entry (Windows cmd) - forwards to watch2.ps1
powershell -ExecutionPolicy Bypass -File "%~dp0watch2.ps1" %*
