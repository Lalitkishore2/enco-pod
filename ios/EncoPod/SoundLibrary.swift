import Foundation

struct SoundCurve: Codable, Equatable {
    let name: String
    let gains: [Double]

    init(_ name: String, _ gains: [Double]) {
        self.name = name
        self.gains = gains
    }

    var valid: Bool {
        (1...32).contains(name.count) && gains.count == 10 &&
            gains.allSatisfy { $0.isFinite && $0.rounded() == $0 && (-6.0...6.0).contains($0) }
    }
}

struct SoundLibrary: Codable, Equatable {
    static let labels = ["31", "63", "125", "250", "500", "1k", "2k", "4k", "8k", "16k"]
    static let presets = [
        SoundCurve("Flat", [0,0,0,0,0,0,0,0,0,0]),
        SoundCurve("Voices", [-2,-2,-1,0,1,3,4,2,0,-1]),
        SoundCurve("Warm", [2,3,3,2,0,0,-1,-1,-2,-2]),
        SoundCurve("Bright", [-1,-1,0,0,0,1,1,2,3,2]),
        SoundCurve("Deep bass", [4,4,3,2,1,0,0,-1,0,1]),
        SoundCurve("Cinema", [3,3,2,1,0,-1,1,2,1,2]),
        SoundCurve("Dialogue", [-4,-3,-2,-1,0,2,3,2,0,-1]),
        SoundCurve("Dynamic", [3,3,2,0,-1,-1,0,2,2,2]),
        SoundCurve("Soft", [0,1,1,1,0,0,-1,-2,-3,-3]),
        SoundCurve("Acoustic", [-1,0,1,1,0,1,2,1,1,0])
    ]

    var a = SoundLibrary.presets[0]
    var b = SoundLibrary.presets[4]
    var useB = false
    var enabled = true
    private(set) var saved: [SoundCurve] = []
    var current: SoundCurve { useB ? b : a }

    mutating func apply(_ curve: SoundCurve) {
        guard curve.valid else { return }
        if useB { b = curve } else { a = curve }
    }

    func average(_ bands: Range<Int>) -> Double {
        floor(bands.reduce(0.0) { $0 + current.gains[$1] } / Double(bands.count) + 0.5)
    }

    mutating func set(_ value: Double, in bands: Range<Int>) {
        guard value.isFinite, bands.lowerBound >= 0, bands.upperBound <= 10, !bands.isEmpty else { return }
        // The Android and web editors use the same rounded mean and redistribute clipped gain.
        let target = min(6, max(-6, value.rounded()))
        let delta = target - average(bands)
        guard delta != 0 else { return }
        var next = current.gains
        for i in bands { next[i] = min(6, max(-6, next[i] + delta)) }
        var remainder = target * Double(bands.count) - next[bands].reduce(0, +)
        let step = remainder > 0 ? 1.0 : -1.0
        while remainder != 0 {
            for i in bands where remainder != 0 && abs(next[i] + step) <= 6 {
                next[i] += step
                remainder -= step
            }
        }
        apply(SoundCurve("Custom", next))
    }

    func index(named name: String) -> Int? {
        saved.firstIndex { $0.name.caseInsensitiveCompare(name) == .orderedSame }
    }

    mutating func save(_ input: String) {
        let name = input.trimmingCharacters(in: .whitespacesAndNewlines)
        let curve = SoundCurve(name, current.gains)
        guard curve.valid else { return }
        if let i = index(named: name) { saved[i] = curve }
        else if saved.count < 30 { saved.append(curve) }
        else { return }
        apply(curve)
    }

    mutating func remove(_ curve: SoundCurve) {
        saved.removeAll { $0.name == curve.name }
    }

    var encoded: String {
        guard let data = try? JSONEncoder().encode(self) else { return "" }
        return String(decoding: data, as: UTF8.self)
    }

    static func read(_ raw: String) -> Self {
        guard let value = try? JSONDecoder().decode(Self.self, from: Data(raw.utf8)),
              value.a.valid, value.b.valid, value.saved.count <= 30,
              value.saved.allSatisfy(\.valid),
              Set(value.saved.map { $0.name.lowercased() }).count == value.saved.count
        else { return Self() }
        return value
    }
}
