#!/usr/bin/env python3
"""Takes one recorder's traffic out of an Android Bluetooth log, and leaves everything else behind.

  python3 btsnoop-one.py LOG                     lists the Zoom recorders in the log, and only counts other devices
  python3 btsnoop-one.py LOG --all               lists every device (private: do not share that list)
  python3 btsnoop-one.py LOG --device 1          writes the traffic of number 1 in the list
  python3 btsnoop-one.py LOG --device F2 -o out.txt

LOG is btsnoop_hci.log, or the whole bug report as a .zip (then nothing but the Bluetooth log is read from it).

The result is plain text, so it can be read through before it is shared. Only what is known to be needed is let through:
the recorder's own advertising, when its connection began and ended, and the ATT data inside that connection. Left out:
all other devices, every Bluetooth address, serial numbers, pairing keys, and the answers the phone gives about itself, such as its name.
"""
import argparse, io, re, struct, sys, zipfile
from datetime import datetime, timedelta

EPOCH = 0x00DCDDB30F2F8000  # microseconds from year 0 to 1970
ZOOM = re.compile(r"zoom|^(f[1-8]|h\d|q\d|l\d|p\d|m\d|u\d)", re.I)
SERVICES = {"70bcfdf1-3600-185b-d562-b64c851dc87d", "5e981594-cd7d-4201-86b9-560cf375abae", "530ca1f1-ae57-208b-d745-7e1550e00cc3"}
ATT = {0x01: "error", 0x02: "mtu?", 0x03: "mtu", 0x04: "info?", 0x05: "info", 0x06: "find?", 0x07: "find", 0x08: "readtype?", 0x09: "readtype",
       0x0A: "read?", 0x0B: "read", 0x0C: "readblob?", 0x0D: "readblob", 0x0E: "readmany?", 0x0F: "readmany", 0x10: "services?", 0x11: "services",
       0x12: "write?", 0x13: "write-ok", 0x16: "prepare?", 0x17: "prepare", 0x18: "execute?", 0x19: "execute", 0x1B: "NOTIFY",
       0x1D: "INDICATE", 0x1E: "confirm", 0x52: "WRITE", 0xD2: "signed-write"}
WITH_HANDLE = {0x0A, 0x0C, 0x12, 0x16, 0x1B, 0x1D, 0x52, 0xD2}
PERSONAL = {"2a23", "2a25"}  # system id, often made from the address, and serial number
PHONE_ANSWERS = {0x05, 0x07, 0x09, 0x0B, 0x0D, 0x0F, 0x11, 0x1B, 0x1D, 0x21, 0x23}


def records(data):
    if data[:8] != b"btsnoop\0":
        raise ValueError("this is not a Bluetooth log (btsnoop)")
    if struct.unpack(">I", data[12:16])[0] != 1002:
        raise ValueError("unknown kind of Bluetooth log")
    at = 16
    while at + 24 <= len(data):
        whole, kept, flags, _, time = struct.unpack(">IIIIq", data[at:at + 24])
        body = data[at + 24:at + 24 + kept]
        at += 24 + kept
        if len(body) == kept and body:
            yield time - EPOCH, bool(flags & 1), body, kept < whole


def load(path):
    """The older part first, if Android has begun a new file."""
    with open(path, "rb") as f:
        data = f.read()
    if not data.startswith(b"PK"):
        return [data]
    with zipfile.ZipFile(io.BytesIO(data)) as z:
        names = [n for n in z.namelist() if re.search(r"btsnoop_hci\.log(\.last)?$", n)]
        if not names:
            raise ValueError("there is no Bluetooth log in the bug report. Was it switched on?")
        return [z.read(n) for n in sorted(names, key=lambda n: not n.endswith(".last"))]


def uuid(raw):
    h = raw[::-1].hex()
    return h if len(raw) == 2 else "-".join((h[:8], h[8:12], h[12:16], h[16:20], h[20:]))


def advert(data):
    name, services, i = None, set(), 0
    while i + 1 < len(data) and data[i]:
        kind, value = data[i + 1], data[i + 2:i + 1 + data[i]]
        if kind in (8, 9):
            name = value.decode("utf-8", "replace")
        if kind in (6, 7):
            services |= {uuid(value[k:k + 16]) for k in range(0, len(value) - 15, 16)}
        i += 1 + data[i]
    return name, services


class Device:
    def __init__(self, address):
        self.address, self.name, self.services = address, None, set()
        self.adverts = self.packets = self.connections = 0

    @property
    def zoom(self):
        return bool(self.services & SERVICES or self.name and ZOOM.search(self.name))


def events(parts):
    """Everything about Low Energy connections, as (time, kind, address, ...). The rest of the log is never looked at."""
    for part in parts:
        handles, pieces = {}, {}  # a new file can begin in the middle of a connection, but numbers may be reused
        for time, received, b, cut in records(part):
            if b[0] == 4 and len(b) > 3:
                if b[1] == 0x3E:
                    e = b[3:]
                    if e[0] in (0x01, 0x0A, 0x29) and len(e) >= 12 and e[1] == 0:
                        handle, address = struct.unpack("<H", e[2:4])[0] & 0xFFF, e[6:12]
                        handles[handle] = address
                        for k in [k for k in pieces if k[0] == handle]: del pieces[k]
                        p = e[24:] if e[0] != 0x01 else e[12:]
                        timing = struct.unpack("<HHH", p[:6]) if len(p) >= 6 else None
                        yield time, "connected", address, timing
                    elif e[0] in (0x02, 0x0D):
                        yield from adverts(time, e)
                elif b[1] == 0x05 and len(b) >= 7:
                    address = handles.pop(struct.unpack("<H", b[4:6])[0] & 0xFFF, None)
                    if address:
                        yield time, "disconnected", address, b[6]
            elif b[0] == 2 and len(b) >= 5:
                head = struct.unpack("<H", b[1:3])[0]
                handle, first, data = head & 0xFFF, (head >> 12) & 3 != 1, b[5:]
                address, key = handles.get(handle), (handle, received)
                if address is None:
                    if handle not in handles: yield time, "unknown", None, None
                    continue
                if first: pieces[key] = [b"", False]
                elif key not in pieces: continue
                pieces[key][0] += data; pieces[key][1] |= cut
                whole, was_cut = pieces[key]
                if was_cut or len(whole) >= 4 and len(whole) >= 4 + struct.unpack("<H", whole[:2])[0]:
                    del pieces[key]
                    if len(whole) >= 4:
                        size, channel = struct.unpack("<HH", whole[:4])
                        yield time, "data", address, (received, channel, whole[4:4 + size], was_cut)


def adverts(time, e):
    i = 2
    for _ in range(e[1]):
        if e[0] == 0x02:
            if i + 9 > len(e): return
            address, size, start = e[i + 2:i + 8], e[i + 8], i + 9
            rssi = e[start + size] if start + size < len(e) else 127
            i = start + size + 1
        else:
            if i + 24 > len(e): return
            address, size, start, rssi = e[i + 3:i + 9], e[i + 23], i + 24, e[i + 13]
            i = start + size
        yield time, "advert", address, (e[start:start + size], rssi - 256 if rssi > 127 else rssi)


def survey(parts):
    found = {}
    for time, kind, address, more in events(parts):
        if address is None: continue
        d = found.setdefault(address, Device(address))
        if kind == "advert":
            d.adverts += 1
            name, services = advert(more[0])
            d.name = name or d.name; d.services |= services
        elif kind == "connected": d.connections += 1
        elif kind == "data":
            d.packets += 1
            received, channel, p, _ = more
            if channel == 4 and received and p[:1] == b"\x11" and len(p) > 2 and p[1] == 20:
                d.services |= {uuid(p[k + 4:k + 20]) for k in range(2, len(p) - 19, 20)}
    return sorted(found.values(), key=lambda d: (not d.zoom, -d.connections, -d.packets, d.address))


def extract(parts, chosen, out):
    names, last_advert, lines, missing, asked, reading = {}, {}, 0, 0, None, None
    def put(time, text):
        nonlocal lines
        clock = datetime(1970, 1, 1) + timedelta(microseconds=time)
        out.write("%s  %s\n" % (local(clock), text)); lines += 1
    out.write("# One recorder's Bluetooth traffic. Addresses and all other devices are left out.\n"
              "# Time is this computer's time zone. > from the phone, < from the recorder. [handle uuid] data\n")
    for time, kind, address, more in events(parts):
        if kind == "unknown": missing += 1
        if address != chosen: continue
        if kind == "advert":
            # The same thing is sent many times a second: once is enough, and then every 5 s.
            data, rssi = more
            if time - last_advert.get(data, -10 ** 18) >= 5_000_000:
                last_advert[data] = time; put(time, "advert     %s  rssi=%d" % (data.hex(" "), rssi))
        elif kind == "connected":
            put(time, "CONNECTED" + ("  interval=%.2f ms latency=%d timeout=%d ms" % (more[0] * 1.25, more[1], more[2] * 10) if more else ""))
        elif kind == "disconnected":
            put(time, "DISCONNECTED  reason=%02x" % more)
        else:
            received, channel, p, cut = more
            mark = "<" if received else ">"
            tail = "  (cut short in the log)" if cut else ""
            if channel == 5: put(time, "%s link      %s%s" % (mark, p.hex(" "), tail))
            elif channel == 6: put(time, "%s pairing   (left out: may hold keys)" % mark)
            elif channel != 4 or not p: put(time, "%s channel %d (left out, %d bytes)" % (mark, channel, len(p)))
            else:
                op, body = p[0], p[1:]
                word = ATT.get(op, "op-%02x" % op)
                if not received and op in PHONE_ANSWERS:
                    put(time, "%s %-9s (left out: the phone about itself, %d bytes)" % (mark, word, len(body))); continue
                if received and op == 0x09 and len(p) > 1 and p[1] in (7, 21):  # characteristics
                    for k in range(2, len(p) - p[1] + 1, p[1]):
                        names[struct.unpack("<H", p[k + 3:k + 5])[0]] = uuid(p[k + 5:k + p[1]])
                if received and op == 0x05 and len(p) > 1:
                    step = 4 if p[1] == 1 else 18
                    for k in range(2, len(p) - step + 1, step):
                        names.setdefault(struct.unpack("<H", p[k:k + 2])[0], uuid(p[k + 2:k + step]))
                if not received and op in (0x0A, 0x0C) and len(body) >= 2: asked = names.get(struct.unpack("<H", body[:2])[0])
                if received and op in (0x0B, 0x0D) and asked in PERSONAL or received and op == 0x09 and reading in PERSONAL:
                    put(time, "%s %-9s (left out: serial number, %d bytes)" % (mark, word, len(body))); continue
                if not received and op == 0x08: reading = uuid(body[4:]) if len(body) in (6, 20) else None
                where = ""
                # What the recorder asks the phone about has the phone's numbers, not its own.
                ours = not received or op in (0x1B, 0x1D)
                if op in WITH_HANDLE and len(body) >= 2:
                    handle = struct.unpack("<H", body[:2])[0]; body = body[2:]
                    where = "[%04x %s] " % (handle, names.get(handle, "?") if ours else "phone")
                put(time, "%s %-9s %s%s%s" % (mark, word, where, body.hex(" "), tail))
    return lines, missing


def local(utc):
    """The log has universal time; a wrist watch has not."""
    seconds = (utc - datetime(1970, 1, 1)).total_seconds()
    return (datetime.fromtimestamp(int(seconds)) + timedelta(microseconds=utc.microsecond)).strftime("%H:%M:%S.%f")[:-3]


def main():
    a = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    a.add_argument("log"); a.add_argument("--all", action="store_true"); a.add_argument("--device"); a.add_argument("-o", "--out")
    o = a.parse_args()
    try:
        parts = load(o.log); devices = survey(parts)
    except (ValueError, OSError, zipfile.BadZipFile) as e:
        sys.exit("Stopped: %s" % e)
    text = lambda d: ":".join("%02x" % x for x in d.address[::-1])
    if not o.device:
        shown = devices if o.all else [d for d in devices if d.zoom]
        for n, d in enumerate(shown, 1):
            print("%2d  %-20s %s  %d connections, %d packets, %d adverts" % (n, d.name or "(no name)", text(d), d.connections, d.packets, d.adverts))
        if not o.all: print("%d other devices are not shown. If the recorder is missing: --all" % (len(devices) - len(shown)))
        return
    if re.fullmatch(r"\d{1,3}", o.device): hits = devices[int(o.device) - 1:int(o.device)] if int(o.device) else []
    else: hits = [d for d in devices if o.device.lower() in (text(d), (d.name or "").lower())]
    if len(hits) != 1: sys.exit("Stopped: %s devices match. Choose a number from the list." % (len(hits) or "no"))
    with (open(o.out, "w", encoding="utf-8") if o.out else sys.stdout) as out:
        lines, missing = extract(parts, hits[0].address, out)
    print("%d lines. Read them through before you share them." % lines, file=sys.stderr)
    if missing: print("Note: %d packets belong to connections that began before the log did. They cannot be told apart and are left out." % missing, file=sys.stderr)


if __name__ == "__main__":
    main()
