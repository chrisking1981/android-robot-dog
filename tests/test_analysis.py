import csv
import tempfile
import unittest
from pathlib import Path
from analyze import percentile, summarize


class SummaryTest(unittest.TestCase):
    def test_nearest_rank_ms(self):
        self.assertEqual(percentile([2010, 2000, 9999], .5), 2.01)

    def test_excludes_invalid_and_setup(self):
        with tempfile.TemporaryDirectory() as tmp:
            d = Path(tmp)
            (d / "timings.csv").write_text(
                "phase,target_hz,start_us,roundtrip_us,valid\nx,50,0,2000,1\nx,50,9980000,50000,0\n")
            (d / "power.csv").write_text(
                "phase,ms,uA,mV,plug\nx,0,-800000,4000,0\nx,4000,-500000,4000,0\n")
            row = summarize(d)[0]
            self.assertEqual(row[2:8], [2,1,1,498,0.1,2.0])
            self.assertEqual(row[-1], 2.0)

    def test_rejects_partial_window(self):
        with tempfile.TemporaryDirectory() as tmp:
            d = Path(tmp)
            (d / "timings.csv").write_text(
                "phase,target_hz,start_us,roundtrip_us,valid\nx,50,0,2000,1\n")
            (d / "power.csv").write_text("phase,ms,uA,mV,plug\n")
            with self.assertRaises(ValueError):
                summarize(d)
