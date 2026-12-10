import CoreImage
import CoreVideo
import Metal
import UIKit

final class PictureInPictureSubtitleComposer {
    private struct PoolKey: Equatable {
        let format: OSType
        let width: Int
        let height: Int
    }

    private struct OverlayKey: Equatable {
        let text: String
        let width: Int
        let height: Int
        let bold: Bool
    }

    private struct MetalOverlay {
        let texture: MTLTexture
        let originX: Int
        let originY: Int
        let width: Int
        let height: Int
    }

    private struct YuvLayout {
        let lumaFormat: MTLPixelFormat
        let chromaFormat: MTLPixelFormat
        let yBlack: Float
        let ySpan: Float
        let cNeutral: Float
    }

    private struct BlendParams {
        var originX: Int32
        var originY: Int32
        var overlayWidth: Int32
        var overlayHeight: Int32
        var yBlack: Float
        var yWhite: Float
        var cNeutral: Float
    }

    private static let metalShaderSource = """
    #include <metal_stdlib>
    using namespace metal;

    struct BlendParams {
        int originX;
        int originY;
        int overlayWidth;
        int overlayHeight;
        float yBlack;
        float yWhite;
        float cNeutral;
    };

    kernel void composeSubtitleYuv(
        texture2d<float, access::read> inY [[texture(0)]],
        texture2d<float, access::read> inC [[texture(1)]],
        texture2d<float, access::read> overlay [[texture(2)]],
        texture2d<float, access::write> outY [[texture(3)]],
        texture2d<float, access::write> outC [[texture(4)]],
        constant BlendParams &p [[buffer(0)]],
        uint2 gid [[thread_position_in_grid]]
    ) {
        if (gid.x >= outC.get_width() || gid.y >= outC.get_height()) return;
        float alphaSum = 0.0;
        float count = 0.0;
        for (uint dy = 0; dy < 2; dy++) {
            for (uint dx = 0; dx < 2; dx++) {
                uint2 o = gid * 2 + uint2(dx, dy);
                if (o.x >= outY.get_width() || o.y >= outY.get_height()) continue;
                float4 srcY = inY.read(o);
                int ox = int(o.x) - p.originX;
                int oy = int(o.y) - p.originY;
                if (ox >= 0 && ox < p.overlayWidth && oy >= 0 && oy < p.overlayHeight) {
                    float4 ov = overlay.read(uint2(ox, oy));
                    if (ov.a > 0.0) {
                        // Premultiplied achromatic RGBA: ov.r == gray * ov.a
                        float targetY = p.yBlack * ov.a + ov.r * (p.yWhite - p.yBlack);
                        float blendedY = srcY.r * (1.0 - ov.a) + targetY;
                        outY.write(float4(blendedY, srcY.g, srcY.b, srcY.a), o);
                        alphaSum += ov.a;
                    } else {
                        outY.write(srcY, o);
                    }
                } else {
                    outY.write(srcY, o);
                }
                count += 1.0;
            }
        }
        float4 srcC = inC.read(gid);
        if (alphaSum > 0.0) {
            float avgAlpha = clamp(alphaSum / max(count, 1.0), 0.0, 1.0);
            float2 blendedC = mix(srcC.rg, float2(p.cNeutral), avgAlpha);
            outC.write(float4(blendedC, srcC.b, srcC.a), gid);
        } else {
            outC.write(srcC, gid);
        }
    }
    """

    private let device: MTLDevice? = MTLCreateSystemDefaultDevice()
    private var queue: MTLCommandQueue?
    private var yuvPipeline: MTLComputePipelineState?
    private var textureCache: CVMetalTextureCache?
    private var metalSetupFailed = false

    private lazy var context = CIContext(options: [.cacheIntermediates: false])
    private var pool: CVPixelBufferPool?
    private var poolKey: PoolKey?
    private var renderAsBGRA = false
    private var overlayKey: OverlayKey?
    private var metalOverlay: MetalOverlay?
    private var ciOverlayKey: OverlayKey?
    private var ciOverlay: CIImage?

    private static let maxFallbackOutputEdge: CGFloat = 1280

    func compose(_ buffer: CVPixelBuffer, text: String, bold: Bool) -> CVPixelBuffer? {
        let sourceWidth = CVPixelBufferGetWidth(buffer)
        let sourceHeight = CVPixelBufferGetHeight(buffer)
        guard sourceWidth > 0, sourceHeight > 0 else { return nil }

        if let composed = composeWithMetal(buffer, width: sourceWidth, height: sourceHeight, text: text, bold: bold) {
            return composed
        }
        return composeWithCoreImage(buffer, sourceWidth: sourceWidth, sourceHeight: sourceHeight, text: text, bold: bold)
    }

    private func composeWithMetal(
        _ source: CVPixelBuffer,
        width: Int,
        height: Int,
        text: String,
        bold: Bool
    ) -> CVPixelBuffer? {
        guard CVPixelBufferGetPlaneCount(source) == 2,
              let layout = Self.yuvLayout(for: CVPixelBufferGetPixelFormatType(source)),
              prepareMetal(),
              let queue,
              let yuvPipeline,
              let textureCache,
              let overlay = metalOverlayImage(text: text, width: width, height: height, bold: bold) else {
            return nil
        }

        let format = CVPixelBufferGetPixelFormatType(source)
        guard let output = makeBuffer(format: format, width: width, height: height) else { return nil }
        CVBufferPropagateAttachments(source, output)

        guard let inY = makeTexture(source, plane: 0, format: layout.lumaFormat, cache: textureCache),
              let inC = makeTexture(source, plane: 1, format: layout.chromaFormat, cache: textureCache),
              let outY = makeTexture(output, plane: 0, format: layout.lumaFormat, cache: textureCache),
              let outC = makeTexture(output, plane: 1, format: layout.chromaFormat, cache: textureCache),
              let commandBuffer = queue.makeCommandBuffer(),
              let encoder = commandBuffer.makeComputeCommandEncoder() else {
            return nil
        }

        // Keep SDR reference white (~203 nits) on HDR buffers so subtitles never trigger
        // iOS EDR brightness pumping across the whole PiP window on cue changes.
        let whiteLevel = Self.subtitleWhiteLevel(of: source)
        var params = BlendParams(
            originX: Int32(overlay.originX),
            originY: Int32(overlay.originY),
            overlayWidth: Int32(overlay.width),
            overlayHeight: Int32(overlay.height),
            yBlack: layout.yBlack,
            yWhite: layout.yBlack + layout.ySpan * whiteLevel,
            cNeutral: layout.cNeutral
        )

        encoder.setComputePipelineState(yuvPipeline)
        encoder.setTexture(CVMetalTextureGetTexture(inY), index: 0)
        encoder.setTexture(CVMetalTextureGetTexture(inC), index: 1)
        encoder.setTexture(overlay.texture, index: 2)
        encoder.setTexture(CVMetalTextureGetTexture(outY), index: 3)
        encoder.setTexture(CVMetalTextureGetTexture(outC), index: 4)
        encoder.setBytes(&params, length: MemoryLayout<BlendParams>.stride, index: 0)

        let chromaWidth = CVPixelBufferGetWidthOfPlane(output, 1)
        let chromaHeight = CVPixelBufferGetHeightOfPlane(output, 1)
        let threads = MTLSize(width: 16, height: 16, depth: 1)
        let groups = MTLSize(
            width: (chromaWidth + threads.width - 1) / threads.width,
            height: (chromaHeight + threads.height - 1) / threads.height,
            depth: 1
        )
        encoder.dispatchThreadgroups(groups, threadsPerThreadgroup: threads)
        encoder.endEncoding()
        commandBuffer.commit()
        commandBuffer.waitUntilCompleted()
        return commandBuffer.status == .completed ? output : nil
    }

    private func prepareMetal() -> Bool {
        if yuvPipeline != nil { return true }
        guard !metalSetupFailed, let device else { return false }
        do {
            let library = try device.makeLibrary(source: Self.metalShaderSource, options: nil)
            guard let function = library.makeFunction(name: "composeSubtitleYuv") else {
                metalSetupFailed = true
                return false
            }
            yuvPipeline = try device.makeComputePipelineState(function: function)
            queue = device.makeCommandQueue()
            var cache: CVMetalTextureCache?
            CVMetalTextureCacheCreate(kCFAllocatorDefault, nil, device, nil, &cache)
            textureCache = cache
        } catch {
            metalSetupFailed = true
            return false
        }
        guard queue != nil, textureCache != nil else {
            metalSetupFailed = true
            return false
        }
        return true
    }

    private func makeTexture(
        _ buffer: CVPixelBuffer,
        plane: Int,
        format: MTLPixelFormat,
        cache: CVMetalTextureCache
    ) -> CVMetalTexture? {
        var texture: CVMetalTexture?
        let status = CVMetalTextureCacheCreateTextureFromImage(
            kCFAllocatorDefault,
            cache,
            buffer,
            nil,
            format,
            CVPixelBufferGetWidthOfPlane(buffer, plane),
            CVPixelBufferGetHeightOfPlane(buffer, plane),
            plane,
            &texture
        )
        return status == kCVReturnSuccess ? texture : nil
    }

    private static func yuvLayout(for format: OSType) -> YuvLayout? {
        switch format {
        case kCVPixelFormatType_420YpCbCr10BiPlanarVideoRange:
            let scale: Float = 64.0 / 65535.0
            return YuvLayout(
                lumaFormat: .r16Unorm,
                chromaFormat: .rg16Unorm,
                yBlack: 64.0 * scale,
                ySpan: 876.0 * scale,
                cNeutral: 512.0 * scale
            )
        case kCVPixelFormatType_420YpCbCr10BiPlanarFullRange:
            let scale: Float = 64.0 / 65535.0
            return YuvLayout(
                lumaFormat: .r16Unorm,
                chromaFormat: .rg16Unorm,
                yBlack: 0.0,
                ySpan: 1023.0 * scale,
                cNeutral: 512.0 * scale
            )
        case kCVPixelFormatType_420YpCbCr8BiPlanarVideoRange:
            return YuvLayout(
                lumaFormat: .r8Unorm,
                chromaFormat: .rg8Unorm,
                yBlack: 16.0 / 255.0,
                ySpan: 219.0 / 255.0,
                cNeutral: 128.0 / 255.0
            )
        case kCVPixelFormatType_420YpCbCr8BiPlanarFullRange:
            return YuvLayout(
                lumaFormat: .r8Unorm,
                chromaFormat: .rg8Unorm,
                yBlack: 0.0,
                ySpan: 1.0,
                cNeutral: 128.0 / 255.0
            )
        default:
            return nil
        }
    }

    private static func subtitleWhiteLevel(of buffer: CVPixelBuffer) -> Float {
        guard let transfer = CVBufferCopyAttachment(buffer, kCVImageBufferTransferFunctionKey, nil) else {
            return 1.0
        }
        if CFEqual(transfer, kCVImageBufferTransferFunction_SMPTE_ST_2084_PQ) {
            return 0.58 // ~203 nits SDR reference white in ST 2084 PQ
        }
        if CFEqual(transfer, kCVImageBufferTransferFunction_ITU_R_2100_HLG) {
            return 0.75 // ITU-R BT.2408 HLG reference white
        }
        return 1.0
    }

    private func metalOverlayImage(text: String, width: Int, height: Int, bold: Bool) -> MetalOverlay? {
        let key = OverlayKey(text: text, width: width, height: height, bold: bold)
        if key == overlayKey { return metalOverlay }
        overlayKey = key
        metalOverlay = drawMetalOverlay(text: text, width: width, height: height, bold: bold)
        return metalOverlay
    }

    private func drawMetalOverlay(text: String, width: Int, height: Int, bold: Bool) -> MetalOverlay? {
        guard let device,
              let cgImage = renderSubtitleCGImage(text: text, width: CGFloat(width), height: CGFloat(height), bold: bold) else {
            return nil
        }
        let texWidth = cgImage.width
        let texHeight = cgImage.height
        guard texWidth > 0, texHeight > 0 else { return nil }

        let bytesPerRow = texWidth * 4
        var pixels = [UInt8](repeating: 0, count: bytesPerRow * texHeight)
        let colorSpace = CGColorSpaceCreateDeviceRGB()
        let bitmapInfo = CGImageAlphaInfo.premultipliedLast.rawValue | CGBitmapInfo.byteOrder32Big.rawValue
        guard let cgContext = CGContext(
            data: &pixels,
            width: texWidth,
            height: texHeight,
            bitsPerComponent: 8,
            bytesPerRow: bytesPerRow,
            space: colorSpace,
            bitmapInfo: bitmapInfo
        ) else {
            return nil
        }
        cgContext.draw(cgImage, in: CGRect(x: 0, y: 0, width: texWidth, height: texHeight))

        let descriptor = MTLTextureDescriptor.texture2DDescriptor(
            pixelFormat: .rgba8Unorm,
            width: texWidth,
            height: texHeight,
            mipmapped: false
        )
        descriptor.usage = .shaderRead
        guard let texture = device.makeTexture(descriptor: descriptor) else { return nil }
        texture.replace(
            region: MTLRegionMake2D(0, 0, texWidth, texHeight),
            mipmapLevel: 0,
            withBytes: pixels,
            bytesPerRow: bytesPerRow
        )

        let originX = max(0, (width - texWidth) / 2)
        let bottomMargin = Int((CGFloat(height) * 0.06).rounded())
        let originY = max(0, height - bottomMargin - texHeight)
        return MetalOverlay(
            texture: texture,
            originX: originX,
            originY: originY,
            width: texWidth,
            height: texHeight
        )
    }

    private func composeWithCoreImage(
        _ buffer: CVPixelBuffer,
        sourceWidth: Int,
        sourceHeight: Int,
        text: String,
        bold: Bool
    ) -> CVPixelBuffer? {
        let scale = min(1, Self.maxFallbackOutputEdge / CGFloat(max(sourceWidth, sourceHeight)))
        let width = max(2, Int((CGFloat(sourceWidth) * scale).rounded()) & ~1)
        let height = max(2, Int((CGFloat(sourceHeight) * scale).rounded()) & ~1)
        guard let overlay = overlayImage(text: text, width: width, height: height, bold: bold) else {
            return nil
        }
        var base = CIImage(cvPixelBuffer: buffer)
        if scale < 1 {
            base = base.transformed(by: CGAffineTransform(
                scaleX: CGFloat(width) / CGFloat(sourceWidth),
                y: CGFloat(height) / CGFloat(sourceHeight)
            ))
        }
        let extent = CGRect(x: 0, y: 0, width: width, height: height)
        let composed = overlay.composited(over: base).cropped(to: extent)
        let hdrColorSpace = Self.hdrColorSpace(of: buffer)
        if hdrColorSpace != nil || !renderAsBGRA,
           let output = render(composed, extent: extent, like: buffer, bgra: false, hdrColorSpace: hdrColorSpace) {
            return output
        }
        guard hdrColorSpace == nil else { return nil }
        renderAsBGRA = true
        return render(composed, extent: extent, like: buffer, bgra: true, hdrColorSpace: nil)
    }

    private static func hdrColorSpace(of buffer: CVPixelBuffer) -> CGColorSpace? {
        guard let transfer = CVBufferCopyAttachment(buffer, kCVImageBufferTransferFunctionKey, nil) else {
            return nil
        }
        if CFEqual(transfer, kCVImageBufferTransferFunction_SMPTE_ST_2084_PQ) {
            return CGColorSpace(name: CGColorSpace.itur_2100_PQ)
        }
        if CFEqual(transfer, kCVImageBufferTransferFunction_ITU_R_2100_HLG) {
            return CGColorSpace(name: CGColorSpace.itur_2100_HLG)
        }
        return nil
    }

    private func render(
        _ image: CIImage,
        extent: CGRect,
        like source: CVPixelBuffer,
        bgra: Bool,
        hdrColorSpace: CGColorSpace?
    ) -> CVPixelBuffer? {
        let format = bgra ? kCVPixelFormatType_32BGRA : CVPixelBufferGetPixelFormatType(source)
        guard let output = makeBuffer(format: format, width: Int(extent.width), height: Int(extent.height)) else {
            return nil
        }
        if !bgra { CVBufferPropagateAttachments(source, output) }
        let destination = CIRenderDestination(pixelBuffer: output)
        if let colorSpace = hdrColorSpace
            ?? (bgra ? CGColorSpace(name: CGColorSpace.sRGB) : nil)
            ?? image.colorSpace
            ?? CGColorSpace(name: CGColorSpace.sRGB) {
            destination.colorSpace = colorSpace
        }
        do {
            try context.startTask(toRender: image, to: destination).waitUntilCompleted()
        } catch {
            return nil
        }
        if bgra {
            CVBufferSetAttachment(output, kCVImageBufferColorPrimariesKey, kCVImageBufferColorPrimaries_ITU_R_709_2, .shouldPropagate)
            CVBufferSetAttachment(output, kCVImageBufferTransferFunctionKey, kCVImageBufferTransferFunction_ITU_R_709_2, .shouldPropagate)
        }
        return output
    }

    private func makeBuffer(format: OSType, width: Int, height: Int) -> CVPixelBuffer? {
        let key = PoolKey(format: format, width: width, height: height)
        if key != poolKey {
            let attributes: [String: Any] = [
                kCVPixelBufferPixelFormatTypeKey as String: format,
                kCVPixelBufferWidthKey as String: width,
                kCVPixelBufferHeightKey as String: height,
                kCVPixelBufferIOSurfacePropertiesKey as String: [String: Any](),
                kCVPixelBufferMetalCompatibilityKey as String: true,
            ]
            let poolAttributes: [String: Any] = [kCVPixelBufferPoolMinimumBufferCountKey as String: 3]
            var newPool: CVPixelBufferPool?
            guard CVPixelBufferPoolCreate(kCFAllocatorDefault, poolAttributes as CFDictionary,
                                          attributes as CFDictionary, &newPool) == kCVReturnSuccess else {
                return nil
            }
            pool = newPool
            poolKey = key
        }
        guard let pool else { return nil }
        var buffer: CVPixelBuffer?
        guard CVPixelBufferPoolCreatePixelBuffer(kCFAllocatorDefault, pool, &buffer) == kCVReturnSuccess else {
            return nil
        }
        return buffer
    }

    private func overlayImage(text: String, width: Int, height: Int, bold: Bool) -> CIImage? {
        let key = OverlayKey(text: text, width: width, height: height, bold: bold)
        if key == ciOverlayKey { return ciOverlay }
        ciOverlayKey = key
        ciOverlay = drawOverlay(text: text, width: CGFloat(width), height: CGFloat(height), bold: bold)
        return ciOverlay
    }

    private func drawOverlay(text: String, width: CGFloat, height: CGFloat, bold: Bool) -> CIImage? {
        guard let cgImage = renderSubtitleCGImage(text: text, width: width, height: height, bold: bold) else {
            return nil
        }
        let x = ((width - CGFloat(cgImage.width)) / 2).rounded()
        let y = (height * 0.06).rounded()
        return CIImage(cgImage: cgImage).transformed(by: CGAffineTransform(translationX: x, y: y))
    }

    private func renderSubtitleCGImage(text: String, width: CGFloat, height: CGFloat, bold: Bool) -> CGImage? {
        let fontSize = max(height * 0.055, 12)
        let font = UIFont.systemFont(ofSize: fontSize, weight: bold ? .bold : .semibold)
        let paragraph = NSMutableParagraphStyle()
        paragraph.alignment = .center
        paragraph.lineBreakMode = .byWordWrapping
        let fill: [NSAttributedString.Key: Any] = [
            .font: font,
            .foregroundColor: UIColor.white,
            .paragraphStyle: paragraph,
        ]
        var stroke = fill
        stroke[.foregroundColor] = UIColor.clear
        stroke[.strokeColor] = UIColor.black
        stroke[.strokeWidth] = 16.0

        let maxWidth = width * 0.9
        let bounds = NSAttributedString(string: text, attributes: fill).boundingRect(
            with: CGSize(width: maxWidth, height: .greatestFiniteMagnitude),
            options: [.usesLineFragmentOrigin, .usesFontLeading],
            context: nil
        )
        let padding = fontSize * 0.3
        let imageSize = CGSize(width: ceil(bounds.width) + padding * 2, height: ceil(bounds.height) + padding * 2)
        guard imageSize.width > 0, imageSize.height > 0 else { return nil }

        let format = UIGraphicsImageRendererFormat()
        format.scale = 1
        format.opaque = false
        let image = UIGraphicsImageRenderer(size: imageSize, format: format).image { _ in
            let rect = CGRect(x: padding, y: padding, width: ceil(bounds.width), height: ceil(bounds.height))
            NSAttributedString(string: text, attributes: stroke).draw(with: rect,
                options: [.usesLineFragmentOrigin, .usesFontLeading], context: nil)
            NSAttributedString(string: text, attributes: fill).draw(with: rect,
                options: [.usesLineFragmentOrigin, .usesFontLeading], context: nil)
        }
        return image.cgImage
    }
}
