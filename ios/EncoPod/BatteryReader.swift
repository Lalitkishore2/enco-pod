import Combine
import CoreBluetooth
import Foundation

/// A system audio route has no public mapping to a Core Bluetooth UUID.
/// Ask for an explicit device selection even if only one result appears.
final class BatteryReader: NSObject, ObservableObject, CBCentralManagerDelegate, CBPeripheralDelegate {
    struct Choice: Identifiable {
        let id: UUID
        let name: String
        let signal: Int?
        var detail: String {
            let tag = String(id.uuidString.suffix(4))
            if let signal = signal { return "\(tag)  ·  \(signal) dBm" }
            return "\(tag)  ·  Connected to iOS"
        }
    }

    @Published private(set) var choices: [Choice] = []
    @Published private(set) var reading: String?
    @Published private(set) var status = "Choose your accessory to read one battery level. Some earbuds only share a level with the system."
    @Published private(set) var busy = false
    @Published private(set) var connecting = false

    private let battery = CBUUID(string: "180F")
    private let level = CBUUID(string: "2A19")
    private var central: CBCentralManager?
    private var seen: [UUID: CBPeripheral] = [:]
    private var selected: CBPeripheral?
    private var timer: Timer?

    static func percent(_ data: Data?) -> Int? {
        guard let data = data, data.count == 1, let byte = data.first, byte <= 100 else { return nil }
        return Int(byte)
    }

    func find() {
        cancel()
        busy = true
        status = "Checking Bluetooth…"
        if let central = central { centralManagerDidUpdateState(central) }
        else {
            central = CBCentralManager(delegate: self, queue: .main,
                                       options: [CBCentralManagerOptionShowPowerAlertKey: false])
        }
    }

    func cancel() {
        finish("Battery check stopped.")
        seen.removeAll()
        choices = []
        reading = nil
    }

    private func finish(_ text: String) {
        timer?.invalidate()
        timer = nil
        busy = false
        connecting = false
        status = text
        let device = selected
        selected = nil
        device?.delegate = nil
        if central?.state == .poweredOn {
            central?.stopScan()
            if let device = device { central?.cancelPeripheralConnection(device) }
        }
    }

    func centralManagerDidUpdateState(_ central: CBCentralManager) {
        if central.state != .poweredOn {
            choices = []
            seen.removeAll()
            reading = nil
        }
        guard busy else { return }
        switch central.state {
        case .poweredOn:
            guard !connecting, !central.isScanning else { return }
            status = "Looking for accessories that share a battery level…"
            for device in central.retrieveConnectedPeripherals(withServices: [battery]) {
                include(device, name: nil, signal: nil)
            }
            central.scanForPeripherals(withServices: [battery], options: nil)
            timer = Timer.scheduledTimer(withTimeInterval: 10, repeats: false) { [weak self] _ in
                guard let self = self else { return }
                self.finish(self.choices.isEmpty
                    ? "No standard battery service found. Try the Batteries widget on your device."
                    : "Select your accessory. The list may include other nearby devices.")
            }
        case .unauthorized: finish("Bluetooth access is off for Enco Pod. Allow it in Settings to check battery.")
        case .poweredOff: finish("Turn on Bluetooth in Settings and try again.")
        case .unsupported: finish("Bluetooth battery checks are unavailable on this device.")
        case .unknown: break
        default: finish("Bluetooth is restarting. Try again shortly.")
        }
    }

    private func include(_ device: CBPeripheral, name: String?, signal: Int?) {
        guard seen[device.identifier] == nil, choices.count < 24 else { return }
        seen[device.identifier] = device
        let title = device.name ?? name ?? ""
        choices.append(Choice(id: device.identifier, name: title.isEmpty ? "Bluetooth accessory" : title,
                              signal: signal))
    }

    func centralManager(_ central: CBCentralManager, didDiscover peripheral: CBPeripheral,
                        advertisementData: [String: Any], rssi RSSI: NSNumber) {
        guard busy, !connecting else { return }
        include(peripheral, name: advertisementData[CBAdvertisementDataLocalNameKey] as? String,
                signal: RSSI.intValue == 127 ? nil : RSSI.intValue)
    }

    func read(_ choice: Choice) {
        guard !connecting, let central = central, central.state == .poweredOn,
              let device = seen[choice.id] else { return }
        timer?.invalidate()
        central.stopScan()
        reading = nil
        selected = device
        device.delegate = self
        busy = true
        connecting = true
        status = "Reading \(choice.name)…"
        timer = Timer.scheduledTimer(withTimeInterval: 12, repeats: false) { [weak self] _ in
            self?.finish("The accessory did not reply. Check its connection and try again.")
        }
        central.connect(device, options: nil)
    }

    func centralManager(_ central: CBCentralManager, didConnect peripheral: CBPeripheral) {
        guard selected === peripheral else { return }
        peripheral.discoverServices([battery])
    }

    func centralManager(_ central: CBCentralManager, didFailToConnect peripheral: CBPeripheral,
                        error: Error?) {
        if selected === peripheral { finish("Couldn’t connect to that accessory.") }
    }

    func centralManager(_ central: CBCentralManager, didDisconnectPeripheral peripheral: CBPeripheral,
                        error: Error?) {
        if selected === peripheral { finish("The accessory disconnected before it sent a level.") }
    }

    func peripheral(_ peripheral: CBPeripheral, didDiscoverServices error: Error?) {
        guard selected === peripheral else { return }
        guard error == nil, let service = peripheral.services?.first(where: { $0.uuid == battery }) else {
            finish("No accessible battery service on this accessory.")
            return
        }
        peripheral.discoverCharacteristics([level], for: service)
    }

    func peripheral(_ peripheral: CBPeripheral, didDiscoverCharacteristicsFor service: CBService,
                    error: Error?) {
        guard selected === peripheral, service.uuid == battery else { return }
        guard error == nil, let field = service.characteristics?.first(where: {
            $0.uuid == level && $0.properties.contains(.read)
        }) else {
            finish("The accessory doesn’t allow a battery reading.")
            return
        }
        peripheral.readValue(for: field)
    }

    func peripheral(_ peripheral: CBPeripheral, didUpdateValueFor characteristic: CBCharacteristic,
                    error: Error?) {
        guard selected === peripheral, characteristic.uuid == level else { return }
        guard error == nil, let value = Self.percent(characteristic.value) else {
            finish("No valid percentage received.")
            return
        }
        reading = "\(value)%"
        let choice = choices.first { $0.id == peripheral.identifier }
        let label = choice?.name ?? "Accessory"
        finish("\(label) · \(peripheral.identifier.uuidString.suffix(4)) · Last reading. The ear or case isn’t identified.")
    }
}
