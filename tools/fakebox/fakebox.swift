// Pretends to be the NFC card box: connects to Toddler Pod on the Y2 over Bluetooth serial (SPP),
// sends one line, prints the reply.
//
//   swiftc -O tools/fakebox/fakebox.swift -o build/fakebox
//   build/fakebox <Y2 Bluetooth address> CARD 04A1B2C3D4E5F6
//   build/fakebox <Y2 Bluetooth address> REMOVED
//   build/fakebox <Y2 Bluetooth address> PING
//
// The Y2's address: adb shell settings get secure bluetooth_address

import Foundation
import IOBluetooth

final class Box: NSObject, IOBluetoothRFCOMMChannelDelegate {
    var buffer = ""
    var done = false

    func rfcommChannelData(_ ch: IOBluetoothRFCOMMChannel!, data ptr: UnsafeMutableRawPointer!, length: Int) {
        buffer += String(decoding: UnsafeRawBufferPointer(start: ptr, count: length), as: UTF8.self)
        if buffer.contains("\n") {
            print("Y2 replied: \(buffer.trimmingCharacters(in: .whitespacesAndNewlines))")
            done = true
        }
    }

    func rfcommChannelClosed(_ ch: IOBluetoothRFCOMMChannel!) {
        if !done { print("Channel closed before a reply") }
        done = true
    }
}

func fail(_ msg: String) -> Never {
    FileHandle.standardError.write((msg + "\n").data(using: .utf8)!)
    exit(1)
}

let args = CommandLine.arguments
guard args.count >= 3 else { fail("usage: fakebox <Y2 address> CARD <uid> | REMOVED | PING") }
let address = args[1]
let message = args[2...].joined(separator: " ") + "\n"

guard let device = IOBluetoothDevice(addressString: address) else { fail("Bad address \(address)") }
print("Looking up Toddler Pod's serial service on \(address)...")

let spp = IOBluetoothSDPUUID(uuid16: 0x1101)!

// Baseband connection first; then refresh the service list (the completion callback never fires
// from a command-line tool, so poll the update time instead).
let conn = device.openConnection()
if conn != kIOReturnSuccess { fail("Can't reach the Y2 (\(String(format: "0x%08x", conn))): is it on, with Bluetooth enabled?") }
let before = device.getLastServicesUpdate()
if device.performSDPQuery(nil) != kIOReturnSuccess { fail("Service lookup failed to start") }
let sdpDeadline = Date().addingTimeInterval(15)
while device.getLastServicesUpdate() == before && Date() < sdpDeadline {
    RunLoop.current.run(mode: .default, before: Date().addingTimeInterval(0.1))
}
for case let r as IOBluetoothSDPServiceRecord in (device.services ?? []) {
    var id: BluetoothRFCOMMChannelID = 0
    let ch = r.getRFCOMMChannelID(&id) == kIOReturnSuccess ? " (RFCOMM \(id))" : ""
    _ = ch
}

var channelID: BluetoothRFCOMMChannelID = 0
var found = false
for case let record as IOBluetoothSDPServiceRecord in (device.services ?? []) {
    let name = record.getServiceName() ?? ""
    var id: BluetoothRFCOMMChannelID = 0
    guard record.getRFCOMMChannelID(&id) == kIOReturnSuccess else { continue }
    if name == "ToddlerPod" { channelID = id; found = true; break }
    if !found, record.matchesUUIDArray([spp]) { channelID = id; found = true }
}
guard found else { fail("No ToddlerPod service on the Y2. Is the app running?") }
print("Found it on RFCOMM channel \(channelID). Connecting...")

let box = Box()
var channel: IOBluetoothRFCOMMChannel?
let open = device.openRFCOMMChannelSync(&channel, withChannelID: channelID, delegate: box)
guard open == kIOReturnSuccess, let ch = channel else { fail("Connect failed (\(String(format: "0x%08x", open)))") }

var bytes = Array(message.utf8)
let w = ch.writeSync(&bytes, length: UInt16(bytes.count))
guard w == kIOReturnSuccess else { fail("Write failed (\(String(format: "0x%08x", w)))") }
print("Sent: \(message.trimmingCharacters(in: .whitespacesAndNewlines))")

let deadline = Date().addingTimeInterval(5)
while !box.done && Date() < deadline {
    RunLoop.current.run(mode: .default, before: Date().addingTimeInterval(0.1))
}
if !box.done { print("No reply within 5 s") }
ch.close()
device.closeConnection()
