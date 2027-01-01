import SwiftUI

struct CurveGraph: View {
    let gains: [Double]
    var body: some View {
        Canvas { context, size in
            let w = max(1, size.width - 12)
            let mid = size.height / 2
            var grid = Path()
            for offset: CGFloat in [-0.75, 0, 0.75] {
                let y = mid + mid * offset
                grid.move(to: CGPoint(x: 0, y: y))
                grid.addLine(to: CGPoint(x: size.width, y: y))
            }
            context.stroke(grid, with: .color(.white.opacity(0.12)), lineWidth: 1)
            let points = gains.indices.map { index in
                CGPoint(x: 6 + w * CGFloat(index) / 9, y: mid - CGFloat(gains[index]) * mid / 7)
            }
            guard let first = points.first, let last = points.last else { return }
            var line = Path()
            line.move(to: first)
            for (start, end) in zip(points, points.dropFirst()) {
                let half = (start.x + end.x) * 0.5
                line.addCurve(to: end, control1: CGPoint(x: half, y: start.y), control2: CGPoint(x: half, y: end.y))
            }
            var shade = line
            shade.addLine(to: CGPoint(x: last.x, y: size.height))
            shade.addLine(to: CGPoint(x: first.x, y: size.height))
            shade.closeSubpath()
            context.fill(shade, with: .linearGradient(Gradient(colors: [.white.opacity(0.2), .clear]),
                         startPoint: .zero, endPoint: CGPoint(x: 0, y: size.height)))
            context.stroke(line, with: .color(.white), lineWidth: 2)
            for p in points {
                let dot = Path(ellipseIn: CGRect(x: p.x-3, y: p.y-3, width: 6, height: 6))
                context.fill(dot, with: .color(.white))
            }
        }
        .accessibilityLabel("Equalizer curve")
        .accessibilityValue(zip(SoundLibrary.labels, gains).map { label, gain in
            "\(label) Hz \(Int(gain)) dB"
        }.joined(separator: ", "))
    }
}

struct TuningView: View {
    @EnvironmentObject private var audio: AudioController
    @Binding var sound: SoundLibrary
    @State private var fine = false
    @State private var name = ""
    @State private var toRemove: SoundCurve?
    @State private var transferring = false

    var body: some View {
        PodPage("Sound") {
            VStack(spacing: 14) {
                Panel {
                    Toggle("Player equalizer", isOn: $sound.enabled).font(.headline).tint(.gray)
                    Picker("Compare profiles", selection: $sound.useB) {
                        Text("A").tag(false)
                        Text("B").tag(true)
                    }.pickerStyle(.segmented)
                    Text(sound.current.name).font(.title2.bold())
                    CurveGraph(gains: sound.current.gains).frame(height: 108)
                    HStack {
                        Text("31 Hz"); Spacer(); Text("1 kHz"); Spacer(); Text("16 kHz")
                    }.font(.caption).foregroundColor(.secondary)
                    Hint(sound.enabled ? "Edits apply to this player. Switch A and B to compare two sounds."
                                       : "Playback is flat. Turn the equalizer on to hear edits.")
                    Button { transferring = true } label: {
                        Label("Share or import EQ", systemImage: "qrcode")
                    }.buttonStyle(PodButton())
                    LazyVGrid(columns: [GridItem(.adaptive(minimum: 104))], spacing: 8) {
                        ForEach(SoundLibrary.presets, id: \.name) { preset in
                            Button(preset.name) { sound.apply(preset) }
                                .buttonStyle(PodButton(primary: sound.current == preset))
                                .accessibilityAddTraits(sound.current == preset ? .isSelected : [])
                        }
                    }
                }
                Panel {
                    Text("Compare sound").font(.headline)
                    Hint("One second of soft noise pauses this player. Check your volume first.")
                    HStack {
                        Button("Play flat") { audio.audition(SoundLibrary.presets[0].gains) }
                        Button("Play curve") { audio.audition(sound.current.gains) }
                    }.buttonStyle(PodButton()).disabled(!audio.canPlay || audio.auditioning)
                    if !audio.canPlay { Hint("Connect headphones to try the comparison.") }
                    else if let message = audio.message { Hint(message) }
                }
            }
        } right: {
            VStack(spacing: 14) {
                Panel {
                    Picker("Adjustment", selection: $fine) {
                        Text("Easy").tag(false)
                        Text("Fine tune").tag(true)
                    }.pickerStyle(.segmented)
                    if fine {
                        ForEach(SoundLibrary.labels.indices, id: \.self) { i in
                            adjustment(SoundLibrary.labels[i] + " Hz", i..<(i+1))
                        }
                    } else {
                        adjustment("Bass", 0..<4)
                        adjustment("Voices", 4..<7)
                        adjustment("Treble", 7..<10)
                    }
                    Button("Reset to flat") { sound.apply(SoundLibrary.presets[0]) }
                        .buttonStyle(PodButton())
                }
                profiles
            }
        }
        .sheet(isPresented: $transferring) { ProfileTransfer(sound: $sound) }
        .confirmationDialog("Remove this profile?", isPresented: Binding(
            get: { toRemove != nil }, set: { if !$0 { toRemove = nil } }
        ), titleVisibility: .visible, presenting: toRemove) { curve in
            Button("Remove \(curve.name)", role: .destructive) { sound.remove(curve) }
            Button("Cancel", role: .cancel) {}
        }
    }

    private func adjustment(_ label: String, _ range: Range<Int>) -> some View {
        let gain = sound.average(range)
        return VStack(alignment: .leading, spacing: 0) {
            HStack {
                Text(label).font(.headline)
                Spacer()
                Text("\(gain > 0 ? "+" : "")\(Int(gain)) dB").monospacedDigit().foregroundColor(.secondary)
            }
            Slider(value: Binding(get: { sound.average(range) }, set: { sound.set($0, in: range) }),
                   in: -6...6, step: 1)
                .accessibilityLabel(label)
                .accessibilityValue("\(Int(gain)) decibels")
        }
    }

    private var profiles: some View {
        let cleaned = name.trimmingCharacters(in: .whitespacesAndNewlines)
        let replacing = sound.index(named: cleaned) != nil
        let full = sound.saved.count >= 30 && !replacing
        return Panel {
            Text("My profiles").font(.headline)
            TextField("Profile name", text: $name).submitLabel(.done)
                .padding(13).background(.white.opacity(0.08), in: RoundedRectangle(cornerRadius: 13))
            if full { Hint("Remove a saved profile or enter an existing name to replace it.") }
            else if cleaned.count > 32 { Hint("Use a name of up to 32 characters.") }
            Button(replacing ? "Replace \(cleaned)" : "Save profile") {
                sound.save(cleaned)
                name = ""
            }.buttonStyle(PodButton(primary: true)).disabled(cleaned.isEmpty || cleaned.count > 32 || full)
            ForEach(sound.saved, id: \.name) { saved in
                Divider()
                HStack {
                    Button { sound.apply(saved) } label: {
                        Label(saved.name, systemImage: sound.current == saved ? "checkmark.circle.fill" : "waveform")
                            .frame(maxWidth: .infinity, minHeight: 44, alignment: .leading)
                            .contentShape(Rectangle())
                    }
                    Button { toRemove = saved } label: {
                        Image(systemName: "trash").frame(width: 44, height: 44)
                    }.accessibilityLabel("Remove \(saved.name)")
                }
            }
        }
    }
}
