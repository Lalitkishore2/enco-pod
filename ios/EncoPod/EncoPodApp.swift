import SwiftUI
import AVKit
import UniformTypeIdentifiers

@main
@MainActor
struct EncoPodApp: App {
    @Environment(\.scenePhase) private var phase
    @StateObject private var audio = AudioController()
    @StateObject private var battery = BatteryReader()
    @State private var sound = SoundLibrary.read(UserDefaults.standard.string(forKey: "sounds.v1") ?? "")
    @State private var page = 0

    var body: some Scene {
        WindowGroup {
            TabView(selection: $page) {
                ListenView(page: $page, sound: $sound)
                    .tabItem { Label("Listen", systemImage: "headphones") }.tag(0)
                TuningView(sound: $sound)
                    .tabItem { Label("Sound", systemImage: "slider.horizontal.3") }.tag(1)
                DevicesView()
                    .tabItem { Label("Devices", systemImage: "antenna.radiowaves.left.and.right") }.tag(2)
            }
            .preferredColorScheme(.dark)
            .tint(.white)
            .environmentObject(audio)
            .environmentObject(battery)
            .onAppear { audio.setEQ(sound.current.gains, enabled: sound.enabled) }
            .onChange(of: sound) { mix in
                UserDefaults.standard.set(mix.encoded, forKey: "sounds.v1")
                audio.setEQ(mix.current.gains, enabled: mix.enabled)
            }
            .onChange(of: phase) { newPhase in
                if newPhase == .active { audio.refreshRoute() }
                if newPhase == .background { battery.cancel() }
            }
        }
    }
}

struct Panel<Content: View>: View {
    private let content: Content
    init(@ViewBuilder _ content: () -> Content) { self.content = content() }
    var body: some View {
        VStack(alignment: .leading, spacing: 15) { content }
            .frame(maxWidth: .infinity, alignment: .leading)
            .padding(18)
            .background(Color(white: 0.118, opacity: 0.93))
            .clipShape(RoundedRectangle(cornerRadius: 23, style: .continuous))
            .overlay(RoundedRectangle(cornerRadius: 23, style: .continuous)
                .stroke(LinearGradient(colors: [.white.opacity(0.21), .white.opacity(0.045)],
                                       startPoint: .topLeading, endPoint: .bottomTrailing), lineWidth: 1))
    }
}

struct PodPage<Left: View, Right: View>: View {
    @Environment(\.sizeCategory) private var type
    let title: String
    private let left: Left
    private let right: Right
    init(_ title: String, @ViewBuilder left: () -> Left, @ViewBuilder right: () -> Right) {
        self.title = title
        self.left = left()
        self.right = right()
    }
    var body: some View {
        GeometryReader { frame in
            ScrollView {
                VStack(alignment: .leading, spacing: 20) {
                    Text(title).font(.largeTitle.bold()).accessibilityAddTraits(.isHeader)
                    if frame.size.width >= 730 && !type.isAccessibilityCategory {
                        HStack(alignment: .top, spacing: 18) {
                            left.frame(maxWidth: .infinity)
                            right.frame(maxWidth: .infinity)
                        }
                    } else {
                        VStack(spacing: 14) { left; right }
                    }
                }
                .padding(.horizontal, frame.size.width > 490 ? 28 : 16)
                .padding(.top, 20).padding(.bottom, 28)
                .frame(maxWidth: 1100)
                .frame(maxWidth: .infinity)
            }
        }
        .background(LinearGradient(colors: [Color(white: 0.17), Color(white: 0.055), .black],
                                   startPoint: .topLeading, endPoint: .bottomTrailing).ignoresSafeArea())
    }
}

struct Hint: View {
    let text: String
    init(_ text: String) { self.text = text }
    var body: some View {
        Text(text).font(.subheadline).foregroundColor(Color(white: 0.76))
            .fixedSize(horizontal: false, vertical: true)
    }
}

struct PodButton: ButtonStyle {
    @Environment(\.isEnabled) private var enabled
    var primary = false
    func makeBody(configuration: Configuration) -> some View {
        configuration.label.font(.headline).multilineTextAlignment(.center)
            .foregroundColor(primary ? .black : .white)
            .padding(.horizontal, 12).padding(.vertical, 12)
            .frame(maxWidth: .infinity, minHeight: 46)
            .background(primary ? Color.white : Color.white.opacity(0.105))
            .clipShape(RoundedRectangle(cornerRadius: 17, style: .continuous))
            .opacity(enabled ? (configuration.isPressed ? 0.65 : 1) : 0.43)
    }
}

private struct RoutePicker: UIViewRepresentable {
    func makeUIView(context: Context) -> AVRoutePickerView {
        let picker = AVRoutePickerView()
        picker.tintColor = .white
        picker.activeTintColor = .white
        picker.prioritizesVideoDevices = false
        return picker
    }
    func updateUIView(_ view: AVRoutePickerView, context: Context) {}
}

private struct OutputRow: View {
    @EnvironmentObject private var audio: AudioController
    var body: some View {
        HStack(spacing: 14) {
            VStack(alignment: .leading, spacing: 4) {
                Text(audio.outputName).font(.title3.bold()).lineLimit(3)
                Hint(audio.outputKind)
            }
            Spacer(minLength: 0)
            RoutePicker().frame(width: 48, height: 48).background(.white.opacity(0.1), in: Circle())
                .accessibilityLabel("Choose audio output")
        }
        if !audio.canPlay {
            Hint("Choose paired earbuds in Control Center or connect wired headphones. You can edit sound while disconnected.")
        }
    }
}

private struct ListenView: View {
    @EnvironmentObject private var audio: AudioController
    @Binding var page: Int
    @Binding var sound: SoundLibrary
    @State private var importing = false

    var body: some View {
        PodPage("Enco Pod") {
            Hint("0.1.6 beta")
            VStack(spacing: 16) {
                Image("Buds").resizable().scaledToFit().saturation(0)
                    .frame(maxWidth: 390, maxHeight: 184).accessibilityHidden(true)
                Panel { OutputRow() }
                Button { page = 1 } label: {
                    Panel {
                        HStack {
                            Image(systemName: "waveform").font(.title2)
                            VStack(alignment: .leading, spacing: 4) {
                                Text(sound.enabled ? sound.current.name : "EQ off").font(.headline)
                                Hint("Sound · Profile \(sound.useB ? "B" : "A")")
                            }
                            Spacer()
                            Image(systemName: "chevron.right").foregroundColor(.secondary)
                        }
                        CurveGraph(gains: sound.current.gains).frame(height: 68)
                    }
                }.buttonStyle(.plain).accessibilityHint("Open the sound editor")
            }
        } right: {
            VStack(spacing: 14) {
                Panel {
                    Text("Player").font(.title2.bold())
                    if let title = audio.title {
                        Text(title).font(.headline).lineLimit(3)
                        TimelineControl()
                        Button { audio.togglePlayback() } label: {
                            Label(audio.playing ? "Pause" : "Play", systemImage: audio.playing ? "pause.fill" : "play.fill")
                        }.buttonStyle(PodButton(primary: true))
                        .disabled(!audio.canPlay || audio.auditioning)
                    }
                    Button { importing = true } label: {
                        Label(audio.title == nil ? "Open audio file" : "Choose another file", systemImage: "folder")
                    }.buttonStyle(PodButton(primary: audio.title == nil))
                    Hint("EQ adjusts audio you open here. Streaming apps keep their own sound settings.")
                    if let message = audio.message { Hint(message) }
                }
                Panel {
                    Label("Sleep timer", systemImage: "moon").font(.headline)
                    if audio.sleepRemaining > 0 {
                        Text(timeLabel(Double(audio.sleepRemaining))).font(.title.bold()).monospacedDigit()
                        Button("Cancel timer") { audio.setSleep(minutes: 0) }.buttonStyle(PodButton())
                    } else {
                        LazyVGrid(columns: [GridItem(.adaptive(minimum: 72))]) {
                            ForEach([15, 30, 60], id: \.self) { minutes in
                                Button("\(minutes) min") { audio.setSleep(minutes: minutes) }
                                    .buttonStyle(PodButton()).disabled(audio.title == nil)
                            }
                        }
                        Hint("Stops this player after the time you choose.")
                    }
                }
            }
        }
        .fileImporter(isPresented: $importing, allowedContentTypes: [.audio]) { result in
            switch result {
            case .success(let url): audio.load(url)
            case .failure: audio.message = "Couldn’t open that audio file. Try another file in Files."
            }
        }
    }
}

private func timeLabel(_ seconds: Double) -> String {
    let total = max(0, Int(seconds.rounded(.down)))
    return String(format: "%d:%02d", total / 60, total % 60)
}

private struct TimelineControl: View {
    @EnvironmentObject private var audio: AudioController
    @State private var pending: Double?
    var body: some View {
        VStack(spacing: 4) {
            Slider(value: Binding(get: { pending ?? min(audio.elapsed, audio.duration) },
                                  set: { pending = $0 }),
                   in: 0...max(0.1, audio.duration)) { editing in
                if !editing, let target = pending {
                    pending = nil
                    audio.seek(to: target)
                }
            }.accessibilityLabel("Playback position").disabled(audio.auditioning)
            HStack { Text(timeLabel(pending ?? audio.elapsed)); Spacer(); Text(timeLabel(audio.duration)) }
                .font(.caption.monospacedDigit()).foregroundColor(.secondary)
        }
    }
}

private struct DevicesView: View {
    @EnvironmentObject private var audio: AudioController
    @EnvironmentObject private var battery: BatteryReader
    @Environment(\.openURL) private var openURL

    var body: some View {
        PodPage("Devices") {
            VStack(spacing: 14) {
                Panel {
                    Text("Audio output").font(.headline)
                    OutputRow()
                    Button("Refresh output") { audio.refreshRoute() }.buttonStyle(PodButton())
                }
                Panel {
                    Text("Pairing & controls").font(.headline)
                    Hint("Pair earbuds in Settings → Bluetooth. Check the output name before listening. Some speakers also use Bluetooth stereo or USB.")
                    Hint("For noise cancellation, gestures and firmware, use the earbud controls or the manufacturer’s app.")
                    Button("App settings") {
                        if let url = URL(string: UIApplication.openSettingsURLString) { openURL(url) }
                    }.buttonStyle(PodButton())
                }
            }
        } right: {
            Panel {
                Label("Accessory battery", systemImage: "battery.75").font(.headline)
                if let reading = battery.reading { Text(reading).font(.largeTitle.bold()).monospacedDigit() }
                Hint(battery.status)
                if battery.busy { ProgressView().tint(.white) }
                if audio.isBluetooth || battery.busy || !battery.choices.isEmpty {
                    Button(battery.busy ? "Stop" : "Check battery") {
                        if battery.busy { battery.cancel() } else { battery.find() }
                    }.buttonStyle(PodButton(primary: !battery.busy))
                    if !battery.choices.isEmpty {
                        Hint("This list can include other accessories. A matching name alone doesn’t confirm your earbuds.")
                        ForEach(battery.choices) { choice in
                            Divider()
                            Button { battery.read(choice) } label: {
                                HStack {
                                    VStack(alignment: .leading) {
                                        Text(choice.name).font(.headline)
                                        Hint(choice.detail)
                                    }
                                    Spacer()
                                    Image(systemName: "chevron.right")
                                }.frame(minHeight: 44).contentShape(Rectangle())
                            }.disabled(battery.connecting)
                        }
                    }
                } else { Hint("Select a Bluetooth audio output first.") }
            }
        }
        .onChange(of: audio.outputName) { _ in battery.cancel() }
        .onDisappear { if battery.busy { battery.cancel() } }
    }
}
