@echo off
rem Windows equivalent of scripts/run.sh (needs JDK 17+ on PATH)
setlocal enabledelayedexpansion
cd /d "%~dp0"
if exist out rmdir /s /q out
mkdir out\main out\test
set SRC=
for /r src %%f in (*.java) do set SRC=!SRC! "%%f"
javac --release 17 -encoding UTF-8 -d out\main !SRC! || exit /b 1
set TST=
for /r tests %%f in (*.java) do set TST=!TST! "%%f"
javac --release 17 -encoding UTF-8 -cp out\main -d out\test !TST! || exit /b 1
java -cp out\main;out\test com.yubi.bond.TestRunner || exit /b 1
java -cp out\main com.yubi.bond.Main run data\sample_bonds.csv data\sample_curve.csv data\sample_demand.csv || exit /b 1
java -cp out\main com.yubi.bond.Main bench 200000
