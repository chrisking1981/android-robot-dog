#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
mkdir -p build/tests
javac -Xlint:all -d build/tests src/Bus.java tests/BusTest.java
java -ea -cp build/tests nl.robot.d435shot.BusTest
python3 -m unittest discover -s tests
