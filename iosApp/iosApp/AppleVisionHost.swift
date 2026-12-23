import Foundation
import UIKit
import Vision
import CoreImage
import PhotosUI
import Photos
import ImageStudioShared

final class AppleVisionHost: NSObject, IosNativeVisionHost, PHPickerViewControllerDelegate {

    private var pickerCompletion: ((KotlinByteArray?) -> Void)?

    func loadSampleImageBytes(sampleId: String) -> KotlinByteArray {
        let resourceName: String
        switch sampleId {
        case "featured_portrait": resourceName = "img_sample_featured_portrait"
        case "portrait": resourceName = "img_sample_portrait"
        case "product": resourceName = "img_sample_product"
        case "cat": resourceName = "img_sample_cat"
        case "signage": resourceName = "img_sample_signage"
        default: resourceName = ""
        }
        if !resourceName.isEmpty,
           let url = Bundle.main.url(forResource: resourceName, withExtension: "jpg"),
           let data = try? Data(contentsOf: url) {
            return data.toKotlinByteArray()
        }
        if sampleId == "bilingual_poster" {
            return renderFallbackPosterPng().toKotlinByteArray()
        }
        return renderFallbackSamplePng(sampleId: sampleId).toKotlinByteArray()
    }

    // MARK: - Apple Vision Cutout (VNGenerateForegroundInstanceMaskRequest / VNGeneratePersonSegmentationRequest)

    func runVisionForegroundCutout(imageBytes: KotlinByteArray) -> IosVisionMaskPayload? {
        let data = imageBytes.toData()
        guard let uiImage = UIImage(data: data),
              let cgImage = uiImage.cgImage ?? normalizeCgImage(uiImage) else {
            return nil
        }

        let t0 = DispatchTime.now().uptimeNanoseconds
        let width = cgImage.width
        let height = cgImage.height

        var maskBuffer: CVPixelBuffer?
        let tPre = DispatchTime.now().uptimeNanoseconds

        if #available(iOS 17.0, *) {
            let request = VNGenerateForegroundInstanceMaskRequest()
            let handler = VNImageRequestHandler(cgImage: cgImage, options: [:])
            do {
                try handler.perform([request])
                if let observation = request.results?.first {
                    maskBuffer = try observation.generateScaledMaskForImage(
                        forInstances: observation.allInstances,
                        from: handler
                    )
                }
            } catch {
                maskBuffer = nil
            }
        }

        // Fallback for iOS 15-16 or when foreground instance mask finds no distinct object
        if maskBuffer == nil, #available(iOS 15.0, *) {
            let personReq = VNGeneratePersonSegmentationRequest()
            personReq.qualityLevel = .accurate
            personReq.outputPixelFormat = kCVPixelFormatType_OneComponent8
            let handler = VNImageRequestHandler(cgImage: cgImage, options: [:])
            do {
                try handler.perform([personReq])
                maskBuffer = personReq.results?.first?.pixelBuffer
            } catch {
                maskBuffer = nil
            }
        }

        let tInf = DispatchTime.now().uptimeNanoseconds
        guard let pixelBuffer = maskBuffer else { return nil }

        let alphaFloats = extractResizedAlpha(from: pixelBuffer, targetWidth: width, targetHeight: height)
        let tPost = DispatchTime.now().uptimeNanoseconds

        return IosVisionMaskPayload(
            originalWidth: Int32(width),
            originalHeight: Int32(height),
            alphaData: alphaFloats.toKotlinFloatArray(),
            preprocessMs: Int64((tPre - t0) / 1_000_000),
            inferenceMs: Int64((tInf - tPre) / 1_000_000),
            postprocessMs: Int64((tPost - tInf) / 1_000_000),
            inputWidth: Int32(CVPixelBufferGetWidth(pixelBuffer)),
            inputHeight: Int32(CVPixelBufferGetHeight(pixelBuffer))
        )
    }

    func composeCutoutPng(
        sourceBytes: KotlinByteArray,
        width: Int32,
        height: Int32,
        alphaData: KotlinFloatArray,
        threshold: Float,
        softness: Float,
        hasBackdropColor: Bool,
        backdropArgb: Int32
    ) -> KotlinByteArray? {
        let w = Int(width)
        let h = Int(height)
        guard let uiImage = UIImage(data: sourceBytes.toData()),
              let srcPixels = extractRgbaPixels(from: uiImage, targetWidth: w, targetHeight: h) else {
            return nil
        }

        let alphas = alphaData.toSwiftFloatArray()
        let count = min(w * h, alphas.count)
        var outPixels = [UInt8](repeating: 0, count: count * 4)

        let low = max(0, min(1, threshold - softness))
        let high = max(low + 0.001, min(1.001, threshold + softness))
        let invSpan = 1.0 / (high - low)

        let bgR = Float((backdropArgb >> 16) & 0xFF)
        let bgG = Float((backdropArgb >> 8) & 0xFF)
        let bgB = Float(backdropArgb & 0xFF)

        for i in 0..<count {
            let raw = alphas[i]
            let a: Float = softness <= 0.002
                ? (raw >= threshold ? 1.0 : 0.0)
                : max(0, min(1, (raw - low) * invSpan))

            let idx = i * 4
            let fgR = Float(srcPixels[idx])
            let fgG = Float(srcPixels[idx + 1])
            let fgB = Float(srcPixels[idx + 2])

            if !hasBackdropColor {
                outPixels[idx] = UInt8(fgR)
                outPixels[idx + 1] = UInt8(fgG)
                outPixels[idx + 2] = UInt8(fgB)
                outPixels[idx + 3] = UInt8(max(0, min(255, Int(a * 255.0 + 0.5))))
            } else {
                let invA = 1.0 - a
                outPixels[idx] = UInt8(max(0, min(255, Int(fgR * a + bgR * invA + 0.5))))
                outPixels[idx + 1] = UInt8(max(0, min(255, Int(fgG * a + bgG * invA + 0.5))))
                outPixels[idx + 2] = UInt8(max(0, min(255, Int(fgB * a + bgB * invA + 0.5))))
                outPixels[idx + 3] = 255
            }
        }

        return encodeRgbaPng(pixels: outPixels, width: w, height: h)?.toKotlinByteArray()
    }

    func composeMattePng(
        width: Int32,
        height: Int32,
        alphaData: KotlinFloatArray,
        threshold: Float,
        softness: Float
    ) -> KotlinByteArray? {
        let w = Int(width)
        let h = Int(height)
        let alphas = alphaData.toSwiftFloatArray()
        let count = min(w * h, alphas.count)
        var outPixels = [UInt8](repeating: 255, count: count * 4)

        let low = max(0, min(1, threshold - softness))
        let high = max(low + 0.001, min(1.001, threshold + softness))
        let invSpan = 1.0 / (high - low)

        for i in 0..<count {
            let raw = alphas[i]
            let a: Float = softness <= 0.002
                ? (raw >= threshold ? 1.0 : 0.0)
                : max(0, min(1, (raw - low) * invSpan))
            let gray = UInt8(max(0, min(255, Int(a * 255.0 + 0.5))))
            let idx = i * 4
            outPixels[idx] = gray
            outPixels[idx + 1] = gray
            outPixels[idx + 2] = gray
            outPixels[idx + 3] = 255
        }
        return encodeRgbaPng(pixels: outPixels, width: w, height: h)?.toKotlinByteArray()
    }

    // MARK: - Apple Vision Text Boundary Detection & Recognition

    func detectTextWithVision(imageBytes: KotlinByteArray, runRecognition: Bool) -> IosVisionTextPayload? {
        guard let uiImage = UIImage(data: imageBytes.toData()),
              let cgImage = uiImage.cgImage ?? normalizeCgImage(uiImage) else {
            return nil
        }

        let t0 = DispatchTime.now().uptimeNanoseconds
        let w = cgImage.width
        let h = cgImage.height

        let request = VNRecognizeTextRequest()
        request.recognitionLevel = .accurate
        request.usesLanguageCorrection = true
        if #available(iOS 16.0, *) {
            request.automaticallyDetectsLanguage = true
        }

        let handler = VNImageRequestHandler(cgImage: cgImage, options: [:])
        let tPre = DispatchTime.now().uptimeNanoseconds
        do {
            try handler.perform([request])
        } catch {
            return nil
        }
        let tInf = DispatchTime.now().uptimeNanoseconds

        let observations = request.results ?? []
        let srcPixels = extractRgbaPixels(from: uiImage, targetWidth: w, targetHeight: h)

        var boxes: [IosVisionTextBox] = []
        for (idx, obs) in observations.enumerated() {
            let bb = obs.boundingBox
            // Vision coordinates have origin at bottom-left; convert to top-left normalized
            let left = Float(max(0, min(1, bb.minX)))
            let right = Float(max(0, min(1, bb.maxX)))
            let top = Float(max(0, min(1, 1.0 - bb.maxY)))
            let bottom = Float(max(0, min(1, 1.0 - bb.minY)))
            let text = runRecognition ? (obs.topCandidates(1).first?.string ?? "") : ""
            let conf = obs.topCandidates(1).first?.confidence ?? obs.confidence

            let (bgArgb, inkArgb) = sampleColors(
                pixels: srcPixels,
                width: w,
                height: h,
                leftNorm: left,
                topNorm: top,
                rightNorm: right,
                bottomNorm: bottom
            )

            boxes.append(
                IosVisionTextBox(
                    id: "txt_\(idx + 1)",
                    leftNorm: left,
                    topNorm: top,
                    rightNorm: right,
                    bottomNorm: bottom,
                    confidence: conf,
                    recognizedText: text,
                    estimatedBgArgb: Int32(bitPattern: bgArgb),
                    estimatedInkArgb: Int32(bitPattern: inkArgb)
                )
            )
        }

        let tPost = DispatchTime.now().uptimeNanoseconds
        return IosVisionTextPayload(
            imageWidth: Int32(w),
            imageHeight: Int32(h),
            boxes: boxes,
            preprocessMs: Int64((tPre - t0) / 1_000_000),
            inferenceMs: Int64((tInf - tPre) / 1_000_000),
            postprocessMs: Int64((tPost - tInf) / 1_000_000)
        )
    }

    func renderEditedTextPng(
        sourceBytes: KotlinByteArray,
        edits: [IosTextEditInstruction]
    ) -> KotlinByteArray? {
        guard let uiImage = UIImage(data: sourceBytes.toData()) else { return nil }
        let size = uiImage.size
        let format = UIGraphicsImageRendererFormat()
        format.scale = 1.0
        let renderer = UIGraphicsImageRenderer(size: size, format: format)

        let outImage = renderer.image { ctx in
            uiImage.draw(in: CGRect(origin: .zero, size: size))
            let cgCtx = ctx.cgContext

            for edit in edits {
                let rect = CGRect(
                    x: CGFloat(edit.leftNorm) * size.width,
                    y: CGFloat(edit.topNorm) * size.height,
                    width: CGFloat(edit.rightNorm - edit.leftNorm) * size.width,
                    height: CGFloat(edit.bottomNorm - edit.topNorm) * size.height
                )

                let bgColor = uiColor(fromArgb: edit.bgArgb)
                cgCtx.setFillColor(bgColor.cgColor)
                let rounded = UIBezierPath(roundedRect: rect.insetBy(dx: -2, dy: -2), cornerRadius: min(rect.width, rect.height) * 0.12)
                rounded.fill()

                if !edit.eraseOnly && !edit.editedText.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
                    let inkColor = uiColor(fromArgb: edit.inkArgb)
                    var fontSize = max(10, rect.height * 0.72 * CGFloat(edit.fontScale))
                    var font = UIFont.systemFont(ofSize: fontSize, weight: edit.bold ? .bold : .regular)
                    let text = edit.editedText.trimmingCharacters(in: .whitespacesAndNewlines)

                    let measured = (text as NSString).size(withAttributes: [.font: font]).width
                    if measured > rect.width * 0.94 && measured > 1 {
                        fontSize = max(10, fontSize * (rect.width * 0.94 / measured))
                        font = UIFont.systemFont(ofSize: fontSize, weight: edit.bold ? .bold : .regular)
                    }

                    let paragraph = NSMutableParagraphStyle()
                    switch edit.alignIndex {
                    case 0: paragraph.alignment = .left
                    case 2: paragraph.alignment = .right
                    default: paragraph.alignment = .center
                    }

                    let attrs: [NSAttributedString.Key: Any] = [
                        .font: font,
                        .foregroundColor: inkColor,
                        .paragraphStyle: paragraph
                    ]
                    let textSize = (text as NSString).size(withAttributes: attrs)
                    let drawRect = CGRect(
                        x: rect.minX + 2,
                        y: rect.midY - textSize.height / 2,
                        width: max(1, rect.width - 4),
                        height: textSize.height + 2
                    )
                    (text as NSString).draw(in: drawRect, withAttributes: attrs)
                }
            }
        }
        return outImage.pngData()?.toKotlinByteArray()
    }

    func renderTextHeatmapPng(
        width: Int32,
        height: Int32,
        boxes: [IosVisionTextBox]
    ) -> KotlinByteArray? {
        let size = CGSize(width: Int(width), height: Int(height))
        let format = UIGraphicsImageRendererFormat()
        format.scale = 1.0
        let renderer = UIGraphicsImageRenderer(size: size, format: format)
        let img = renderer.image { ctx in
            UIColor(red: 0.08, green: 0.12, blue: 0.22, alpha: 0.65).setFill()
            ctx.fill(CGRect(origin: .zero, size: size))
            for box in boxes {
                let rect = CGRect(
                    x: CGFloat(box.leftNorm) * size.width,
                    y: CGFloat(box.topNorm) * size.height,
                    width: CGFloat(box.rightNorm - box.leftNorm) * size.width,
                    height: CGFloat(box.bottomNorm - box.topNorm) * size.height
                )
                UIColor(red: 0.15, green: 0.39, blue: 0.92, alpha: 0.55).setFill()
                ctx.fill(rect)
            }
        }
        return img.pngData()?.toKotlinByteArray()
    }

    // MARK: - Photos Export & Picker

    func savePngToPhotos(pngBytes: KotlinByteArray, fileNamePrefix: String) -> String {
        let data = pngBytes.toData()
        guard let image = UIImage(data: data) else {
            return "Invalid PNG data"
        }
        PHPhotoLibrary.requestAuthorization(for: .addOnly) { status in
            if status == .authorized || status == .limited {
                UIImageWriteToSavedPhotosAlbum(image, nil, nil, nil)
            }
        }
        return "Saved PNG to Photos"
    }

    func launchPhotoPicker(onPickedBytes: @escaping (KotlinByteArray?) -> Void) {
        DispatchQueue.main.async {
            self.pickerCompletion = onPickedBytes
            var config = PHPickerConfiguration()
            config.filter = .images
            config.selectionLimit = 1
            let picker = PHPickerViewController(configuration: config)
            picker.delegate = self
            Self.topViewController()?.present(picker, animated: true)
        }
    }

    func picker(_ picker: PHPickerViewController, didFinishPicking results: [PHPickerResult]) {
        picker.dismiss(animated: true)
        guard let provider = results.first?.itemProvider,
              provider.canLoadObject(ofClass: UIImage.self) else {
            pickerCompletion?(nil)
            pickerCompletion = nil
            return
        }
        provider.loadObject(ofClass: UIImage.self) { [weak self] obj, _ in
            let image = obj as? UIImage
            let data = image?.jpegData(compressionQuality: 0.95)
            DispatchQueue.main.async {
                self?.pickerCompletion?(data?.toKotlinByteArray())
                self?.pickerCompletion = nil
            }
        }
    }

    // MARK: - Helpers

    private func extractResizedAlpha(from pixelBuffer: CVPixelBuffer, targetWidth: Int, targetHeight: Int) -> [Float] {
        let ciImage = CIImage(cvPixelBuffer: pixelBuffer)
        let maskW = ciImage.extent.width
        let maskH = ciImage.extent.height
        let scaleX = maskW > 0 ? CGFloat(targetWidth) / maskW : 1
        let scaleY = maskH > 0 ? CGFloat(targetHeight) / maskH : 1
        let scaled = ciImage.transformed(by: CGAffineTransform(scaleX: scaleX, y: scaleY))
        let ciContext = CIContext()
        let rect = CGRect(x: 0, y: 0, width: targetWidth, height: targetHeight)
        guard let cgMask = ciContext.createCGImage(scaled, from: rect),
              let pixels = extractRgbaPixels(from: UIImage(cgImage: cgMask), targetWidth: targetWidth, targetHeight: targetHeight) else {
            return [Float](repeating: 0, count: targetWidth * targetHeight)
        }
        var out = [Float](repeating: 0, count: targetWidth * targetHeight)
        for i in 0..<(targetWidth * targetHeight) {
            out[i] = Float(pixels[i * 4]) / 255.0
        }
        return out
    }

    private func normalizeCgImage(_ image: UIImage) -> CGImage? {
        let format = UIGraphicsImageRendererFormat()
        format.scale = 1.0
        let renderer = UIGraphicsImageRenderer(size: image.size, format: format)
        return renderer.image { _ in
            image.draw(in: CGRect(origin: .zero, size: image.size))
        }.cgImage
    }

    private func extractRgbaPixels(from image: UIImage, targetWidth: Int, targetHeight: Int) -> [UInt8]? {
        var pixels = [UInt8](repeating: 0, count: targetWidth * targetHeight * 4)
        let colorSpace = CGColorSpaceCreateDeviceRGB()
        guard let ctx = CGContext(
            data: &pixels,
            width: targetWidth,
            height: targetHeight,
            bitsPerComponent: 8,
            bytesPerRow: targetWidth * 4,
            space: colorSpace,
            bitmapInfo: CGImageAlphaInfo.premultipliedLast.rawValue
        ) else {
            return nil
        }
        UIGraphicsPushContext(ctx)
        ctx.translateBy(x: 0, y: CGFloat(targetHeight))
        ctx.scaleBy(x: 1, y: -1)
        image.draw(in: CGRect(x: 0, y: 0, width: targetWidth, height: targetHeight))
        UIGraphicsPopContext()
        return pixels
    }

    private func encodeRgbaPng(pixels: [UInt8], width: Int, height: Int) -> Data? {
        var mutable = pixels
        let colorSpace = CGColorSpaceCreateDeviceRGB()
        guard let ctx = CGContext(
            data: &mutable,
            width: width,
            height: height,
            bitsPerComponent: 8,
            bytesPerRow: width * 4,
            space: colorSpace,
            bitmapInfo: CGImageAlphaInfo.premultipliedLast.rawValue
        ), let cgImg = ctx.makeImage() else {
            return nil
        }
        return UIImage(cgImage: cgImg).pngData()
    }

    private func sampleColors(
        pixels: [UInt8]?,
        width: Int,
        height: Int,
        leftNorm: Float,
        topNorm: Float,
        rightNorm: Float,
        bottomNorm: Float
    ) -> (UInt32, UInt32) {
        guard let pixels = pixels, width > 4, height > 4 else {
            return (0xFFF5F3EC, 0xFF181C24)
        }
        let x0 = max(0, min(width - 1, Int(leftNorm * Float(width))))
        let y0 = max(0, min(height - 1, Int(topNorm * Float(height))))
        let borderX = max(0, x0 - 2)
        let borderY = max(0, y0 - 2)
        let bIdx = (borderY * width + borderX) * 4
        let bgR = pixels[bIdx]
        let bgG = pixels[bIdx + 1]
        let bgB = pixels[bIdx + 2]
        let bgArgb = (UInt32(0xFF) << 24) | (UInt32(bgR) << 16) | (UInt32(bgG) << 8) | UInt32(bgB)
        let luma = (Int(bgR) * 299 + Int(bgG) * 587 + Int(bgB) * 114) / 1000
        let inkArgb: UInt32 = luma > 135 ? 0xFF181C24 : 0xFFFDFEFF
        return (bgArgb, inkArgb)
    }

    private func uiColor(fromArgb argb: Int32) -> UIColor {
        let u = UInt32(bitPattern: argb)
        let a = CGFloat((u >> 24) & 0xFF) / 255.0
        let r = CGFloat((u >> 16) & 0xFF) / 255.0
        let g = CGFloat((u >> 8) & 0xFF) / 255.0
        let b = CGFloat(u & 0xFF) / 255.0
        return UIColor(red: r, green: g, blue: b, alpha: a)
    }

    private func renderFallbackPosterPng() -> Data {
        let size = CGSize(width: 960, height: 720)
        let renderer = UIGraphicsImageRenderer(size: size)
        return renderer.image { _ in
            UIColor(red: 0.96, green: 0.95, blue: 0.92, alpha: 1).setFill()
            UIRectFill(CGRect(origin: .zero, size: size))
            let attrs: [NSAttributedString.Key: Any] = [
                .font: UIFont.boldSystemFont(ofSize: 56),
                .foregroundColor: UIColor(red: 0.10, green: 0.12, blue: 0.18, alpha: 1)
            ]
            ("IMAGE STUDIO 2026" as NSString).draw(at: CGPoint(x: 180, y: 240), withAttributes: attrs)
            ("OFFLINE VISION" as NSString).draw(at: CGPoint(x: 230, y: 360), withAttributes: attrs)
        }.pngData() ?? Data()
    }

    private func renderFallbackSamplePng(sampleId: String) -> Data {
        let size = CGSize(width: 640, height: 640)
        let renderer = UIGraphicsImageRenderer(size: size)
        return renderer.image { _ in
            UIColor(red: 0.94, green: 0.95, blue: 0.97, alpha: 1).setFill()
            UIRectFill(CGRect(origin: .zero, size: size))
            UIColor(red: 0.15, green: 0.39, blue: 0.92, alpha: 1).setFill()
            UIBezierPath(ovalIn: CGRect(x: 160, y: 140, width: 320, height: 360)).fill()
        }.pngData() ?? Data()
    }

    private static func topViewController() -> UIViewController? {
        let scenes = UIApplication.shared.connectedScenes.compactMap { $0 as? UIWindowScene }
        let root = scenes.first(where: { $0.activationState == .foregroundActive })?.windows.first(where: { $0.isKeyWindow })?.rootViewController
        var top = root
        while let presented = top?.presentedViewController {
            top = presented
        }
        return top
    }
}

private extension Data {
    func toKotlinByteArray() -> KotlinByteArray {
        let arr = KotlinByteArray(size: Int32(count))
        for (i, byte) in enumerated() {
            arr.set(index: Int32(i), value: Int8(bitPattern: byte))
        }
        return arr
    }
}

private extension KotlinByteArray {
    func toData() -> Data {
        var bytes = [UInt8](repeating: 0, count: Int(size))
        for i in 0..<Int(size) {
            bytes[i] = UInt8(bitPattern: get(index: Int32(i)))
        }
        return Data(bytes)
    }
}

private extension Array where Element == Float {
    func toKotlinFloatArray() -> KotlinFloatArray {
        let arr = KotlinFloatArray(size: Int32(count))
        for (i, value) in enumerated() {
            arr.set(index: Int32(i), value: value)
        }
        return arr
    }
}

private extension KotlinFloatArray {
    func toSwiftFloatArray() -> [Float] {
        var out = [Float](repeating: 0, count: Int(size))
        for i in 0..<Int(size) {
            out[i] = get(index: Int32(i))
        }
        return out
    }
}
