// A made-up recorder for trying tools/frc8.swift without one. Run: tools/test_frc8.sh
// It answers as others have reported, with everything that makes reading hard: split messages and left-out first bytes. (A clock byte inside a long message cannot be tried: macOS ends the message there.)
import CoreMIDI
import Foundation

setvbuf(stdout, nil, _IOLBF, 0)
let asF4 = CommandLine.arguments.contains("f4")
var client = MIDIClientRef(), source = MIDIEndpointRef(), destination = MIDIEndpointRef()
func out(_ b: [UInt8]) { var l = MIDIPacketList(); let p = MIDIPacketListInit(&l); _ = MIDIPacketListAdd(&l, MemoryLayout<MIDIPacketList>.size, p, 0, b.count, b); MIDIReceived(source, &l) }
MIDIClientCreateWithBlock("fake" as CFString, &client, nil)
MIDISourceCreate(client, "F Series MIDI Interface TEST" as CFString, &source)
var greeted = 0
MIDIDestinationCreateWithBlock(client, "F Series MIDI Interface TEST" as CFString, &destination) { list, _ in
    for p in list.unsafeSequence() {
        let raw = UnsafeRawPointer(p); let b = [UInt8](UnsafeRawBufferPointer(start: raw + 10, count: Int(raw.loadUnaligned(fromByteOffset: 8, as: UInt16.self))))
        if b != [0xFE] { print("GOT " + b.map { String(format: "%02X", $0) }.joined(separator: " ")) } else { print("ALIVE") }
        if b.count == 11, b[0] == 0xF0, b[8] == 0, b[9] == 1 {
            greeted += 1; if greeted < 2 { continue } // the first one is lost
            if asF4 { out([0x80, 0, 0]) }
            out([0x90, 0x00, 0x00, 0x01, 0x7F, 0x26, 0x7F]); out([0xD3, 0x05, 0xD8, 0x0C])
            out([0xF0, 0x52, 0x00, 0x74, 0x00]); out([0x00, 0x00, 0x63, 0x13, 0x3C, 0xF7]); out([0xFE])
        }
        if b == [0x90, 0x24, 0x7F] { out([0x90, 0x29, 0x7F]) }
        if b == [0x91, 0, 0] { out([0x92, 0x02, 0x40]) }
    }
}
RunLoop.main.run(until: Date(timeIntervalSinceNow: 14))
