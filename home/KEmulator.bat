@rem KEmulator nnx64 starter, only for JRE 8!

@echo off

if "%~1"=="" (
start javaw "-Djava.library.path=%~dp0." -Xmx512M -Dfile.encoding=UTF-8 -jar "%~dp0\KEmulator.jar"
) else (
start javaw "-Djava.library.path=%~dp0." -Xmx512M -Dfile.encoding=UTF-8 -jar "%~dp0\KEmulator.jar" -jar "%~1"
)