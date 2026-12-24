@echo off
rem Runs .claude\scripts\pryx.sh in Git Bash, so it works from cmd, PowerShell or a remote agent.
rem Full path on purpose: plain "bash" can resolve to WSL.
set "GITBASH=%ProgramFiles%\Git\bin\bash.exe"
if not exist "%GITBASH%" (echo RESULT: env-error - Git Bash not found at "%GITBASH%" & exit /b 3)
"%GITBASH%" "%~dp0.claude\scripts\pryx.sh" %*
