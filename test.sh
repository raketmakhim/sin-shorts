#!/usr/bin/env bash
# Pruebas de la lógica pura (solo hace falta un JDK).
set -euo pipefail
cd "$(dirname "$0")"
M=app/src/main/java/io/github/sinshorts/core
rm -rf build/test && mkdir -p build/test
javac --release 8 -Xlint:-options -encoding UTF-8 -d build/test \
  $M/SharedVideoPass.java $M/BlockPolicy.java app/src/test/java/io/github/sinshorts/core/LogicTest.java
java -cp build/test io.github.sinshorts.core.LogicTest
