#!/bin/sh
# Single end-to-end routine: build -> invariant tests -> price sample data -> benchmark.
set -eu
cd "$(dirname "$0")/.."
sh scripts/build.sh
java -cp out/main:out/test com.yubi.bond.TestRunner
java -cp out/main com.yubi.bond.Main run data/sample_bonds.csv data/sample_curve.csv data/sample_demand.csv
java -cp out/main com.yubi.bond.Main bench "${BENCH_N:-200000}"
