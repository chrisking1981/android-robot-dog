import csv
import unittest
from pathlib import Path
from analyze import read, summarize


class PublishedResults(unittest.TestCase):
    def test_numeric_round_counts(self):
        path = Path("measurements/chain")
        rows = read(path,"timings.csv")
        self.assertEqual(len(rows),15680)
        for row in rows:
            self.assertEqual(row["valid"],"1")
            self.assertTrue(all(0 <= int(row[col]) <= 4095 for col in ["id1","id2","id3"]))
        self.assertEqual(len(summarize(path)),12)
        self.assertEqual(sum(r[5] for r in summarize(path)),320)
        with (path / "summary.csv").open() as f:
            self.assertEqual(list(csv.reader(f))[1:], [list(map(str,r)) for r in summarize(path)])

    def test_simultaneous_camera(self):
        rows = read(Path("measurements/chain"),"streams.csv")
        self.assertEqual(len(rows),12)
        for test in range(1,7):
            pair = [r for r in rows if int(r["test"]) == test]
            self.assertEqual({r["type"] for r in pair},{"RGB","Z16"})
            self.assertTrue(all(29 < float(r["got_fps"]) < 31 for r in pair))

    def test_motion_records(self):
        rows=read(Path("measurements/chain"),"motion.csv")
        for i in ("1","2","3"):
            batch=[r for r in rows if r["id"]==i]
            self.assertEqual(len(batch),82)
            self.assertEqual(batch[0]["stage"],"initial")
            self.assertEqual(batch[-1]["stage"],"released")
            self.assertLessEqual(abs(int(batch[-1]["position"])-int(batch[0]["position"])),2)
            self.assertEqual(abs(int(batch[40]["goal"])-int(batch[0]["position"])),228)
