import XCTest
import AVFAudio
@testable import EncoPod

final class EncoPodTests: XCTestCase {
    func testAudioRoutePolicy() {
        for port: AVAudioSession.Port in [.bluetoothA2DP, .bluetoothLE, .bluetoothHFP, .headphones, .usbAudio] {
            XCTAssertTrue(AudioPolicy.accepts(port))
        }
        for port: AVAudioSession.Port in [.builtInSpeaker, .builtInReceiver, .airPlay, .carAudio, .HDMI] {
            XCTAssertFalse(AudioPolicy.accepts(port))
        }
    }

    func testDriverInputIsFiniteAndHeadroomBounded() {
        XCTAssertEqual(AudioPolicy.curve([99, -7, .nan, .infinity, 4]), [6, -6, 0, 0, 4, 0, 0, 0, 0, 0])
        XCTAssertEqual(AudioPolicy.curve(Array(repeating: 3, count: 11)).count, 10)
    }

    func testDraftSlotsAndIndependentToneRanges() {
        var mix = SoundLibrary()
        mix.apply(SoundLibrary.presets[5])
        XCTAssertEqual(mix.current.name, "Cinema")
        mix.useB = true
        mix.set(12, in: 0..<4)
        XCTAssertEqual(Array(mix.current.gains.prefix(4)), [6, 6, 6, 6])
        XCTAssertEqual(mix.current.gains.last, 0)
        mix.useB = false
        XCTAssertEqual(mix.current.gains, [3,3,2,1,0,-1,1,2,1,2])
    }

    func testGroupedGainKeepsBandDetailAndOtherRanges() {
        var sound = SoundLibrary()
        sound.apply(SoundLibrary.presets[5])
        sound.set(3, in: 0..<4)
        XCTAssertEqual(Array(sound.current.gains.prefix(4)), [3,4,3,2])
        for preset in SoundLibrary.presets {
            for range in [0..<4, 4..<7, 7..<10] {
                for value in -6...6 {
                    sound.apply(preset)
                    sound.set(Double(value), in: range)
                    XCTAssertEqual(sound.average(range), Double(value))
                    for index in 0..<10 where !range.contains(index) {
                        XCTAssertEqual(sound.current.gains[index], preset.gains[index])
                    }
                }
            }
        }
    }

    func testSavedProfileRoundTripAndBadInput() {
        var mix = SoundLibrary()
        mix.apply(SoundLibrary.presets[3])
        mix.save("  Commute  ")
        mix.set(-5, in: 7..<10)
        mix.save("commute")
        let copy = SoundLibrary.read(mix.encoded)
        XCTAssertEqual(copy.saved.count, 1)
        XCTAssertEqual(copy.saved.first?.gains.last, -5)
        XCTAssertEqual(SoundLibrary.read("no-json").current.gains, Array(repeating: 0, count: 10))
        XCTAssertTrue(SoundLibrary.read(#"{"a":{"name":"bad","gains":[]}}"#).saved.isEmpty)
    }

    func testSharedProfilesUseTheSameCodesAsAndroidAndWeb() throws {
        XCTAssertEqual(ProfileCode.encode(SoundLibrary.presets[0]), "EP1-6666666666-5.RmxhdA")
        XCTAssertEqual(ProfileCode.encode(SoundLibrary.presets[5]), "EP1-9987657878-5.Q2luZW1h")
        XCTAssertEqual(ProfileCode.decode(" \nEP1-9987657878-5\t"), SoundCurve("Shared EQ", SoundLibrary.presets[5].gains))
        let gains: [Double] = [-6, -5, -1, 0, 3, 4, 5, 6, -6, 6]
        let custom = SoundCurve("🎧 आवाज़", gains)
        for curve in SoundLibrary.presets + [custom, SoundCurve(String(repeating: "🎧", count: 16), gains),
                                            SoundCurve(String(repeating: "優", count: 32), gains)] {
            let code = try XCTUnwrap(ProfileCode.encode(curve))
            XCTAssertEqual(ProfileCode.decode(code), curve)
        }
        XCTAssertNil(ProfileCode.encode(SoundCurve("Bad", [.nan])))
        XCTAssertEqual(ProfileCode.encode(SoundCurve("Bad\nname", SoundLibrary.presets[0].gains)), "EP1-6666666666-5")
    }

    func testShareRejectsMalformedOrMisleadingData() {
        let base = "EP1-6666666666-5"
        XCTAssertNotNil(ProfileCode.decode("\u{FEFF}" + base + String(repeating: " ", count: 239)))
        XCTAssertNil(ProfileCode.decode(base + String(repeating: " ", count: 241)))
        XCTAssertNil(ProfileCode.decode("\u{85}" + base))
        XCTAssertNil(ProfileCode.decode("\u{1C}" + base))
        for invalid in ["", "https://example.org/" + base, "EP2-6666666666-5", "EP1-6666666666-6",
                        "EP1-666666666-5", "EP1-D666666666-5", base + "!", base + ".",
                        base + ".RmxhdA==", base + ".RmxhdB", base + "._w", base + ".7aCA", base + ".a.b"] {
            XCTAssertNil(ProfileCode.decode(invalid), invalid)
        }
        for name in [" ", " audio", "audio ", "\u{FEFF}audio", "a\u{0}b", "a\u{85}b", "a\u{202E}b", "a\u{2066}b",
                     String(repeating: "🎧", count: 17)] {
            let payload = Data(name.utf8).base64EncodedString().replacingOccurrences(of: "+", with: "-")
                .replacingOccurrences(of: "/", with: "_").replacingOccurrences(of: "=", with: "")
            XCTAssertNil(ProfileCode.decode(base + "." + payload))
        }
    }

    func testQRPreviewChangesOnlyTheConfirmedSlot() throws {
        var library = SoundLibrary()
        library.save("My profile")
        library.enabled = false
        library.useB = true
        let before = library
        let image = try XCTUnwrap(ProfileCode.image("EP1-9987657878-5.Q2luZW1h"))
        let preview = try XCTUnwrap(ProfileCode.scan(image))
        XCTAssertEqual(preview, SoundLibrary.presets[5])
        XCTAssertEqual(library, before)
        library.apply(preview)
        XCTAssertEqual(library.saved, before.saved)
        XCTAssertEqual(library.a, before.a)
        XCTAssertEqual(library.b, preview)
        XCTAssertFalse(library.enabled)
    }

    func testBatteryPercentRejectsUnsupportedValues() {
        XCTAssertNil(BatteryReader.percent(Data()))
        XCTAssertNil(BatteryReader.percent(Data([0, 1])))
        XCTAssertNil(BatteryReader.percent(Data([255])))
        XCTAssertEqual(BatteryReader.percent(Data([0])), 0)
        XCTAssertEqual(BatteryReader.percent(Data([100])), 100)
    }
}
