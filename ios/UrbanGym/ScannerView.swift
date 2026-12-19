import SwiftUI
import Foundation
import Combine
import UIKit
import AVFoundation
import PhotosUI
import Vision
import ImageIO

enum ScanOutcome {
    case idle
    case loading(String)
    case found(food: Food, gtin14: String, fromInternet: Bool, needsLabel: Bool)
    case notFound(gtin14: String)
    case error(message: String, rawCode: String)
}

final class BarcodeScannerController: NSObject, ObservableObject, AVCaptureMetadataOutputObjectsDelegate {
    let session = AVCaptureSession()
    @Published var torchAvailable = false
    @Published var torchOn = false
    @Published var permissionDenied = false
    var onCode: ((String) -> Void)?

    private let queue = DispatchQueue(label: "urbangym.scanner.session")
    private var configured = false
    private var device: AVCaptureDevice?
    private var lastCode = ""
    private var lastCodeAt = Date.distantPast

    func start() {
        permissionDenied = false
        switch AVCaptureDevice.authorizationStatus(for: .video) {
        case .authorized:
            configureAndRun()
        case .notDetermined:
            AVCaptureDevice.requestAccess(for: .video) { [weak self] granted in
                DispatchQueue.main.async {
                    guard let self = self else { return }
                    if granted {
                        self.configureAndRun()
                    } else {
                        self.permissionDenied = true
                    }
                }
            }
        default:
            permissionDenied = true
        }
    }

    func stop() {
        let currentSession = session
        queue.async {
            if currentSession.isRunning {
                currentSession.stopRunning()
            }
        }
    }

    private func configureAndRun() {
        if !configured {
            configure()
        }
        let currentSession = session
        queue.async {
            if !currentSession.isRunning {
                currentSession.startRunning()
            }
        }
    }

    private func configure() {
        session.beginConfiguration()
        defer { session.commitConfiguration() }
        guard let camera = AVCaptureDevice.default(.builtInWideAngleCamera, for: .video, position: .back),
              let input = try? AVCaptureDeviceInput(device: camera),
              session.canAddInput(input) else { return }
        session.addInput(input)
        let output = AVCaptureMetadataOutput()
        guard session.canAddOutput(output) else { return }
        session.addOutput(output)
        output.setMetadataObjectsDelegate(self, queue: .main)
        let wanted: [AVMetadataObject.ObjectType] = [
            .qr, .ean13, .ean8, .upce, .code128, .code39, .code93, .itf14, .pdf417, .dataMatrix
        ]
        let available = output.availableMetadataObjectTypes
        output.metadataObjectTypes = wanted.filter { available.contains($0) }
        self.device = camera
        configured = true
        DispatchQueue.main.async { [weak self] in
            self?.torchAvailable = camera.hasTorch
        }
    }

    func toggleTorch() {
        guard let device = device, device.hasTorch else { return }
        do {
            try device.lockForConfiguration()
            if device.torchMode == .on {
                device.torchMode = .off
                torchOn = false
            } else {
                let level = min(0.8, AVCaptureDevice.maxAvailableTorchLevel)
                try device.setTorchModeOn(level: max(0.01, level))
                torchOn = true
            }
            device.unlockForConfiguration()
        } catch {
            torchOn = false
        }
    }

    func metadataOutput(
        _ output: AVCaptureMetadataOutput,
        didOutput metadataObjects: [AVMetadataObject],
        from connection: AVCaptureConnection
    ) {
        guard let object = metadataObjects.first as? AVMetadataMachineReadableCodeObject,
              let value = object.stringValue, !value.isEmpty else { return }
        let now = Date()
        if value == lastCode && now.timeIntervalSince(lastCodeAt) < 1.5 { return }
        lastCode = value
        lastCodeAt = now
        onCode?(value)
    }
}

final class CameraPreviewUIView: UIView {
    override class var layerClass: AnyClass { AVCaptureVideoPreviewLayer.self }
    var previewLayer: AVCaptureVideoPreviewLayer { layer as! AVCaptureVideoPreviewLayer }
}

struct CameraPreviewView: UIViewRepresentable {
    let session: AVCaptureSession

    func makeUIView(context: Context) -> CameraPreviewUIView {
        let view = CameraPreviewUIView()
        view.backgroundColor = .black
        view.previewLayer.session = session
        view.previewLayer.videoGravity = .resizeAspectFill
        return view
    }

    func updateUIView(_ uiView: CameraPreviewUIView, context: Context) {}
}

struct ScannerScreen: View {
    @EnvironmentObject private var store: AppStore
    @Environment(\.dismiss) private var dismiss
    let dateKey: String
    let defaultMeal: Meal

    @StateObject private var scanner = BarcodeScannerController()
    @State private var outcome: ScanOutcome = .idle
    @State private var manualCode = ""
    @State private var showManualField = false
    @State private var photoItem: PhotosPickerItem?
    @State private var photoError: String?
    @State private var showAmount = false
    @State private var savedInSheet = false
    @State private var showLabelEditor = false

    private var isScanning: Bool {
        if case .idle = outcome { return true }
        return false
    }

    private var navigationTitle: String {
        switch outcome {
        case .found: return "Товар найден"
        case .notFound: return "Товар не найден"
        default: return "Сканер"
        }
    }

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 12) {
                    switch outcome {
                    case .found(let food, let gtin14, let fromInternet, _):
                        productCard(food: food, gtin14: gtin14, fromInternet: fromInternet)
                    case .notFound(let gtin14):
                        notFoundCard(gtin14: gtin14)
                    default:
                        scannerContent
                    }
                }
                .padding(16)
            }
            .ugBackground()
            .scrollDismissesKeyboard(.interactively)
            .navigationTitle(navigationTitle)
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("Закрыть") { dismiss() }.tint(.ugYellow)
                }
            }
            .onAppear {
                scanner.onCode = { code in
                    handle(raw: code)
                }
                scanner.start()
            }
            .onDisappear {
                scanner.stop()
            }
            .onChange(of: isScanning) { _, scanning in
                if scanning {
                    scanner.start()
                } else {
                    scanner.stop()
                }
            }
            .onChange(of: photoItem) { _, item in
                guard let item = item else { return }
                Task { @MainActor in
                    photoError = nil
                    if let data = try? await item.loadTransferable(type: Data.self),
                       let payload = ScannerScreen.decodeBarcode(from: data) {
                        handle(raw: payload)
                    } else {
                        photoError = "На фото не найден QR-код или штрихкод. Попробуйте другое изображение."
                    }
                    photoItem = nil
                }
            }
            .sheet(isPresented: $showAmount, onDismiss: {
                if savedInSheet { dismiss() }
            }) {
                if case .found(let food, _, _, _) = outcome {
                    AmountSheet(food: food, dateKey: dateKey, defaultMeal: defaultMeal, method: "barcode") {
                        savedInSheet = true
                    }
                    .environmentObject(store)
                }
            }
            .sheet(isPresented: $showLabelEditor) {
                if case .notFound(let gtin14) = outcome {
                    FoodEditorSheet(barcode: gtin14) { saved in
                        outcome = .found(food: saved, gtin14: gtin14, fromInternet: false, needsLabel: true)
                    }
                    .environmentObject(store)
                }
            }
        }
    }

    // MARK: - Scanner UI

    @ViewBuilder
    private var scannerContent: some View {
        ZStack {
            CameraPreviewView(session: scanner.session)
                .frame(height: 360)
                .clipShape(RoundedRectangle(cornerRadius: 20, style: .continuous))

            if case .loading(let text) = outcome {
                Color.black.opacity(0.75)
                    .clipShape(RoundedRectangle(cornerRadius: 20, style: .continuous))
                VStack(spacing: 10) {
                    ProgressView().tint(.ugYellow)
                    Text(text)
                        .font(.footnote)
                        .foregroundStyle(.white)
                        .multilineTextAlignment(.center)
                        .padding(.horizontal, 24)
                }
            } else {
                VStack {
                    Spacer()
                    HStack(spacing: 6) {
                        Image(systemName: "qrcode.viewfinder")
                        Text("Наведите камеру на QR-код или штрихкод")
                    }
                    .font(.caption.weight(.medium))
                    .foregroundStyle(.white)
                    .padding(.horizontal, 12)
                    .padding(.vertical, 8)
                    .background(Color.black.opacity(0.6))
                    .clipShape(Capsule())
                    .padding(.bottom, 12)
                }
            }
        }
        .frame(height: 360)
        .overlay(alignment: .topTrailing) {
            if scanner.torchAvailable && isScanning {
                Button {
                    scanner.toggleTorch()
                } label: {
                    Image(systemName: scanner.torchOn ? "flashlight.on.fill" : "flashlight.off.fill")
                        .font(.body.weight(.semibold))
                        .foregroundStyle(scanner.torchOn ? Color.black : Color.white)
                        .frame(width: 42, height: 42)
                        .background(scanner.torchOn ? Color.ugYellow : Color.black.opacity(0.6))
                        .clipShape(Circle())
                }
                .padding(12)
            }
        }

        if scanner.permissionDenied {
            UgCard {
                Text("Нет доступа к камере. Разрешите доступ в Настройках или используйте ручной ввод / QR из фото.")
                    .font(.footnote)
                    .foregroundStyle(Color.ugMuted)
            }
        }

        if case .error(let message, let rawCode) = outcome {
            UgCard {
                VStack(alignment: .leading, spacing: 8) {
                    Text(message)
                        .font(.footnote)
                        .foregroundStyle(.white)
                    if !rawCode.isEmpty {
                        Text("Код: \(rawCode)")
                            .font(.caption2)
                            .foregroundStyle(Color.ugMuted)
                            .textSelection(.enabled)
                    }
                    Button("Сканировать снова") {
                        outcome = .idle
                    }
                    .buttonStyle(.bordered)
                    .tint(.ugYellow)
                }
            }
        }

        HStack(spacing: 10) {
            Button {
                showManualField.toggle()
            } label: {
                Label("Вручную", systemImage: "keyboard")
                    .font(.footnote.weight(.semibold))
                    .frame(maxWidth: .infinity, minHeight: 44)
            }
            .buttonStyle(.bordered)
            .tint(.ugYellow)

            PhotosPicker(selection: $photoItem, matching: .images) {
                Label("QR из фото", systemImage: "photo")
                    .font(.footnote.weight(.semibold))
                    .frame(maxWidth: .infinity, minHeight: 44)
            }
            .buttonStyle(.bordered)
            .tint(.ugYellow)
        }

        if let photoError = photoError {
            Text(photoError)
                .font(.caption)
                .foregroundStyle(.orange)
        }

        if showManualField {
            UgCard {
                VStack(alignment: .leading, spacing: 8) {
                    UgTextField(title: "Код товара, GTIN или ссылка из QR", text: $manualCode, keyboard: .asciiCapable)
                    Button("Проверить") {
                        let code = manualCode.trimmingCharacters(in: .whitespacesAndNewlines)
                        guard !code.isEmpty else {
                            store.toastMessage("Введите код товара")
                            return
                        }
                        showManualField = false
                        handle(raw: code)
                    }
                    .buttonStyle(.borderedProminent)
                    .tint(.ugYellow)
                    .foregroundStyle(.black)
                }
            }
        }

        Text("Поддерживаются GTIN/EAN-13, EAN-8, UPC, Code 128, ITF-14, QR со ссылкой на товар или GS1 Digital Link. Если товара нет в локальной базе, он ищется в Open Food Facts.")
            .font(.caption)
            .foregroundStyle(Color.ugMuted)
    }

    // MARK: - Found / not found

    @ViewBuilder
    private func productCard(food: Food, gtin14: String, fromInternet: Bool) -> some View {
        UgCard {
            VStack(alignment: .leading, spacing: 8) {
                if fromInternet {
                    Text("Товар найден в интернете")
                        .font(.caption.weight(.semibold))
                        .foregroundStyle(.black)
                        .padding(.horizontal, 10)
                        .padding(.vertical, 4)
                        .background(Color.ugYellow)
                        .clipShape(Capsule())
                    Text("Данные сохранены в локальную базу — в следующий раз товар найдётся без интернета.")
                        .font(.caption)
                        .foregroundStyle(Color.ugMuted)
                } else {
                    Text(food.fromInternet ? "Сохранённый товар из Open Food Facts" : "Локальный продукт")
                        .font(.caption.weight(.semibold))
                        .foregroundStyle(Color.ugYellow)
                }
                Text(food.name).font(.title3.weight(.bold))
                if !food.brand.isEmpty {
                    Text(food.brand).font(.subheadline).foregroundStyle(Color.ugMuted)
                }
                Text("Код (GTIN-14): \(gtin14)")
                    .font(.caption)
                    .foregroundStyle(Color.ugMuted)
                    .textSelection(.enabled)
            }
        }

        UgCard {
            VStack(alignment: .leading, spacing: 6) {
                Text("КБЖУ на 100 \(food.unitLabel)").font(.headline)
                infoRow("Калории", "\(formatKcal(food.kcal100)) ккал")
                infoRow("Белки", "\(formatGrams(food.protein100)) г")
                infoRow("Жиры", "\(formatGrams(food.fat100)) г")
                infoRow("Углеводы", "\(formatGrams(food.carbs100)) г")
                infoRow("Клетчатка", "\(formatGrams(food.fiber100)) г")
            }
        }

        UgCard {
            VStack(alignment: .leading, spacing: 6) {
                Text("Происхождение").font(.headline)
                if let country = Gtin.registrationCountry(gtin14: gtin14) {
                    infoRow("Страна регистрации штрихкода (GS1)", country)
                    Text("Справочно по префиксу штрихкода — не обязательно страна производства.")
                        .font(.caption)
                        .foregroundStyle(Color.ugMuted)
                }
                if !food.origin.isEmpty {
                    infoRow("Происхождение / производство", food.origin)
                }
                if food.origin.isEmpty && Gtin.registrationCountry(gtin14: gtin14) == nil {
                    Text("Нет данных о происхождении")
                        .font(.footnote)
                        .foregroundStyle(Color.ugMuted)
                }
            }
        }

        if !food.ingredients.isEmpty {
            UgCard {
                VStack(alignment: .leading, spacing: 4) {
                    Text("Состав").font(.headline)
                    Text(food.ingredients)
                        .font(.footnote)
                        .foregroundStyle(Color.white.opacity(0.9))
                }
            }
        }

        Button {
            savedInSheet = false
            showAmount = true
        } label: {
            Label("Записать в дневник", systemImage: "plus.circle.fill")
                .font(.headline)
                .frame(maxWidth: .infinity, minHeight: 50)
        }
        .buttonStyle(.borderedProminent)
        .tint(.ugYellow)
        .foregroundStyle(.black)

        Button("Сканировать другой код") {
            outcome = .idle
        }
        .buttonStyle(.bordered)
        .tint(.ugYellow)
        .frame(maxWidth: .infinity)
    }

    @ViewBuilder
    private func notFoundCard(gtin14: String) -> some View {
        UgCard {
            VStack(alignment: .leading, spacing: 8) {
                Text("Товар не найден").font(.title3.weight(.bold))
                Text("GTIN: \(gtin14)")
                    .font(.caption)
                    .foregroundStyle(Color.ugMuted)
                    .textSelection(.enabled)
                if let country = Gtin.registrationCountry(gtin14: gtin14) {
                    Text("Страна регистрации штрихкода (GS1): \(country)")
                        .font(.footnote)
                        .foregroundStyle(Color.ugMuted)
                }
                Text("В Open Food Facts товара с таким кодом нет. Введите КБЖУ с этикетки — продукт сохранится в локальную базу и его можно будет записать в дневник.")
                    .font(.footnote)
                    .foregroundStyle(Color.ugMuted)
            }
        }

        Button {
            showLabelEditor = true
        } label: {
            Label("Ввести КБЖУ с этикетки", systemImage: "square.and.pencil")
                .font(.headline)
                .frame(maxWidth: .infinity, minHeight: 50)
        }
        .buttonStyle(.borderedProminent)
        .tint(.ugYellow)
        .foregroundStyle(.black)

        Button("Сканировать снова") {
            outcome = .idle
        }
        .buttonStyle(.bordered)
        .tint(.ugYellow)
        .frame(maxWidth: .infinity)
    }

    private func infoRow(_ title: String, _ value: String) -> some View {
        HStack(alignment: .top) {
            Text(title).font(.footnote).foregroundStyle(Color.ugMuted)
            Spacer()
            Text(value).font(.footnote.weight(.medium)).multilineTextAlignment(.trailing)
        }
    }

    // MARK: - Code handling

    private func handle(raw: String) {
        let trimmed = raw.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !trimmed.isEmpty else { return }
        switch CodeParser.parse(raw: trimmed) {
        case .product(let gtin14, let rawCode):
            resolve(gtin14: gtin14, rawCode: rawCode)
        case .notAProductCode:
            let lower = trimmed.lowercased()
            if lower.hasPrefix("http://") || lower.hasPrefix("https://") {
                outcome = .loading("Открываю страницу из QR-кода и ищу код товара…")
                Task { @MainActor in
                    let page = await OpenFoodFactsClient.shared.findGtinOnPage(urlString: trimmed)
                    switch page {
                    case .gtin(let gtin):
                        resolve(gtin14: gtin, rawCode: trimmed)
                    case .noGtin:
                        outcome = .error(message: "На странице из QR-кода не найден код товара. Введите GTIN вручную или КБЖУ с этикетки.", rawCode: trimmed)
                    case .error(let message):
                        outcome = .error(message: message, rawCode: trimmed)
                    }
                }
            } else {
                outcome = .error(message: "Это не код товара. Поддерживаются GTIN/EAN, GS1 Digital Link и ссылки на страницы товаров.", rawCode: trimmed)
            }
        }
    }

    private func resolve(gtin14: String, rawCode: String) {
        if let local = store.findFood(byBarcode: gtin14) {
            outcome = .found(food: local, gtin14: gtin14, fromInternet: false, needsLabel: false)
            return
        }
        outcome = .loading("Ищу товар \(gtin14) в Open Food Facts…")
        Task { @MainActor in
            let result = await OpenFoodFactsClient.shared.lookup(gtin14: gtin14, rawCode: rawCode)
            switch result {
            case .found(let product):
                let food = Food(
                    barcode: product.gtin14, name: product.name, brand: product.brand,
                    kcal100: product.kcalPer100g, protein100: product.proteinPer100g,
                    fat100: product.fatPer100g, carbs100: product.carbsPer100g,
                    fiber100: product.fiberPer100g, origin: product.origin,
                    ingredients: product.ingredientsText, isLiquid: product.basis == "ml",
                    fromInternet: true
                )
                let saved = store.addFood(food)
                outcome = .found(food: saved, gtin14: gtin14, fromInternet: true, needsLabel: false)
            case .notFound:
                outcome = .notFound(gtin14: gtin14)
            case .error(let message):
                outcome = .error(message: message, rawCode: rawCode)
            }
        }
    }

    // MARK: - Photo decoding

    static func decodeBarcode(from data: Data) -> String? {
        guard let image = UIImage(data: data), let cgImage = image.cgImage else { return nil }
        let request = VNDetectBarcodesRequest()
        let handler = VNImageRequestHandler(
            cgImage: cgImage,
            orientation: imageOrientation(image.imageOrientation),
            options: [:]
        )
        do {
            try handler.perform([request])
        } catch {
            return nil
        }
        let observations = request.results ?? []
        for observation in observations {
            if let payload = observation.payloadStringValue, !payload.isEmpty {
                return payload
            }
        }
        return nil
    }

    private static func imageOrientation(_ orientation: UIImage.Orientation) -> CGImagePropertyOrientation {
        switch orientation {
        case .up: return .up
        case .down: return .down
        case .left: return .left
        case .right: return .right
        case .upMirrored: return .upMirrored
        case .downMirrored: return .downMirrored
        case .leftMirrored: return .leftMirrored
        case .rightMirrored: return .rightMirrored
        @unknown default: return .up
        }
    }
}
