@echo off
setlocal DisableDelayedExpansion
set "launcher=java.exe"
if defined JAVA_HOME set "launcher=%JAVA_HOME%\bin\java.exe"
"%launcher%" --source 21 "%~dp0CompileRunPackage.java" %*
exit /b %errorlevel%
