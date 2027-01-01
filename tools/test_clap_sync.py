#!/usr/bin/env -S uv run --script
# /// script
# requires-python = ">=3.9"
# dependencies = ["numpy"]
# ///
"""Checks clap-sync.py on made-up recordings, where the right answer is known. Run: uv run tools/test_clap_sync.py"""
from concurrent.futures import ThreadPoolExecutor
import hashlib, importlib.util, os, re, struct, subprocess, sys, tempfile, unittest
import numpy as np
HERE = os.path.dirname(os.path.abspath(__file__)); TOOL = os.path.join(HERE, "clap-sync.py")
spec = importlib.util.spec_from_file_location("clap_sync", TOOL); tool = importlib.util.module_from_spec(spec); spec.loader.exec_module(tool)
SR, TC = 48000, 10 * 3600 + 120.5


def scene(seconds, claps, seed, kind="tone"):
    """Noise of a room, words with pauses, and the claps, at 48 kHz."""
    r = np.random.default_rng(seed); n = int(seconds * SR); s = r.normal(0, 0.0006, n); t = 0.3
    while t < seconds - 1:
        m = int(SR * r.uniform(0.08, 0.35)); x = np.arange(m) / SR; f = r.uniform(110, 240)
        v = sum(np.sin(2 * np.pi * f * k * x * (1 + r.uniform(-.02, .02)) + r.uniform(0, 6)) / k for k in range(1, 12)) * np.hanning(m) * r.uniform(.01, .05)
        a = int(t * SR); s[a:a + m] += v[:len(s) - a]; t += m / SR + r.choice([r.uniform(.03, .1), r.uniform(.3, 1.2)])
    for c in claps:
        m = int(.08 * SR); x = np.arange(m) / SR
        y = np.sin(2 * np.pi * 1000 * x) if kind == "tone" else r.normal(0, 1, m) * np.exp(-x / .006)
        a = int(c * SR); s[a:a + m] += .3 * y * np.minimum(1, np.minimum(x / .0005, (m / SR - x) / .002))
    return s


def heard(s, seed, gain=1.0, room=.25, noise=.0005):
    """Another microphone in the same room: echoes, level and noise of its own."""
    r = np.random.default_rng(seed); h = r.normal(0, 1, int(.25 * SR)) * np.exp(-np.arange(int(.25 * SR)) / (.05 * SR)); h *= room / np.sqrt((h * h).sum()); h[0] = 1
    n = 1 << int(np.ceil(np.log2(len(s) + len(h)))); y = np.fft.irfft(np.fft.rfft(s, n) * np.fft.rfft(h, n), n)[:len(s)]; return gain * (y + r.normal(0, noise, len(s)))


def cut(s, start, seconds, ppm=0, rate=SR):
    """What a recorder that starts at [start], with its own clock, has saved."""
    n = int(seconds * rate); return np.interp((start + np.arange(n) / rate / (1 + ppm * 1e-6)) * SR, np.arange(len(s)), s, 0, 0)


def save(path, tracks, rate=SR, start=None, bits=24, ixml=None):
    d = np.atleast_2d(tracks).T
    raw = d.astype("<f4").tobytes() if bits == 32 else (np.clip(d, -1, .9999) * 2 ** 31).astype("<i4").reshape(-1, 1).view(np.uint8)[:, 1:].tobytes() if bits == 24 else (np.clip(d, -1, .9999) * 2 ** 15).astype("<i2").tobytes()
    ch = d.shape[1]; c = [(b"fmt ", struct.pack("<HHIIHH", 3 if bits == 32 else 1, ch, rate, rate * ch * bits // 8, ch * bits // 8, bits))]
    if start is not None: b = bytearray(602); b[:5] = b"Scene"; b[338:346] = struct.pack("<Q", round(start * rate)); c.insert(0, (b"bext", bytes(b)))
    if ixml: c.append((b"iXML", ixml))
    c += [(b"data", raw), (b"odd ", b"abc")]
    body = b"WAVE" + b"".join(k + struct.pack("<I", len(v)) + v + b"\0" * (len(v) & 1) for k, v in c)
    with open(path, "wb") as f: f.write(b"RIFF" + struct.pack("<I", len(body)) + body)


class Test(unittest.TestCase):
    def setUp(self): self.t = tempfile.TemporaryDirectory(); self.d = self.t.name; self.out = os.path.join(self.d, "out")
    def tearDown(self): self.t.cleanup()
    def p(self, n): return os.path.join(self.d, n)
    def sync(self, *names):
        def mark(n):
            with open(self.p(n), "rb") as f: return hashlib.sha256(f.read()).hexdigest()
        before = {n: mark(n) for n in names}
        r = subprocess.run([sys.executable, TOOL, *map(self.p, names), "-o", self.out], capture_output=True, text=True); self.assertNotIn("Traceback", r.stderr)
        for n, h in before.items(): self.assertEqual(h, mark(n), "an original was changed")
        return r
    def start(self, n): w = tool.Wav(os.path.join(self.out, n)); return w.start / w.rate

    def test_three_recorders_tone_and_clapper(self):
        for kind in ("tone", "clapper"):
            self.out = os.path.join(self.d, kind); s = scene(100, [8, 92], 1, kind)
            s0 = s[2 * SR:]; save(self.p("F8.WAV"), [heard(s0, 2, .8), heard(s0, 3, .1)], start=TC + 2)
            save(self.p("A.WAV"), cut(heard(s, 4, .2, .5), 3.217, 95, 20), bits=32); save(self.p("B.WAV"), cut(heard(s, 5, 2, .1), 0.041, 98, -35), start=99, bits=32)
            save(self.p("C.WAV"), cut(heard(s, 6, .5), 1.5, 97, rate=96000), rate=96000, start=0, ixml=b"<A><TIMESTAMP_SAMPLES_SINCE_MIDNIGHT_HI>0</TIMESTAMP_SAMPLES_SINCE_MIDNIGHT_HI><TIMESTAMP_SAMPLES_SINCE_MIDNIGHT_LO>77</TIMESTAMP_SAMPLES_SINCE_MIDNIGHT_LO></A>")
            r = self.sync("F8.WAV", "A.WAV", "B.WAV", "C.WAV"); print(r.stdout); self.assertEqual(0, r.returncode, r.stdout)
            for n, at in (("A.WAV", 3.217), ("B.WAV", .041), ("C.WAV", 1.5)): self.assertAlmostEqual(TC + at, self.start(n), delta=.003, msg=n)
            ppm = [float(x) for x in re.findall(r"\(([+-][\d.]+) ppm", r.stdout)]; self.assertEqual(3, len(ppm), r.stdout)
            for got, real in zip(ppm, (20, -35, 0)): self.assertAlmostEqual(real, got, delta=4)
            with open(os.path.join(self.out, "C.WAV"), "rb") as f: text = f.read()
            self.assertIn(b"LO>%d<" % tool.Wav(os.path.join(self.out, "C.WAV")).start, text); self.assertIn(b"odd \3\0\0\0abc", text)
            a, b = tool.Wav(self.p("B.WAV")), tool.Wav(os.path.join(self.out, "B.WAV")); self.assertTrue((a.sound(0, a.length) == b.sound(0, b.length)).all()); self.assertEqual(a.length, b.length)

    def test_one_that_rolls_through_several_takes(self):
        s = scene(300, [20, 110, 210], 7)  # the same tone three times
        save(self.p("F8.WAV"), heard(s[105 * SR:160 * SR], 2), start=TC + 105); save(self.p("A.WAV"), cut(heard(s, 4, .3, .4), 0, 299, 15), bits=32)
        r = self.sync("F8.WAV", "A.WAV"); self.assertEqual(0, r.returncode, r.stdout); self.assertAlmostEqual(TC - 110 * 15e-6, self.start("A.WAV"), delta=.005)

    def test_nothing_in_common_is_told_and_not_guessed(self):
        save(self.p("F8.WAV"), heard(scene(60, [8], 1), 2), start=TC)
        save(self.p("other.WAV"), heard(scene(60, [], 9), 3)); save(self.p("otherclap.WAV"), heard(scene(60, [11], 10), 3)); save(self.p("silent.WAV"), np.zeros(SR * 20))
        save(self.p("short.WAV"), np.zeros(5)); save(self.p("text.WAV"), np.zeros(5)); os.truncate(self.p("text.WAV"), 5)
        r = self.sync("F8.WAV", "other.WAV", "otherclap.WAV", "silent.WAV", "short.WAV", "text.WAV"); print(r.stdout); self.assertEqual(1, r.returncode); self.assertEqual([], os.listdir(self.out), r.stdout)

    def test_two_equal_claps_in_silence_are_uncertain(self):
        s = scene(60, [8, 30], 1); q = np.random.default_rng(3).normal(0, 1e-5, 60 * SR); tone = s[8 * SR:8 * SR + 3840]; q[8 * SR:8 * SR + 3840] += tone; q[30 * SR:30 * SR + 3840] += tone
        save(self.p("F8.WAV"), q[5 * SR:15 * SR], start=TC); save(self.p("A.WAV"), q); r = self.sync("F8.WAV", "A.WAV"); self.assertIn("UNCERTAIN", r.stdout)

    def test_midnight_no_overwriting_and_no_timecode(self):
        s = scene(40, [8], 1); save(self.p("F8.WAV"), heard(s[4 * SR:], 2), start=1); save(self.p("A.WAV"), heard(s, 3))
        self.sync("F8.WAV", "A.WAV"); self.assertAlmostEqual(86400 - 3, self.start("A.WAV"), delta=.002)
        self.assertIn("already a file", self.sync("F8.WAV", "A.WAV").stdout)
        save(self.p("F8.WAV"), heard(s, 2)); self.assertIn("no start time", self.sync("F8.WAV", "A.WAV").stderr)

    def test_files_over_4_gb(self):
        """The large format, tried on a small file by moving the limit."""
        x = np.random.default_rng(1).normal(0, .1, (2, 5001)); save(self.p("a.wav"), x, start=5); w = tool.Wav(self.p("a.wav")); tool.LIMIT = 1000
        try: tool.write_copy(w, self.p("b.wav"), 123456); b = tool.Wav(self.p("b.wav")); tool.write_copy(b, self.p("c.wav"), 7)
        finally: tool.LIMIT = 2 ** 32
        c = tool.Wav(self.p("c.wav")); self.assertEqual((b"RF64", 123456, 5001, b"RF64", 7, 5001), (b.kind, b.start, b.length, c.kind, c.start, c.length))
        self.assertTrue((w.sound(0, 5001) == c.sound(0, 5001)).all())

    def many(self, n, one):
        with ThreadPoolExecutor(4) as pool: return list(pool.map(one, range(n)))

    def test_many_scenes(self):
        """Right within half a frame, or uncertain. Never wrong."""
        def one(k):
            r = np.random.default_rng(100 + k); d = self.p("m%d" % k); os.mkdir(d); f = lambda n: os.path.join(d, n)
            s = scene(45, [r.uniform(6, 15)], 200 + k, ("tone", "clapper")[k % 2]); at = r.uniform(0, 4)
            save(f("F8.WAV"), heard(s, 1, room=r.uniform(.1, .6)), start=TC); save(f("A.WAV"), cut(heard(s, 2, r.uniform(.05, 2), r.uniform(.1, 1.0), r.uniform(.0003, .004)), at, 40, r.uniform(-40, 40)), bits=32)
            x = subprocess.run([sys.executable, TOOL, f("F8.WAV"), f("A.WAV"), "-o", f("out")], capture_output=True, text=True)
            if x.returncode: self.assertIn("UNCERTAIN", x.stdout, x.stderr); return None
            w = tool.Wav(f("out/A.WAV")); return abs(w.start / w.rate - TC - at) * 1000
        off = self.many(40, one); sure = [x for x in off if x is not None]
        print("%d of 40 certain, worst error %.1f ms, middle %.2f ms" % (len(sure), max(sure), np.median(sure))); self.assertLess(max(sure), 20); self.assertGreaterEqual(len(sure), 32)

    def test_other_takes_are_never_matched(self):
        def one(k):
            r = np.random.default_rng(900 + k); d = self.p("u%d" % k); os.mkdir(d); f = lambda n: os.path.join(d, n); kind = ("tone", "clapper")[k % 2]
            save(f("F8.WAV"), heard(scene(40, [r.uniform(5, 15)], 300 + k, kind), 1), start=TC); save(f("A.WAV"), heard(scene(40, [r.uniform(5, 15)], 600 + k, kind), 2, .3), bits=32)
            x = subprocess.run([sys.executable, TOOL, f("F8.WAV"), f("A.WAV"), "-o", f("out")], capture_output=True, text=True); return x.stdout if x.returncode == 0 else None if "UNCERTAIN" in x.stdout else x.stderr
        wrong = [x for x in self.many(40, one) if x]; print("wrongly matched: %d of 40" % len(wrong)); self.assertEqual([], wrong)


if __name__ == "__main__": unittest.main()
