import AVFoundation
import SwiftUI
import Vision

struct ScannedCode: Equatable, Sendable {
    var text: String
    var format: CodeFormat
}

/// Fotocamera a tutto schermo con i comandi in vetro.
struct ScannerView: View {
    @Environment(\.dismiss) private var dismiss
    @Environment(\.openURL) private var openURL
    let found: (ScannedCode) -> Void
    @State private var access: Bool?
    @State private var torch = false

    private let camera = AVCaptureDevice.default(for: .video)

    var body: some View {
        ZStack {
            Color.black.ignoresSafeArea()
            if camera == nil {
                notice("Fotocamera non disponibile", "Scrivi il numero a mano o leggilo da una foto.")
            } else if access == true {
                CameraPreview(torch: torch) { code in
                    UINotificationFeedbackGenerator().notificationOccurred(.success)
                    found(code)
                    dismiss()
                }
                .ignoresSafeArea()
                RoundedRectangle(cornerRadius: 28, style: .continuous)
                    .stroke(.white.opacity(0.9), lineWidth: 3)
                    .frame(maxWidth: 320).frame(height: 210).padding(24)
                    .accessibilityHidden(true)
            } else if access == false {
                VStack {
                    notice("Serve la fotocamera", "Consenti l'accesso nelle Impostazioni, oppure scrivi il numero a mano.")
                    Button("Apri Impostazioni") { openURL(URL(string: UIApplication.openSettingsURLString)!) }.glassButton()
                }
            }
        }
        .safeAreaInset(edge: .bottom) {
            HStack {
                Button("Scrivi a mano", systemImage: "keyboard") { dismiss() }.glassButton()
                if camera?.hasTorch == true, access == true {
                    Button("Torcia", systemImage: torch ? "flashlight.on.fill" : "flashlight.off.fill") { torch.toggle() }.glassButton()
                }
            }
            .controlSize(.large)
            .padding()
        }
        .environment(\.colorScheme, .dark)
        .task { if camera != nil { access = await AVCaptureDevice.requestAccess(for: .video) } }
    }

    private func notice(_ title: String, _ text: String) -> some View {
        ContentUnavailableView(title, systemImage: "camera", description: Text(text))
    }
}

private struct CameraPreview: UIViewControllerRepresentable {
    let torch: Bool
    let found: (ScannedCode) -> Void

    func makeUIViewController(context: Context) -> CameraController { CameraController(found: found) }
    func updateUIViewController(_ controller: CameraController, context: Context) { controller.setTorch(torch) }
}

private final class CameraController: UIViewController, AVCaptureMetadataOutputObjectsDelegate {
    private let session = AVCaptureSession()
    private let queue = DispatchQueue(label: "fotocamera")
    private let found: (ScannedCode) -> Void
    private lazy var preview = AVCaptureVideoPreviewLayer(session: session)
    private var device: AVCaptureDevice?
    private var last: ScannedCode?
    private var finished = false

    init(found: @escaping (ScannedCode) -> Void) {
        self.found = found
        super.init(nibName: nil, bundle: nil)
    }

    required init?(coder: NSCoder) { fatalError("non usato") }

    override func viewDidLoad() {
        super.viewDidLoad()
        preview.videoGravity = .resizeAspectFill
        view.layer.addSublayer(preview)
        // La fotocamera "virtuale" passa da sola all'obiettivo che mette a fuoco da vicino.
        device = AVCaptureDevice.default(.builtInTripleCamera, for: .video, position: .back)
            ?? AVCaptureDevice.default(.builtInDualWideCamera, for: .video, position: .back)
            ?? AVCaptureDevice.default(for: .video)
        guard let device, let input = try? AVCaptureDeviceInput(device: device), session.canAddInput(input) else { return }
        session.addInput(input)
        let output = AVCaptureMetadataOutput()
        guard session.canAddOutput(output) else { return }
        session.addOutput(output)
        output.setMetadataObjectsDelegate(self, queue: .main)
        output.metadataObjectTypes = output.availableMetadataObjectTypes.filter { Self.formats[$0] != nil }
        if let wide = device.virtualDeviceSwitchOverVideoZoomFactors.first, (try? device.lockForConfiguration()) != nil {
            device.videoZoomFactor = CGFloat(truncating: wide)
            device.unlockForConfiguration()
        }
        queue.async { [session] in session.startRunning() }
    }

    override func viewDidLayoutSubviews() {
        super.viewDidLayoutSubviews()
        preview.frame = view.bounds
    }

    override func viewWillDisappear(_ animated: Bool) {
        super.viewWillDisappear(animated)
        queue.async { [session] in session.stopRunning() }
    }

    func setTorch(_ on: Bool) {
        guard let device, device.hasTorch, (device.torchMode == .on) != on, (try? device.lockForConfiguration()) != nil else { return }
        device.torchMode = on ? .on : .off
        device.unlockForConfiguration()
    }

    func metadataOutput(_ output: AVCaptureMetadataOutput, didOutput objects: [AVMetadataObject], from connection: AVCaptureConnection) {
        guard !finished, let object = objects.first as? AVMetadataMachineReadableCodeObject,
              let format = Self.formats[object.type], let text = object.stringValue, !text.isEmpty else { return }
        let code = ScannedCode(text: text, format: format)
        // Due letture uguali di fila, contro le letture sbagliate dei codici senza cifra di controllo.
        guard code == last else { last = code; return }
        finished = true
        found(code)
    }

    /// Una UPC-A arriva come EAN-13 con lo `0` davanti, come nell'app Android.
    private static let formats: [AVMetadataObject.ObjectType: CodeFormat] = [
        .ean13: .EAN_13, .ean8: .EAN_8, .upce: .UPC_E, .code128: .CODE_128, .code39: .CODE_39, .code93: .CODE_93,
        .codabar: .CODABAR, .interleaved2of5: .ITF, .itf14: .ITF, .qr: .QR_CODE, .dataMatrix: .DATA_MATRIX,
        .aztec: .AZTEC, .pdf417: .PDF_417,
    ]
}

/// Lettura del codice da una foto o da uno screenshot, tutta sul telefono.
enum PhotoReader {
    static func read(_ data: Data) async -> ScannedCode? {
        await Task.detached { UIImage(data: data).flatMap(read) }.value
    }

    static func read(_ image: UIImage) -> ScannedCode? {
        guard let cg = image.cgImage else { return nil }
        let request = VNDetectBarcodesRequest()
        request.symbologies = Array(formats.keys)
        #if targetEnvironment(simulator)
        // Le versioni recenti usano il Neural Engine, che nel simulatore non c'è.
        request.revision = VNDetectBarcodesRequestRevision1
        request.symbologies = ((try? request.supportedSymbologies()) ?? []).filter { formats[$0] != nil }
        #endif
        try? VNImageRequestHandler(cgImage: cg, orientation: CGImagePropertyOrientation(image.imageOrientation)).perform([request])
        for result in request.results ?? [] {
            if let text = result.payloadStringValue, !text.isEmpty, let format = formats[result.symbology] {
                return ScannedCode(text: text, format: format)
            }
        }
        return nil
    }

    private static let formats: [VNBarcodeSymbology: CodeFormat] = [
        .ean13: .EAN_13, .ean8: .EAN_8, .upce: .UPC_E, .code128: .CODE_128, .code39: .CODE_39, .code93: .CODE_93,
        .codabar: .CODABAR, .i2of5: .ITF, .itf14: .ITF, .qr: .QR_CODE, .dataMatrix: .DATA_MATRIX,
        .aztec: .AZTEC, .pdf417: .PDF_417,
    ]
}

private extension CGImagePropertyOrientation {
    init(_ o: UIImage.Orientation) {
        switch o {
        case .up: self = .up
        case .down: self = .down
        case .left: self = .left
        case .right: self = .right
        case .upMirrored: self = .upMirrored
        case .downMirrored: self = .downMirrored
        case .leftMirrored: self = .leftMirrored
        case .rightMirrored: self = .rightMirrored
        @unknown default: self = .up
        }
    }
}
