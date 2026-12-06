#!/bin/sh
# Reproducible build: JDK only, zero third-party dependencies.
set -eu
cd "$(dirname "$0")/.."
rm -rf out && mkdir -p out/main out/test
javac --release 17 -Xlint:all -encoding UTF-8 -d out/main $(find src -name '*.java')
javac --release 17 -Xlint:all -encoding UTF-8 -cp out/main -d out/test $(find tests -name '*.java')
echo "build ok"
