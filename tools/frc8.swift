// Talks to a Zoom recorder over USB as an FRC-8 would, and writes down every byte both ways. For a Mac.
//
//   swift -suppress-warnings tools/frc8.swift               greeting and keep-alive only. Changes nothing in the recorder.
//   swift -suppress-warnings tools/frc8.swift --greeting 2  the same, with a second greeting that others needed for the F8n Pro
//   swift -suppress-warnings tools/frc8.swift --commands    also lets you type commands, one at a time
//   swift -suppress-warnings tools/frc8.swift --list        shows the MIDI ports and sends nothing
//
// Read docs/USB-CARD.md first: one setting in the recorder must be right before the cable goes in.
// The bytes come from the sources in NOTICE. What we have seen ourselves is in docs/USB-FRC8.md.

import CoreMIDI
import Foundation

setvbuf(stdout, nil, _IOLBF, 0)
var args = Array(CommandLine.arguments.dropFirst())
func take(_ flag: String) -> Bool { if let i = args.firstIndex(of: flag) { args.remove(at: i); return true }; return false }
func value(_ flag: String) -> String? { if let i = args.firstIndex(of: flag), i + 1 < args.count { let v = args[i + 1]; args.removeSubrange(i...i + 1); return v }; return nil }
let onlyList = take("--list"), commands = take("--commands"), second = value("--greeting") == "2", folder = value("--log") ?? "captures"
guard args.isEmpty else { print("I do not know \(args.joined(separator: " ")). See the top of tools/frc8.swift."); exit(2) }

func name(_ e: MIDIObjectRef) -> String {
    var s: Unmanaged<CFString>?
    return MIDIObjectGetStringProperty(e, kMIDIPropertyDisplayName, &s) == noErr ? (s?.takeRetainedValue() as String? ?? "") : ""
}
func online(_ e: MIDIObjectRef) -> Bool { var off: Int32 = 0; MIDIObjectGetIntegerProperty(e, kMIDIPropertyOffline, &off); return off == 0 }
func recorderPorts() -> (from: MIDIEndpointRef, to: MIDIEndpointRef)? {
    let from = (0..<MIDIGetNumberOfSources()).map(MIDIGetSource).first { name($0).contains("F Series") && online($0) }
    let to = (0..<MIDIGetNumberOfDestinations()).map(MIDIGetDestination).first { name($0).contains("F Series") && online($0) }
    if let f = from, let t = to { return (f, t) }; return nil
}
if onlyList {
    print("From:"); (0..<MIDIGetNumberOfSources()).forEach { print("  " + name(MIDIGetSource($0))) }
    print("To:"); (0..<MIDIGetNumberOfDestinations()).forEach { print("  " + name(MIDIGetDestination($0))) }
    print(recorderPorts() == nil ? "No recorder: no port has \"F Series\" in its name." : "The recorder is there."); exit(0)
}

// --- The log ---

let began = DispatchTime.now().uptimeNanoseconds
func seconds() -> Double { Double(DispatchTime.now().uptimeNanoseconds - began) / 1e9 }
let stamp: String = { let f = DateFormatter(); f.locale = Locale(identifier: "en_US_POSIX"); f.dateFormat = "yyyyMMdd-HHmmss"; return f.string(from: Date()) }()
try? FileManager.default.createDirectory(atPath: folder, withIntermediateDirectories: true)
let path = "\(folder)/frc8-\(stamp).log"
guard FileManager.default.createFile(atPath: path, contents: nil), let file = FileHandle(forWritingAtPath: path) else { print("Cannot write \(path)"); exit(1) }
func hex(_ b: [UInt8]) -> String { b.map { String(format: "%02X", $0) }.joined(separator: " ") }
/// [quiet] goes to the file only: meters and keep-alive would hide the rest.
func log(_ way: String, _ text: String, quiet: Bool = false) {
    let line = String(format: "%10.3f %@ %@", seconds(), way, text)
    file.write((line + "\n").data(using: .utf8)!); if !quiet { print(line) }
}

// --- What a message is said to mean. Reported by others, not confirmed. ---

let lamps: [UInt8: String] = [0x10: "LR", 0x11: "MAIN", 0x12: "SUB", 0x22: "STOP", 0x26: "TRIM", 0x27: "PAN", 0x28: "PLAY", 0x29: "REC"]
func meaning(_ m: [UInt8]) -> String {
    guard let s = m.first else { return "" }
    if s == 0xF0 { return m.count > 9 && m[1] == 0x52 ? String(format: "Zoom message %02X", m[8]) : "" }
    guard m.count >= 2 else { return "" }
    let n = m[1], v = m.count > 2 ? m[2] : 0
    switch s {
    case 0x80 where n == 0 && v == 0: return "answer to the greeting"
    case 0x90:
        let on = v > 0 ? "on" : "off"
        if n < 8 { return "lamp arm \(n + 1) \(on)" }; if n < 16 { return "lamp PFL \(n - 7) \(on)" }; if 24..<32 ~= n { return "lamp green \(n - 23) \(on)" }
        return lamps[n].map { "lamp \($0) \(on)" } ?? "lamp \(String(format: "%02X", n)) \(on)"
    case 0x92: return "fader \(n + 1) = \(v)"
    case 0x98: return "pan \(n + 1) = \(v)"
    case 0x8A: return "arm \(n + 1) = \(v)"
    case 0x8B: return "PFL \(n + 1) = \(v)"
    case 0xD0...0xDF: return "meter \(s & 15) = \(n)"
    default: return ""
    }
}

// --- State. Everything runs on the main queue. ---

var client = MIDIClientRef(), input = MIDIPortRef(), output = MIDIPortRef()
var link: (from: MIDIEndpointRef, to: MIDIEndpointRef)?
var heard = false, answered = false, greetedAt = -10.0, greetings = 0, secondDone = false, busyUntil = 0.0
var seen: [String: Int] = [:], last: [String: String] = [:], highest: [UInt8: UInt8] = [:]

func send(_ b: [UInt8], _ why: String = "", quiet: Bool = false) {
    guard let l = link else { return }
    var list = MIDIPacketList(); let p = MIDIPacketListInit(&list)
    _ = MIDIPacketListAdd(&list, MemoryLayout<MIDIPacketList>.size, p, 0, b.count, b)
    let r = MIDISend(output, l.to, &list)
    log("to  ", hex(b) + (why.isEmpty ? "" : "   \(why)") + (r == noErr ? "" : "   NOT SENT, error \(r)"), quiet: quiet)
}
func later(_ ms: Int, _ f: @escaping () -> Void) { DispatchQueue.main.asyncAfter(deadline: .now() + .milliseconds(ms), execute: f) }
let zoom: [UInt8] = [0xF0, 0x52, 0x00, 0x74, 0x00, 0x00, 0x00, 0x63]
/// Says that the FRC-8 is fed with 12.00 V.
let supply = zoom + [0x0F, 0x01, 0x00, 0x09, 0x30, 0x09, 0x30, 0x00, 0xF7]

func received(_ m: [UInt8]) {
    let what = meaning(m), meter = m[0] & 0xF0 == 0xD0, alive = m == [0xFE]
    log("from", hex(m) + (what.isEmpty ? "" : "   \(what)"), quiet: meter || alive)
    let kind = m[0] == 0xF0 ? (m.count > 9 ? String(format: "F0 .. %02X", m[8]) : "F0") : String(format: "%02X", m[0])
    seen[kind, default: 0] += 1
    if meter, m.count > 1 { highest[m[0] & 15] = max(highest[m[0] & 15] ?? 0, m[1]) }
    else if !alive { last[m[0] == 0xF0 ? kind : hex(Array(m.prefix(2)))] = hex(m) + "   " + what }
    if alive { return }
    if !heard { heard = true; log("note", "The recorder answers."); later(3000) { if heard && !answered { log("note", "No 80 00 00 so far. Others report the same for the F8n Pro. Waiting; nothing more is sent than the keep-alive.") } } }
    if m == [0x80, 0, 0] && !answered {
        answered = true
        // The short form of CA: a program change has one value.
        for (i, b) in [[0xB7, 0x02, 0x00], [0x91, 0x00, 0x00], [0x93, 0x00, 0x00], [0xCA, 0x00]].enumerated() { later(50 * (i + 1)) { send(b.map { UInt8($0) }, "greeting, part \(i + 2)") } }
    }
    if second && !secondDone {
        secondDone = true
        later(100) { send(zoom + [0x03, 0x01, 0x01, 0, 0, 0, 0, 0, 0, 0xF7], "second greeting"); send(supply, "second greeting: 12.00 V") }
    }
}

/// Messages may share a packet, be split between packets, leave out a repeated first byte, or have a clock byte inside them.
var part: [UInt8] = [], running: UInt8 = 0
func feed(_ bytes: [UInt8]) {
    func length(_ s: UInt8) -> Int { switch s { case 0xC0...0xDF, 0xF1, 0xF3: return 2; case 0xF6: return 1; default: return 3 } }
    for b in bytes {
        if b >= 0xF8 { received([b]); continue }
        if part.first == 0xF0 {
            if b < 0x80 { part.append(b); continue }
            if b == 0xF7 { part.append(b); received(part); part = []; continue }
            log("note", "broken off: " + hex(part)); part = []
        }
        if b == 0xF7 { continue }
        if b >= 0x80 { if !part.isEmpty { log("note", "broken off: " + hex(part)) }; part = [b]; running = b < 0xF0 ? b : 0 }
        else if part.isEmpty { if running == 0 { log("note", "a loose byte: " + hex([b])); continue }; part = [running, b] }
        else { part.append(b) }
        if part[0] != 0xF0 && part.count == length(part[0]) { received(part); part = [] }
    }
}

func look() {
    let now = recorderPorts()
    if let l = link, now?.from != l.from || now?.to != l.to {
        log("note", "THE PORT IS GONE. The cable was pulled, or the recorder left FRC-8 mode."); MIDIPortDisconnectSource(input, l.from); link = nil
    }
    if link == nil, let n = now {
        link = n; heard = false; answered = false; secondDone = false; greetedAt = -10; greetings = 0; part = []; running = 0
        log("note", "Port found: \(name(n.from))"); MIDIPortConnectSource(input, n.from, nil)
    }
}

func check(_ r: OSStatus, _ what: String) { if r != noErr { print("\(what): error \(r)"); exit(1) } }
check(MIDIClientCreateWithBlock("frc8" as CFString, &client) { _ in DispatchQueue.main.async(execute: look) }, "MIDI")
check(MIDIInputPortCreateWithBlock(client, "in" as CFString, &input) { list, _ in
    var all: [[UInt8]] = []
    for p in list.unsafeSequence() { let raw = UnsafeRawPointer(p); let n = Int(raw.loadUnaligned(fromByteOffset: 8, as: UInt16.self)); all.append([UInt8](UnsafeRawBufferPointer(start: raw + 10, count: n))) }
    DispatchQueue.main.async { all.forEach(feed) }
}, "MIDI in")
check(MIDIOutputPortCreate(client, "out" as CFString, &output), "MIDI out")

// --- Commands ---

let help = "Commands: fader <1-8 or m> <0-255>   arm <1-8>   pfl <1-8>   rec   stop   note <text>   quit"
func press(_ n: UInt8, _ what: String) { send([0x90, n, 0x7F], "\(what) down"); later(80) { send([0x90, n, 0x00], "\(what) up") } }
func command(_ line: String) {
    let w = line.lowercased().split(separator: " ").map(String.init); guard let c = w.first else { return }
    if c == "quit" { finish() }
    if c == "note" { log("note", "USER: " + line.dropFirst(5)); return }
    guard commands else { print("Only note and quit here. Start with --commands for the rest."); return }
    guard link != nil, heard else { print("The recorder has not answered, so nothing is sent."); return }
    guard seconds() >= busyUntil else { print("One at a time. Wait a second."); return }
    let ch = w.count > 1 ? Int(w[1]).flatMap { 1...8 ~= $0 ? UInt8($0 - 1) : nil } : nil
    switch (c, w.count) {
    case ("rec", 1): press(0x24, "REC")
    case ("stop", 1): press(0x22, "STOP")
    case ("arm", 2): guard let n = ch else { print(help); return }; press(n, "arm \(n + 1)")
    case ("pfl", 2): guard let n = ch else { print(help); return }; press(8 + n, "PFL \(n + 1)")
    case ("fader", 3):
        guard let n = w[1] == "m" ? 8 : ch, let v = Int(w[2]), 0...255 ~= v else { print(help); return }
        send([0x90, 0x68 + n, 0x7F], "touch"); send([0xE1, n * 8 + UInt8(v >> 7), UInt8(v & 127)], "fader \(w[1]) to \(v)"); later(80) { send([0x90, 0x68 + n, 0x00], "touch ends") }
    default: print(help); return
    }
    busyUntil = seconds() + 1
}

func finish() -> Never {
    log("note", "The end. What came from the recorder:")
    seen.sorted { $0.key < $1.key }.forEach { log("sum ", "\($0.key): \($0.value) times") }
    highest.sorted { $0.key < $1.key }.forEach { log("sum ", "highest on meter \($0.key): \($0.value)") }
    last.sorted { $0.key < $1.key }.forEach { log("last", $0.value) }
    log("sum ", "80 00 00: \(seen["80"] != nil ? "yes" : "NO"), fader values (92): \(seen["92"] != nil ? "yes" : "NO"), trim or pan (98): \(seen["98"] != nil ? "yes" : "NO")")
    print("\nThe log: \(path)"); exit(0)
}

log("note", "frc8 1, macOS \(ProcessInfo.processInfo.operatingSystemVersionString), greeting \(second ? 2 : 1), commands \(commands ? "ON" : "off")")
print(commands ? help : "Nothing is changed in the recorder. Type note and a text to write in the log, or quit.")
look(); if link == nil { log("note", "Waiting for a port with \"F Series\" in its name. In the recorder: MENU, USB, FRC-8, Connect.") }
let beat = DispatchSource.makeTimerSource(queue: .main); beat.schedule(deadline: .now(), repeating: .milliseconds(250))
beat.setEventHandler {
    guard link != nil else { return }
    if !heard && seconds() - greetedAt >= 2 { greetedAt = seconds(); greetings += 1; send(zoom + [0x00, 0x01, 0xF7], "greeting \(greetings)") }
    send([0xFE], quiet: true); if second && secondDone { send(supply, quiet: true) }
}
beat.resume()
signal(SIGINT, SIG_IGN); let stop = DispatchSource.makeSignalSource(signal: SIGINT, queue: .main); stop.setEventHandler { finish() }; stop.resume()
Thread.detachNewThread { while let l = readLine() { DispatchQueue.main.async { command(l) } }; if isatty(0) != 0 { DispatchQueue.main.async { finish() } } }
RunLoop.main.run()
