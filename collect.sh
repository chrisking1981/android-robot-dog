#!/usr/bin/env bash
# Read only numeric benchmark CSVs. Set ANDROID_SERIAL when several phones are online.
set -euo pipefail
cd "$(dirname "$0")"
dir="${1:-build/latest}"
mkdir -p "$dir"
for name in timings power streams status; do
  adb exec-out run-as nl.robot.d435shot cat "files/$name.csv" > "$dir/$name.tmp"
  grep -q ',' "$dir/$name.tmp" || { echo "No CSV for $name" >&2; exit 1; }
  mv "$dir/$name.tmp" "$dir/$name.csv"
done
python3 analyze.py "$dir" > "$dir/summary.csv"
cat "$dir/summary.csv"
