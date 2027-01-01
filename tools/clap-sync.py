#!/usr/bin/env -S uv run --script
# /// script
# requires-python = ">=3.9"
# dependencies = ["numpy"]
# ///
"""Gives recordings without timecode the right start time, from a clap that all recorders heard.

  uv run tools/clap-sync.py F8N.WAV A.WAV B.WAV -o synced

The first file is the reference and must have timecode (the F8n Pro's file). The others are COPIED to the folder after -o, and only the
copies get a new start time. The originals are opened for reading only.

It looks for the first clap in the first two minutes of the reference (--within), finds the same sound in each of the other files, and for the
drift it looks for the same in the last two minutes. A file whose match is not certain is not copied: it is told why instead of guessed.
Sound travels 1 m in 3 ms, so a microphone 10 m further away gives 29 ms of error that no program can see.
In a room with much echo a pure tone can also be placed up to about 10 ms wrong. A classic clapper, or real wood, is more exact.
"""
import argparse, os, re, struct, sys
import numpy as np

DAY = 86400
STEP = 0.002          # seconds between the points where a clap is looked for
GOOD = 0.45           # least likeness, from 0 to 1, to count as the same sound
LIMIT = 2 ** 32       # a plain WAV file cannot be larger
LEAST = 5             # so many other sounds must agree


class Wav:
    """A WAV, BWF or RF64 file. The sound is read from disk in pieces."""
    def __init__(self, path):
        self.path, self.chunks, big = path, [], {}
        with open(path, "rb") as f:
            head = f.read(12); size = os.fstat(f.fileno()).st_size
            if head[:4] not in (b"RIFF", b"RF64", b"BW64") or head[8:] != b"WAVE": raise ValueError("not a WAV file")
            self.kind, at = head[:4], 12
            while at + 8 <= size:
                f.seek(at); name, n = struct.unpack("<4sI", f.read(8))
                if name == b"ds64":
                    d = f.read(n); big[b"data"] = struct.unpack("<Q", d[8:16])[0]
                if n == 0xFFFFFFFF and name in big: n = big[name]
                if at + 8 + n > size:
                    if name != b"data": break
                    n = size - at - 8  # the recorder lost power before it could write the length
                self.chunks.append((name, at + 8, n)); at += 8 + n + (n & 1)
            self.place = {c[0]: c[1:] for c in reversed(self.chunks)}
            if b"fmt " not in self.place or b"data" not in self.place: raise ValueError("no sound in it")
            fmt = self.read(f, b"fmt ")
            code, self.channels, self.rate, _, self.block, self.bits = struct.unpack("<HHIIHH", fmt[:16])
            if code == 0xFFFE: code = struct.unpack("<H", fmt[24:26])[0]
            if (code, self.bits) not in ((1, 16), (1, 24), (1, 32), (3, 32)): raise ValueError("unknown sample format %d, %d bits" % (code, self.bits))
            self.float = code == 3
            bext = self.read(f, b"bext") if b"bext" in self.place else b""
            self.start = struct.unpack("<Q", bext[338:346])[0] if len(bext) >= 346 else None
        self.length = self.place[b"data"][1] // self.block

    def read(self, f, name): at, n = self.place[name]; f.seek(at); return f.read(n)

    def sound(self, a, n):
        """Samples [a, a+n) as channels x n, with silence outside the file."""
        out = np.zeros((self.channels, n), np.float32); x, y = max(a, 0), min(a + n, self.length)
        if y <= x: return out
        with open(self.path, "rb") as f: f.seek(self.place[b"data"][0] + x * self.block); raw = f.read((y - x) * self.block)
        if self.float: s = np.frombuffer(raw, "<f4")
        elif self.bits == 16: s = np.frombuffer(raw, "<i2") / np.float32(2 ** 15)
        elif self.bits == 32: s = np.frombuffer(raw, "<i4") / np.float32(2 ** 31)
        else:
            b = np.frombuffer(raw, np.uint8).reshape(-1, 3); wide = np.zeros((len(b), 4), np.uint8); wide[:, 1:] = b
            s = wide.view("<i4")[:, 0] / np.float32(2 ** 31)
        out[:, x - a:y - a] = np.nan_to_num(s.reshape(-1, self.channels).T)
        return out


def energy(w, a=0, n=None):
    """Loudness every 2 ms, without the rumble. All channels together."""
    hop = round(w.rate * STEP); n = w.length - a if n is None else n; out = []
    for at in range(a, a + n - hop, hop * 15000):
        s = w.sound(at, min(hop * 15000, (a + n - at) // hop * hop) + 1); d = np.diff(s, axis=1)
        out.append((d * d).sum(0).reshape(-1, hop).mean(1))
    return np.concatenate(out) if out else np.zeros(1)


def onsets(e, count):
    """Where it suddenly becomes loud: the next 20 ms against the 200 ms before. Loudest first, as a clap is louder than words."""
    c = np.concatenate([[0], np.cumsum(e, dtype=np.float64)]); i = np.arange(len(e)); mean = lambda a, b: (c[np.clip(b, 0, len(e))] - c[np.clip(a, 0, len(e))]) / (np.clip(b, 0, len(e)) - np.clip(a, 0, len(e))).clip(1)
    floor = max(np.median(e), e.max() * 1e-9, 1e-14); loud = mean(i, i + 10)
    rise = np.log10(loud + floor) - np.log10(mean(i - 100, i - 1) + floor)
    rank = np.where(rise < 0.5, -99.0, rise + np.log10(loud + floor)); found = []
    for _ in range(count):
        k = int(rank.argmax())
        if rank[k] < -90: break
        found.append(k); rank[max(0, k - 50):k + 50] = -99
    return found


def loud_moments(e, count=400):
    """The loudest places, mostly words, at least 0.3 s apart. They are what tells one take from another."""
    c = np.concatenate([[0], np.cumsum(e, dtype=np.float64)]); m = (c[50:] - c[:-50]) / 50 if len(e) > 50 else np.zeros(1)
    m = np.where(m > 2 * np.median(m), m, 0); found = []
    for _ in range(count):
        k = int(m.argmax())
        if m[k] <= 0: break
        found.append((k + 25) * STEP); m[max(0, k - 150):k + 150] = 0
    return found


def piece(w, at, before, after, rate):
    """The loudest channel around a moment, at a common rate, so that files of 48 and 96 kHz can be compared."""
    a, n = round((at - before) * w.rate), round((before + after) * w.rate); s = w.sound(a, n); s = s - s.mean(1, keepdims=True)
    s = s[int((s * s).sum(1).argmax())]; m = round((before + after) * rate)
    return s if m == n else np.interp(np.arange(m) * (n / m), np.arange(n), s)


def likeness(a, b):
    """The best fit of a inside b: how like they are (0 to 1) and where, in samples. Small differences in level or polarity do not matter."""
    n = 1 << int(np.ceil(np.log2(len(a) + len(b)))); cross = np.fft.irfft(np.fft.rfft(b, n) * np.conj(np.fft.rfft(a, n)), n)[:len(b) - len(a) + 1]
    c = np.concatenate([[0], np.cumsum(b.astype(np.float64) ** 2)]); power = c[len(a):] - c[:-len(a)]
    r = np.abs(cross) / np.sqrt((a.astype(np.float64) ** 2).sum() * power + 1e-20); k = int(r.argmax()); return float(r[k]), k


class Ear:
    def __init__(self, w): self.w = w; self.e = energy(w)


def match(ref, other, r_at, places):
    """The places in other that sound as ref does at r_at: (likeness, time), best first and each place once."""
    rate = min(ref.w.rate, other.w.rate); a = piece(ref.w, r_at, 0.01, 0.13, rate); out = []
    for p in places: like, k = likeness(a, piece(other.w, p, 0.05, 0.2, rate)); out.append((like, p - 0.05 + k / rate + 0.01))
    best = []
    for x in sorted(out, reverse=True):
        if all(abs(x[1] - y[1]) > 0.04 for y in best): best.append(x)
    return best


def confirm(ref, other, shift, moments):
    """How many other sounds of the reference are found where they ought to be if [shift] is right: (found, tried)."""
    rate = min(ref.w.rate, other.w.rate); found = tried = 0
    for r in moments:
        p = r + shift
        if p < 0.2 or p > other.w.length / other.w.rate - 0.2: continue
        tried += 1; found += likeness(piece(ref.w, r, 0.15, 0.15, rate), piece(other.w, p, 0.17, 0.17, rate))[0] >= GOOD
    return found, tried


def find(ref, other, claps, moments):
    """
    A phone's clap sounds the same in every take, so a clap alone proves nothing. Each place that sounds right is tried against the other
    sudden sounds around it, mostly words, and is believed only when many of them agree and no other place does nearly as well.
    """
    places = [k * STEP for k in onsets(other.e, 400)]
    if not places or not claps: return None, "no sudden sound was found"
    ideas = []
    for r in claps:
        for like, at in match(ref, other, r, places)[:4]:
            if like >= GOOD and all(abs(at - r - i) > 0.04 for i in ideas): ideas.append(at - r)
    if not ideas: return None, "the clap was not found"
    tested = []
    for i in ideas:
        near = sorted(moments, key=lambda m: abs(m - claps[0]))[:40]; found, tried = confirm(ref, other, i, near); tested.append((found, tried, i))
    tested.sort(reverse=True); found, tried, shift = tested[0]; second = tested[1][0] if len(tested) > 1 else 0
    if found < LEAST or found < 0.3 * tried or found < 2 * second: return None, "only %d of %d sounds around it agree, and %d at another place" % (found, tried, second)
    good = []
    for r in claps:
        m = match(ref, other, r, [r + shift])[0]
        if m[0] >= GOOD and abs(m[1] - r - shift) < 0.04: good.append((r, m[1], m[0]))
    return good[0], "%d of %d other sounds agree" % (found, tried)


def claps(e):
    """The loudest sudden sounds. When two are about as loud, as with a clap at each end, the earlier comes first."""
    k = onsets(e, 8); loud = lambda i: np.log10(e[i:i + 10].mean() + 1e-14)
    top = max(map(loud, k), default=0); return [i * STEP for i in sorted((i for i in k if loud(i) > top - 0.4)) + [i for i in k if loud(i) <= top - 0.4]]


def timecode(seconds, fps):
    f = int(seconds % DAY * fps + 1e-6); return "%02d:%02d:%02d:%02d" % (f // fps // 3600, f // fps // 60 % 60, f // fps % 60, f % fps)


def write_copy(w, path, start):
    """Everything is copied as it is, except the start time in bext and, if it is there, in iXML."""
    with open(w.path, "rb") as f:
        if b"bext" in w.place: bext = bytearray(w.read(f, b"bext").ljust(602, b"\0"))
        else: bext = bytearray(602); bext[:28] = b"Start time from clap-sync.py"; bext[346] = 1
        bext[338:346] = struct.pack("<Q", start)
        new = {b"bext": bytes(bext)}
        if b"iXML" in w.place:
            x = w.read(f, b"iXML")
            for tag, v in ((b"HI", start >> 32), (b"LO", start & 0xFFFFFFFF)):
                x = re.sub(rb"(<TIMESTAMP_SAMPLES_SINCE_MIDNIGHT_" + tag + rb">)[^<]*", lambda m: m[1] + str(v).encode(), x)
            new[b"iXML"] = x
        order = [c for c in w.chunks if c[0] != b"ds64"]
        if b"bext" not in w.place: order.insert([c[0] for c in order].index(b"fmt "), (b"bext", None, 602))
        sizes = [len(new[c[0]]) if c[0] in new else c[2] for c in order]; total = 4 + sum(8 + n + (n & 1) for n in sizes); large = total + 36 >= LIMIT
        with open(path, "xb") as o:  # never over a file that is there
            o.write((b"RF64" if large else b"RIFF") + struct.pack("<I", 0xFFFFFFFF if large else total) + b"WAVE")
            if large: o.write(struct.pack("<4sIQQQI", b"ds64", 28, total + 36, w.place[b"data"][1], w.length, 0))
            for (name, at, n), size in zip(order, sizes):
                o.write(name + struct.pack("<I", 0xFFFFFFFF if large and name == b"data" else size))
                if name in new: o.write(new[name])
                else:
                    f.seek(at); left = n
                    while left: b = f.read(min(left, 1 << 22)); o.write(b); left -= len(b)
                if size & 1: o.write(b"\0")


def main():
    a = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    a.add_argument("reference"); a.add_argument("others", nargs="+"); a.add_argument("-o", "--out", required=True, help="folder for the copies")
    a.add_argument("--within", type=float, default=120, help="seconds at the start, and at the end, of the reference where a clap is looked for")
    a.add_argument("--fps", type=int, default=25, help="only for how times are written here")
    o = a.parse_args()
    try: ref = Ear(Wav(o.reference))
    except (ValueError, OSError, struct.error) as e: sys.exit("Stopped: %s: %s" % (o.reference, e))
    w = ref.w; length = w.length / w.rate
    if w.start is None: sys.exit("Stopped: the reference has no start time.")
    if w.start == 0: print("Note: the reference starts at 00:00:00:00. Was its timecode running?")
    n = max(1, round(min(o.within, length) / STEP)); first = claps(ref.e[:n]); moments = loud_moments(ref.e); skip = max(0, len(ref.e) - n)
    last = [(skip + k) * STEP for k in onsets(ref.e[skip:], 8)] if length > 60 else []
    os.makedirs(o.out, exist_ok=True); bad = 0
    for path in o.others:
        name = os.path.basename(path)
        try:
            other = Ear(Wav(path)); got, why = find(ref, other, first, moments)
            if got is None: bad += 1; print("%s: UNCERTAIN, not copied: %s" % (name, why)); continue
            r, x, like = got; start = w.start / w.rate + r - x
            lines = ["%s: starts at %s. The same sound is at %.3f s here and at %s in the reference. Likeness %.2f; %s." % (name, timecode(start, o.fps), x, timecode(w.start / w.rate + r, o.fps), like, why)]
            ends = [t for t in last if t - r > 30]
            if ends:
                found = [(t, m) for t in ends for m in match(ref, other, t, [x + t - r])[:1] if m[0] >= GOOD and abs(m[1] - (x + t - r)) < 0.01 + (t - r) * 200e-6]
                if found:
                    t, m = found[0]; late = (m[1] - x) - (t - r); ppm = late / (t - r) * 1e6
                    lines.append("   Drift after %d min %02d s: %+.1f ms, %+.2f frames (%+.1f ppm, %+.0f ms an hour). + means that this recorder's clock is fast. Not corrected." % ((t - r) // 60, (t - r) % 60, late * 1000, late * o.fps, ppm, ppm * 3.6))
                else: lines.append("   Drift: no certain sound at the end, so it is not known.")
            else: lines.append("   Drift: not measured, there is no later sound to compare.")
            out = os.path.join(o.out, name); write_copy(other.w, out, round(start % DAY * other.w.rate) % (DAY * other.w.rate)); print("\n".join(lines))
        except FileExistsError: bad += 1; print("%s: not copied, there is already a file with that name in the folder." % name)
        except (ValueError, OSError, struct.error) as e: bad += 1; print("%s: not copied: %s" % (name, e))
    sys.exit(1 if bad else 0)


if __name__ == "__main__": main()
