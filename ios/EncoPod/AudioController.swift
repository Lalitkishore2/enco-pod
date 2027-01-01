import AVFoundation
import Combine
import Foundation

enum AudioPolicy {
    static let centers: [Float] = [31, 63, 125, 250, 500, 1_000, 2_000, 4_000, 8_000, 16_000]

    static func isBluetooth(_ port: AVAudioSession.Port) -> Bool {
        port == .bluetoothA2DP || port == .bluetoothHFP || port == .bluetoothLE
    }

    static func accepts(_ port: AVAudioSession.Port) -> Bool {
        isBluetooth(port) || port == .headphones || port == .usbAudio
    }

    static func curve(_ values: [Double]) -> [Float] {
        centers.indices.map { i in
            guard values.indices.contains(i), values[i].isFinite else { return 0 }
            return Float(min(6, max(-6, values[i])))
        }
    }
}

/// Only the local file or test sound passes through this app's audio engine.
@MainActor
final class AudioController: ObservableObject {
    @Published private(set) var outputName = "No output"
    @Published private(set) var outputKind = "Disconnected"
    @Published private(set) var isBluetooth = false
    @Published private(set) var canPlay = false
    @Published private(set) var title: String?
    @Published private(set) var playing = false
    @Published private(set) var elapsed = 0.0
    @Published private(set) var duration = 0.0
    @Published private(set) var sleepRemaining = 0
    @Published private(set) var auditioning = false
    @Published var message: String?

    private let session = AVAudioSession.sharedInstance()
    private var observers = Set<AnyCancellable>()
    private var clock: AnyCancellable?
    private var deadline: Date?
    private var routeID: String?
    private var track: LocalTrack?
    private var importID = UUID()
    private var active: Playback?
    private var gains = AudioPolicy.curve([])
    private var enabled = false

    init() {
        let center = NotificationCenter.default
        center.publisher(for: AVAudioSession.routeChangeNotification)
            .receive(on: DispatchQueue.main)
            .sink { [weak self] _ in self?.refreshRoute() }
            .store(in: &observers)
        center.publisher(for: AVAudioSession.interruptionNotification)
            .receive(on: DispatchQueue.main)
            .sink { [weak self] event in
                let raw = event.userInfo?[AVAudioSessionInterruptionTypeKey] as? UInt
                if raw == AVAudioSession.InterruptionType.began.rawValue {
                    self?.interrupted()
                }
            }
            .store(in: &observers)
        center.publisher(for: AVAudioSession.mediaServicesWereResetNotification)
            .receive(on: DispatchQueue.main)
            .sink { [weak self] _ in
                self?.interrupted()
                self?.refreshRoute()
            }
            .store(in: &observers)
        refreshRoute()
    }

    func refreshRoute() {
        let outputs = session.currentRoute.outputs
        let output = outputs.count == 1 ? outputs.first : nil
        let allowed = output.map { AudioPolicy.accepts($0.portType) } ?? false
        if active != nil, !allowed || routeID != output?.uid {
            stop()
            message = "Output changed. Check your headphones before playing again."
        }
        routeID = output?.uid
        canPlay = allowed
        isBluetooth = output.map { AudioPolicy.isBluetooth($0.portType) } ?? false
        guard let output = output else {
            outputName = outputs.isEmpty ? "No output" : "Multiple outputs"
            outputKind = "Choose one audio output"
            return
        }
        outputName = output.portName
        switch output.portType {
        case .bluetoothA2DP: outputKind = "Bluetooth stereo"
        case .bluetoothLE: outputKind = "Bluetooth LE"
        case .bluetoothHFP: outputKind = "Bluetooth hands-free"
        case .headphones: outputKind = "Wired headphones"
        case .usbAudio: outputKind = "USB audio"
        case .builtInSpeaker: outputKind = "Built-in speaker"
        case .builtInReceiver: outputKind = "Receiver"
        case .airPlay: outputKind = "AirPlay"
        default: outputKind = "Other output"
        }
    }

    func load(_ url: URL) {
        let request = UUID()
        importID = request
        stop()
        message = "Opening audio…"
        // A Files provider may have to download the selection first.
        Task { [weak self] in
            do {
                let item = try await Task.detached(priority: .userInitiated) {
                    try LocalTrack(copying: url)
                }.value
                guard let self = self, self.importID == request else { return }
                self.stop()
                self.track = item
                self.duration = item.duration
                self.title = url.deletingPathExtension().lastPathComponent
                self.elapsed = 0
                self.message = nil
            } catch {
                guard self?.importID == request else { return }
                self?.message = "Couldn’t open this file. Try a downloaded mono or stereo audio file."
            }
        }
    }

    func setEQ(_ gains: [Double], enabled: Bool) {
        self.gains = AudioPolicy.curve(gains)
        self.enabled = enabled
        if playing { active?.apply(self.gains, enabled: enabled) }
    }

    func setSleep(minutes: Int) {
        sleepRemaining = min(24 * 60, max(0, minutes)) * 60
        deadline = sleepRemaining == 0 ? nil : Date().addingTimeInterval(Double(sleepRemaining))
        updateClock()
    }

    func togglePlayback() {
        if active != nil {
            stop()
        } else if track != nil {
            if elapsed >= duration { elapsed = 0 }
            start()
        } else {
            message = "Open an audio file first."
        }
    }

    func seek(to seconds: Double) {
        guard track != nil, seconds.isFinite else { return }
        let resume = playing
        if resume { stop() }
        elapsed = min(duration, max(0, seconds))
        if resume && elapsed < duration { start() }
    }

    func audition(_ gains: [Double]) {
        stop()
        start(sample: AudioPolicy.curve(gains))
    }

    private func start(sample: [Float]? = nil) {
        refreshRoute()
        guard canPlay, let expected = routeID else {
            message = "Select your headphones in Control Center first."
            return
        }
        do {
            // Activate only for an explicit play action. Never request microphone access.
            try session.setCategory(.playback, mode: .default)
            try session.setActive(true)
            let source: Source
            if let sample = sample {
                source = .comparison(try Self.noise(), sample)
            } else if let track = track {
                source = .file(try AVAudioFile(forReading: track.url), elapsed)
            } else {
                throw AudioFailure.noAudio
            }
            let playback = try Playback(source: source)
            active = playback
            if sample == nil { playback.apply(gains, enabled: enabled) }
            let id = playback.id
            let complete: @Sendable (AVAudioPlayerNodeCompletionCallbackType) -> Void = { [weak self] _ in
                // Never stop the node on its completion callback thread.
                Task { @MainActor [weak self] in
                    guard let self = self, self.active?.id == id else { return }
                    let ended = self.playing && self.active?.engine.isRunning == true
                    self.stop()
                    if ended { self.elapsed = self.duration }
                }
            }
            switch source {
            case let .file(file, _):
                let index = min(file.length - 1, AVAudioFramePosition(elapsed * file.processingFormat.sampleRate))
                playback.node.scheduleSegment(file, startingFrame: index,
                    frameCount: AVAudioFrameCount(file.length - index), at: nil,
                    completionCallbackType: .dataPlayedBack, completionHandler: complete)
            case let .comparison(buffer, curve):
                playback.apply(curve, enabled: true)
                playback.node.scheduleBuffer(buffer, at: nil, options: [],
                    completionCallbackType: .dataPlayedBack, completionHandler: complete)
            }
            // A category change can select a different device, even after an earlier route check.
            guard matches(expected), playback.engine.isRunning else { throw AudioFailure.noAudio }
            playback.node.play()
            playing = sample == nil
            auditioning = sample != nil
            message = nil
            updateClock()
        } catch {
            if active != nil {
                stop()
            } else {
                try? session.setActive(false, options: .notifyOthersOnDeactivation)
            }
            refreshRoute()
            message = "Playback unavailable. Check your output and finish any calls, then try again."
        }
    }

    private func matches(_ expected: String) -> Bool {
        let outputs = session.currentRoute.outputs
        return outputs.count == 1 && outputs[0].uid == expected && AudioPolicy.accepts(outputs[0].portType)
    }

    private func interrupted() {
        guard active != nil else { return }
        stop()
        message = "Playback interrupted. Tap Play to resume."
    }

    private func stop() {
        guard let playback = active else { return }
        if playing { updatePosition(playback) }
        active = nil
        playback.finish()
        playing = false
        auditioning = false
        updateClock()
    }

    private func updatePosition(_ playback: Playback) {
        guard case let .file(_, offset) = playback.source,
              let render = playback.node.lastRenderTime,
              let time = playback.node.playerTime(forNodeTime: render),
              time.sampleRate > 0 else { return }
        elapsed = min(duration, offset + max(0, Double(time.sampleTime) / time.sampleRate))
    }

    private func updateClock() {
        guard active != nil || deadline != nil else {
            clock = nil
            return
        }
        guard clock == nil else { return }
        clock = Timer.publish(every: 0.25, tolerance: 0.04, on: .main, in: .common)
            .autoconnect().sink { [weak self] now in self?.tick(now) }
    }

    private func tick(_ now: Date) {
        if let deadline = deadline {
            let remaining = max(0, Int(ceil(deadline.timeIntervalSince(now))))
            if remaining != sleepRemaining { sleepRemaining = remaining }
            if remaining == 0 {
                self.deadline = nil
                stop()
                updateClock()
                message = "Sleep timer finished."
                return
            }
        }
        guard let playback = active else { return }
        guard let id = routeID, matches(id), playback.engine.isRunning else {
            interrupted()
            refreshRoute()
            return
        }
        if playing { updatePosition(playback) }
    }

    /// Deterministic pink noise with 20 ms fades. Both comparisons use identical samples.
    private static func noise() throws -> AVAudioPCMBuffer {
        let frames = 48_000
        guard let format = AVAudioFormat(standardFormatWithSampleRate: Double(frames), channels: 1),
              let buffer = AVAudioPCMBuffer(pcmFormat: format, frameCapacity: AVAudioFrameCount(frames)),
              let samples = buffer.floatChannelData?[0] else { throw AudioFailure.noAudio }
        buffer.frameLength = buffer.frameCapacity
        var state: UInt32 = 42
        var rows = [Float](repeating: 0, count: 14)
        var sum: Float = 0
        for i in 0..<frames {
            state = 1_664_525 &* state &+ 1_013_904_223
            let row = (i + 1).trailingZeroBitCount % rows.count
            let value = Float(state >> 8) / 8_388_608 - 1
            sum += value - rows[row]
            rows[row] = value
            let fade = Float(min(i, frames - 1 - i, 960)) / 960
            samples[i] = 0.003 * sum * fade
        }
        return buffer
    }
}

private enum AudioFailure: Error { case noAudio }

private enum Source {
    case file(AVAudioFile, Double)
    case comparison(AVAudioPCMBuffer, [Float])
}

/// Each explicit start gets a new graph. An interrupted graph is never restarted on a new route.
private final class Playback {
    let id = UUID()
    let engine = AVAudioEngine()
    let node = AVAudioPlayerNode()
    let source: Source
    private var started = false
    private let eq = AVAudioUnitEQ(numberOfBands: AudioPolicy.centers.count)

    init(source: Source) throws {
        self.source = source
        let format: AVAudioFormat
        switch source {
        case let .file(file, _): format = file.processingFormat
        case let .comparison(buffer, _): format = buffer.format
        }
        let output = engine.outputNode.inputFormat(forBus: 0)
        guard output.sampleRate > 0, output.channelCount > 0 else { throw AudioFailure.noAudio }
        engine.attach(node)
        engine.attach(eq)
        engine.connect(node, to: eq, format: format)
        engine.connect(eq, to: engine.mainMixerNode, format: format)
        for (band, hz) in zip(eq.bands, AudioPolicy.centers) {
            band.filterType = .parametric
            band.frequency = min(hz, Float(format.sampleRate * 0.49))
            band.bandwidth = 1
        }
        engine.prepare()
        try engine.start()
        started = true
    }

    func apply(_ gains: [Float], enabled: Bool) {
        // Leave room for adjacent boosting bands. Keep the comparison level constant.
        let headroom: Float
        switch source {
        case .comparison: headroom = 9
        case .file: headroom = enabled ? 1.5 * max(0, gains.max() ?? 0) : 0
        }
        eq.globalGain = -headroom
        for (index, band) in eq.bands.enumerated() {
            band.gain = gains[index]
            band.bypass = !enabled || gains[index] == 0 || band.frequency < AudioPolicy.centers[index]
        }
    }

    func finish() {
        guard started else { return }
        started = false
        node.stop()
        engine.stop()
        try? AVAudioSession.sharedInstance().setActive(false, options: .notifyOthersOnDeactivation)
    }

    deinit { finish() }
}

/// Stream from a private temporary copy. Release Files access before playback begins.
private final class LocalTrack: Sendable {
    let url: URL
    let duration: Double

    init(copying original: URL) throws {
        guard original.isFileURL else { throw AudioFailure.noAudio }
        let access = original.startAccessingSecurityScopedResource()
        defer { if access { original.stopAccessingSecurityScopedResource() } }
        let target = FileManager.default.temporaryDirectory
            .appendingPathComponent(UUID().uuidString)
            .appendingPathExtension(original.pathExtension)
        do {
            var error: NSError?
            var copyError: Error?
            let coordinator = NSFileCoordinator(filePresenter: nil)
            coordinator.coordinate(readingItemAt: original, options: [], error: &error) { local in
                do {
                    guard try local.resourceValues(forKeys: [.isRegularFileKey]).isRegularFile == true else {
                        throw AudioFailure.noAudio
                    }
                    try FileManager.default.copyItem(at: local, to: target)
                } catch { copyError = error }
            }
            if let error = error { throw error }
            if let copyError = copyError { throw copyError }
            let file = try AVAudioFile(forReading: target)
            let format = file.processingFormat
            guard file.length > 0, file.length <= Int64(UInt32.max),
                  (1...2).contains(format.channelCount), (8_000...192_000).contains(format.sampleRate) else {
                throw AudioFailure.noAudio
            }
            url = target
            duration = Double(file.length) / format.sampleRate
        } catch {
            try? FileManager.default.removeItem(at: target)
            throw error
        }
    }

    deinit { try? FileManager.default.removeItem(at: url) }
}
