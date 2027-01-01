#!/usr/bin/env python3
"""Checks btsnoop-one.py on a made-up log with one recorder and two other devices. Run: python3 tools/test_btsnoop_one.py"""
import io, os, struct, subprocess, sys, tempfile, unittest, zipfile

TOOL = os.path.join(os.path.dirname(os.path.abspath(__file__)), "btsnoop-one.py")
REC, HEADSET, PHONE = bytes.fromhex("0102030405c6"), bytes.fromhex("a1a2a3a4a5a6"), bytes.fromhex("b1b2b3b4b5b6")
SECRETS = [b"SecretHeadset", b"OtherData", b"MyPhoneName", b"KEYKEYKEYKEYKEYK", b"CommandData", b"SER1234"]


class Log:
    def __init__(self): self.b = b"btsnoop\0" + struct.pack(">II", 1, 1002); self.t = 0x00DCDDB30F2F8000 + 1_800_000_000_000_000
    def add(self, received, body, lost=0):
        self.t += 10_000; self.b += struct.pack(">IIIIq", len(body) + lost, len(body), int(received), 0, self.t) + body
    def event(self, code, p): self.add(True, bytes([4, code, len(p)]) + p)
    def advert(self, address, data, extended=False):
        if extended: p = b"\x0d\x01" + b"\x13\0\0" + address + b"\x01\0\xff\x7f\xc4\0\0\0" + bytes(6) + bytes([len(data)]) + data
        else: p = b"\x02\x01\0\0" + address + bytes([len(data)]) + data + b"\xc4"
        self.event(0x3E, p)
    def connect(self, handle, address, enhanced=True):
        p = bytes([0x0A if enhanced else 1, 0]) + struct.pack("<H", handle) + b"\0\0" + address + ((PHONE + bytes(6)) if enhanced else b"") + struct.pack("<HHH", 24, 0, 500) + b"\0"
        self.event(0x3E, p)
    def drop(self, handle): self.event(5, b"\0" + struct.pack("<H", handle) + b"\x13")
    def acl(self, received, handle, channel, data, split=0, lost=0):
        whole = struct.pack("<HH", len(data), channel) + data
        parts = [whole[:split], whole[split:]] if split else [whole]
        for i, x in enumerate(parts):
            self.add(received, b"\x02" + struct.pack("<HH", handle | ((1 if i else 2) << 12), len(x)) + x, lost)


def ad(name): return b"\x02\x01\x06" + bytes([len(name) + 1, 9]) + name


def sample():
    l = Log()
    l.acl(True, 0x0099, 4, b"\x1b\x01\0OtherData")  # began before the log
    l.add(False, b"\x01\x01\x20\x0bCommandData")
    l.advert(HEADSET, ad(b"SecretHeadset")); l.advert(REC, ad(b"F2"), extended=True); l.advert(REC, ad(b"F2"))
    l.connect(0x40, HEADSET, enhanced=False); l.connect(0x41, REC)
    l.acl(False, 0x41, 4, b"\x02\x05\x02"); l.acl(True, 0x41, 4, b"\x03\xa0\0")
    l.acl(True, 0x41, 4, b"\x09\x15" + b"\x11\0\x10\x12\0" + bytes(range(16)))  # notify characteristic at 0x12
    l.acl(True, 0x41, 4, b"\x09\x07\x20\0\x02\x21\0\x25\x2a"); l.acl(False, 0x41, 4, b"\x0a\x21\0"); l.acl(True, 0x41, 4, b"\x0bSER1234")
    l.acl(False, 0x41, 4, b"\x08\x01\0\xff\xff\x25\x2a"); l.acl(True, 0x41, 4, b"\x09\x09\x21\0SER1234")
    l.acl(True, 0x41, 4, b"\x0a\x03\0"); l.acl(False, 0x41, 4, b"\x0bMyPhoneName")
    l.acl(True, 0x41, 6, b"\x06KEYKEYKEYKEYKEYK"); l.acl(False, 0x41, 0x20, b"OtherData")
    l.acl(True, 0x40, 4, b"\x1b\x12\0OtherData")
    l.acl(False, 0x41, 4, b"\x52\x16\0\xa2\x01\x00"); l.acl(True, 0x41, 4, b"\x1b\x12\0\x92\x01\x01", split=6)
    l.acl(True, 0x41, 4, b"\x1b\x12\0\x83\x01", lost=3)
    l.drop(0x41); l.connect(0x41, HEADSET)  # the same number, now another device
    l.acl(True, 0x41, 4, b"\x1b\x12\0OtherData"); l.drop(0x40)
    return l.b


class Test(unittest.TestCase):
    def setUp(self):
        self.dir = tempfile.TemporaryDirectory(); self.log = os.path.join(self.dir.name, "log")
        with open(self.log, "wb") as f: f.write(sample())
    def tearDown(self): self.dir.cleanup()
    def run_tool(self, *a, log=None): return subprocess.run([sys.executable, "-I", TOOL, log or self.log, *a], capture_output=True, text=True)

    def check(self, text):
        for s in SECRETS:
            self.assertNotIn(s.decode(), text); self.assertNotIn(s.hex(" "), text); self.assertNotIn(s.hex(), text)
        for x in (REC, HEADSET, PHONE):
            for form in (x, x[::-1]):
                for join in ("", " ", ":"): self.assertNotIn(join.join("%02x" % b for b in form), text.lower())

    def test_only_the_recorder_comes_through(self):
        r = self.run_tool("--device", "F2"); self.check(r.stdout)
        for wanted in ("CONNECTED  interval=30.00 ms latency=0 timeout=5000 ms", "a2 01 00", "DISCONNECTED  reason=13", "rssi=-60", "pairing   (left out",
                       "NOTIFY    [0012 0f0e0d0c-0b0a-0908-0706-050403020100] 92 01 01", "83 01  (cut short"):
            self.assertIn(wanted, r.stdout)
        self.assertEqual(r.stdout.count("NOTIFY"), 2); self.assertEqual(r.stdout.count("advert "), 1)
        self.assertIn("1 packets belong to connections that began before", r.stderr)

    def test_the_list_hides_others_unless_asked(self):
        r = self.run_tool(); self.assertIn("F2", r.stdout); self.assertNotIn("SecretHeadset", r.stdout); self.assertIn("1 other devices", r.stdout)
        self.assertIn("SecretHeadset", self.run_tool("--all").stdout)

    def test_bug_report_older_part_first(self):
        path = os.path.join(self.dir.name, "r.zip")
        later = Log(); later.t += 10 ** 9; later.connect(0x50, REC); later.acl(True, 0x50, 4, b"\x1b\x12\0\x77\x77")
        with zipfile.ZipFile(path, "w") as z:
            z.writestr("FS/data/misc/bluetooth/logs/btsnoop_hci.log", later.b); z.writestr("FS/data/misc/bluetooth/logs/btsnoop_hci.log.last", sample()); z.writestr("main.txt", "MyPhoneName")
        t = self.run_tool("--device", "1", log=path).stdout; self.check(t); self.assertLess(t.index("92 01 01"), t.index("77 77"))

    def test_damaged_or_wrong_files(self):
        whole = sample()
        for n in range(0, len(whole), 7):
            with open(self.log, "wb") as f: f.write(whole[:n])
            if n % 91 == 0: self.assertNotIn("Traceback", self.run_tool("--device", "F2").stderr)
        with open(self.log, "wb") as f: f.write(b"hello")
        self.assertIn("not a Bluetooth log", self.run_tool().stderr)


if __name__ == "__main__": unittest.main()
