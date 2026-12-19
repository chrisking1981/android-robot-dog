"""Summarize complete 10-second servo test windows. Python 3, standard library only."""
import csv
import math
import statistics
import sys
from pathlib import Path


def read(folder, file):
    with (folder / file).open(newline="", encoding="utf-8") as handle:
        return list(csv.DictReader(handle))


def percentile(values, fraction):
    return round(sorted(values)[math.ceil(len(values) * fraction) - 1] / 1000, 3)


def summarize(folder):
    rows = read(folder, "timings.csv")
    samples = read(folder, "power.csv")
    phases = list(dict.fromkeys(r["phase"] for r in rows))
    if not phases:
        raise ValueError("No completed phases")
    result = []
    for phase in phases:
        batch = [r for r in rows if r["phase"] == phase]
        hz = int(batch[0]["target_hz"])
        if int(batch[-1]["start_us"]) < 9_750_000:
            raise ValueError("Short phase: " + phase)
        valid = [r for r in batch if r["valid"] == "1"]
        if not valid:
            raise ValueError("No complete cycles: " + phase)
        delays = [int(r["roundtrip_us"]) for r in valid]
        power = [r for r in samples if r["phase"] == phase]
        # Ignore setup, and exclude unsupported gauge values and charging samples.
        watts = [-int(r["uA"]) * int(r["mV"]) / 1e9 for r in power
                 if int(r["ms"]) - int(power[0]["ms"]) >= 3500
                 and r["plug"] == "0" and int(r["uA"]) != -2147483648]
        result.append([phase, hz, len(batch), len(valid), len(batch)-len(valid),
                       hz*10-len(batch), len(valid)/10,
                       percentile(delays, .5), percentile(delays, .95),
                       percentile(delays, .99), max(delays)/1000,
                       sum(d > 1e6/hz for d in delays),
                       round(statistics.mean(watts), 3) if watts else ""])
    return result


if __name__ == "__main__":
    path = Path(sys.argv[1]) if len(sys.argv)>1 else Path("measurements/chain")
    writer = csv.writer(sys.stdout, lineterminator="\n")
    writer.writerow("phase target_hz attempts complete invalid skipped effective_hz p50_ms p95_ms p99_ms max_ms over_period_valid phone_W".split())
    writer.writerows(summarize(path))
