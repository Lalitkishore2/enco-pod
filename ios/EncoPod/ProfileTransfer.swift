import AVFoundation
import CoreImage
import CoreImage.CIFilterBuiltins
import ImageIO
import PhotosUI
import SwiftUI
import UniformTypeIdentifiers
import Vision

enum ProfileCode {
    // Match the Web player's String.trim() on all three clients.
    private static let whitespace = CharacterSet.whitespacesAndNewlines
        .subtracting(CharacterSet(charactersIn: "\u{85}\u{200B}"))
        .union(CharacterSet(charactersIn: "\u{FEFF}"))

    private static func short(_ gains: [Double]) -> String? {
        guard SoundCurve("Shared EQ", gains).valid else { return nil }
        var digits = ""
        var check = 0
        for (i, gain) in gains.enumerated() {
            let value = Int(gain) + 6
            digits += String(value, radix: 13, uppercase: true)
            check += (i + 1) * value
        }
        return "EP1-\(digits)-" + String(check % 13, radix: 13, uppercase: true)
    }

    static func encode(_ curve: SoundCurve) -> String? {
        guard let code = short(curve.gains) else { return nil }
        let name = curve.name
        guard (1...32).contains(name.utf16.count), name == name.trimmingCharacters(in: whitespace),
              !name.unicodeScalars.contains(where: {
                  switch $0.value {
                  case 0...31, 127...159, 0x202A...0x202E, 0x2066...0x2069: return true
                  default: return false
                  }
              }) else { return code }
        let label = Data(name.utf8).base64EncodedString()
            .replacingOccurrences(of: "+", with: "-")
            .replacingOccurrences(of: "/", with: "_")
            .replacingOccurrences(of: "=", with: "")
        return code + "." + label
    }

    static func decode(_ raw: String) -> SoundCurve? {
        guard raw.utf16.count <= 256 else { return nil }
        let code = raw.trimmingCharacters(in: whitespace)
        // A name has at most 32 UTF-16 units, 96 UTF-8 bytes or 128 base64 characters.
        guard (16...145).contains(code.utf8.count), code.utf8.allSatisfy({ $0 < 128 }) else { return nil }
        let fields = code.split(separator: ".", maxSplits: 1, omittingEmptySubsequences: false)
        let gains = fields[0].dropFirst(4).prefix(10).compactMap { Int(String($0), radix: 13) }
            .map { Double($0 - 6) }
        guard let check = short(gains), fields[0] == check else { return nil }
        if fields.count == 1 { return SoundCurve("Shared EQ", gains) }
        var label = fields[1].replacingOccurrences(of: "-", with: "+").replacingOccurrences(of: "_", with: "/")
        label += String(repeating: "=", count: (4 - label.count % 4) % 4)
        guard let data = Data(base64Encoded: label), let name = String(data: data, encoding: .utf8) else { return nil }
        let curve = SoundCurve(name, gains)
        // Round-trip validation rejects noncanonical padding, extra bytes and forbidden names.
        return encode(curve) == code ? curve : nil
    }

    static func image(_ code: String) -> CGImage? {
        let filter = CIFilter.qrCodeGenerator()
        filter.message = Data(code.utf8)
        filter.correctionLevel = "M"
        guard let qr = filter.outputImage else { return nil }
        let margin = CIImage(color: CIColor(red: 1, green: 1, blue: 1)).cropped(to: qr.extent.insetBy(dx: -4, dy: -4))
        let symbol = qr.composited(over: margin).samplingNearest().transformed(by: CGAffineTransform(scaleX: 10, y: 10))
        return CIContext().createCGImage(symbol, from: symbol.extent)
    }

    static func scan(_ image: CGImage) -> SoundCurve? {
        let request = VNDetectBarcodesRequest()
        request.symbologies = [.qr]
        let handler = VNImageRequestHandler(cgImage: image, options: [:])
        do { try handler.perform([request]) } catch { return nil }
        guard let codes = request.results, codes.count == 1,
              let text = codes.first?.payloadStringValue else { return nil }
        return decode(text)
    }

    static func scanPhoto(_ image: CGImage?, result: @escaping (SoundCurve?) -> Void) {
        let curve = image.flatMap(scan)
        DispatchQueue.main.async { result(curve) }
    }
}

struct ProfileTransfer: View {
    @Binding var sound: SoundLibrary
    @Environment(\.dismiss) private var dismiss
    @State private var importing = false
    @State private var code = ""
    @State private var qr: CGImage?
    @State private var copied = false
    @State private var source: ImageSource?
    @State private var reading = false
    @State private var issue: String?
    @State private var preview: SoundCurve?
    @FocusState private var typing: Bool

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 18) {
                HStack {
                    Text("EQ transfer").font(.title.bold())
                    Spacer()
                    Button("Done") { dismiss() }.frame(minHeight: 44)
                }
                Picker("EQ transfer", selection: $importing) {
                    Text("Share").tag(false)
                    Text("Import").tag(true)
                }.pickerStyle(.segmented)
                if importing { receive } else { send }
            }
            .padding(20)
            .frame(maxWidth: 580)
            .frame(maxWidth: .infinity)
        }
        .background(Color.black.ignoresSafeArea())
        .fullScreenCover(item: $source) { selection in
            QRPicker(source: selection, onClose: { picked in
                source = nil
                reading = picked
            }, result: { curve in
                reading = false
                preview = curve
                if curve == nil { issue = "Choose a clear picture with one Enco Pod QR code." }
            }).ignoresSafeArea()
        }
    }

    @ViewBuilder private var send: some View {
        if let value = ProfileCode.encode(sound.current) {
            Panel {
                Text(sound.current.name).font(.title2.bold())
                if let image = qr {
                    Image(decorative: image, scale: 1).interpolation(.none).resizable()
                        .scaledToFit().frame(maxWidth: 300).frame(maxWidth: .infinity)
                }
                Text(String(value.prefix(16))).font(.body.monospaced()).textSelection(.enabled)
                    .frame(maxWidth: .infinity)
                Button(copied ? "Code copied" : "Copy code") {
                    UIPasteboard.general.string = value
                    copied = true
                }.buttonStyle(PodButton(primary: true))
                Hint(value.contains(".") ? "The QR and copied code include the profile name. The short code shares only the ten gains."
                                         : "This name can’t be shared. The code includes only the ten gains.")
                Hint("On your other device, open Import to photograph this QR, choose a screenshot or enter the code.")
            }.onAppear { if qr == nil { qr = ProfileCode.image(value) } }
        } else {
            Hint("Choose a valid ten-band curve to share.")
        }
    }

    private var receive: some View {
        VStack(spacing: 14) {
            Panel {
                Button { open(.photos) } label: { Label("Choose photo", systemImage: "photo") }
                if UIImagePickerController.isSourceTypeAvailable(.camera) {
                    Button { open(.camera) } label: { Label("Photograph QR", systemImage: "camera") }
                }
                Divider()
                TextField("Type or paste EP1-…", text: $code)
                    .keyboardType(.asciiCapable).textInputAutocapitalization(.never).disableAutocorrection(true)
                    .focused($typing).submitLabel(.done).onSubmit { review() }
                    .padding(12).background(.white.opacity(0.08), in: RoundedRectangle(cornerRadius: 12))
                    .onChange(of: code) { _ in preview = nil; issue = nil }
                Button("Preview code") { review() }.disabled(code.isEmpty)
            }
            .buttonStyle(PodButton())
            .disabled(reading)
            if reading { ProgressView("Reading QR…") }
            if let issue = issue { Hint(issue) }
            if let curve = preview {
                Panel {
                    Text(curve.name).font(.title2.bold())
                    CurveGraph(gains: curve.gains).frame(height: 94)
                    Text(curve.gains.map { "\(Int($0))" }.joined(separator: "  ") + " dB")
                        .font(.caption.monospaced())
                    Hint("This replaces \(sound.current.name) in \(sound.useB ? "B" : "A") only. Your saved profiles and earbud settings stay unchanged.")
                    Button("Use in \(sound.useB ? "B" : "A")") {
                        sound.apply(curve)
                        dismiss()
                    }.buttonStyle(PodButton(primary: true))
                }
            }
        }
    }

    private func review() {
        typing = false
        preview = ProfileCode.decode(code)
        issue = preview == nil ? "Check the whole code, including the final check digit." : nil
    }

    private func open(_ choice: ImageSource) {
        typing = false
        code = ""
        preview = nil
        issue = nil
        guard choice == .camera else { source = choice; return }
        AVCaptureDevice.requestAccess(for: .video) { allowed in
            DispatchQueue.main.async {
                if allowed { source = .camera }
                else { issue = "Enable Camera in Settings or choose a screenshot instead." }
            }
        }
    }
}

private enum ImageSource: String, Identifiable {
    case photos, camera
    var id: String { rawValue }
}

private struct QRPicker: UIViewControllerRepresentable {
    let source: ImageSource
    let onClose: (Bool) -> Void
    let result: (SoundCurve?) -> Void

    func makeCoordinator() -> Coordinator { Coordinator(self) }

    func makeUIViewController(context: Context) -> UIViewController {
        if source == .camera {
            let camera = UIImagePickerController()
            camera.sourceType = .camera
            camera.delegate = context.coordinator
            return camera
        }
        var options = PHPickerConfiguration()
        options.filter = .images
        options.selectionLimit = 1
        let picker = PHPickerViewController(configuration: options)
        picker.delegate = context.coordinator
        return picker
    }

    func updateUIViewController(_ controller: UIViewController, context: Context) {}

    final class Coordinator: NSObject, PHPickerViewControllerDelegate, UIImagePickerControllerDelegate, UINavigationControllerDelegate {
        let picker: QRPicker
        init(_ picker: QRPicker) { self.picker = picker }

        func imagePickerControllerDidCancel(_ controller: UIImagePickerController) { picker.onClose(false) }

        func imagePickerController(_ controller: UIImagePickerController,
                                   didFinishPickingMediaWithInfo info: [UIImagePickerController.InfoKey: Any]) {
            let image = (info[.originalImage] as? UIImage)?.cgImage
            picker.onClose(true)
            DispatchQueue.global(qos: .userInitiated).async { [result = picker.result] in
                ProfileCode.scanPhoto(image, result: result)
            }
        }

        func picker(_ controller: PHPickerViewController, didFinishPicking results: [PHPickerResult]) {
            guard let provider = results.first?.itemProvider else { picker.onClose(false); return }
            picker.onClose(true)
            let type = provider.registeredTypeIdentifiers.first { UTType($0)?.conforms(to: .image) == true }
            provider.loadFileRepresentation(forTypeIdentifier: type ?? UTType.image.identifier) { [result = picker.result] url, _ in
                guard let url = url, let input = CGImageSourceCreateWithURL(url as CFURL, nil) else {
                    ProfileCode.scanPhoto(nil, result: result)
                    return
                }
                let options: [CFString: Any] = [kCGImageSourceCreateThumbnailFromImageAlways: true,
                                               kCGImageSourceCreateThumbnailWithTransform: true,
                                               kCGImageSourceThumbnailMaxPixelSize: 2048]
                let image = CGImageSourceCreateThumbnailAtIndex(input, 0, options as CFDictionary)
                ProfileCode.scanPhoto(image, result: result)
            }
        }
    }
}
