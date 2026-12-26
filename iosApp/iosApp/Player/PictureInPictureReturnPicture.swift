import AVFoundation
import UIKit

/// How much larger the player shows a picture than Picture in Picture does, which always shows all of it.
enum PictureInPictureReturnScale {
    /// `resizeMode` and `zoom` are what the player was given in `setResize` and `setVideoZoom`.
    static func scale(picture: CGSize, screen: CGSize, resizeMode: Int, zoom: Double) -> CGSize {
        guard picture.width > 0, picture.height > 0, screen.width > 0, screen.height > 0 else {
            return CGSize(width: 1, height: 1)
        }
        let fit = min(screen.width / picture.width, screen.height / picture.height)
        let horizontal = screen.width / (picture.width * fit)
        let vertical = screen.height / (picture.height * fit)
        switch resizeMode {
        case 1: // Fill. mpv leaves the zoom out when it doesn't keep the aspect ratio.
            return CGSize(width: horizontal, height: vertical)
        case 2: // Zoom
            let larger = max(horizontal, vertical) * zoom
            return CGSize(width: larger, height: larger)
        default: // Fit
            return CGSize(width: zoom, height: zoom)
        }
    }
}

/// The film on its way back from Picture in Picture. It lies over the player's own picture, in the place and size in
/// which Picture in Picture leaves it, so the screen isn't black while the player's picture is on its way. Then it
/// grows to the size of that picture and makes way for it.
final class PictureInPictureReturnPicture {
    private static let growDuration: TimeInterval = 0.3
    private static let fadeDuration: TimeInterval = 0.12
    /// Not quite 1: a layer that hides the player's picture completely can leave it without a picture to show for a
    /// moment once it is gone.
    private static let opacity: Float = 0.995

    let pictureSize: CGSize
    /// Takes the next picture of the film. Called where the pictures for Picture in Picture are made.
    let enqueue: (CMSampleBuffer) -> Void
    private(set) var isLeaving = false
    private let layer: AVSampleBufferDisplayLayer

    /// Nil when the size of the picture isn't known.
    init?(sample: CMSampleBuffer) {
        guard let format = CMSampleBufferGetFormatDescription(sample) else { return nil }
        let size = CMVideoFormatDescriptionGetPresentationDimensions(
            format, usePixelAspectRatio: true, useCleanAperture: true)
        guard size.width > 0, size.height > 0 else { return nil }
        let layer = AVSampleBufferDisplayLayer()
        self.layer = layer
        pictureSize = size
        layer.videoGravity = .resizeAspect
        layer.backgroundColor = UIColor.black.cgColor
        layer.opacity = Self.opacity
        if #available(iOS 17.0, *) {
            let renderer = layer.sampleBufferRenderer
            enqueue = { sample in
                if renderer.status == .failed { renderer.flush() }
                if renderer.isReadyForMoreMediaData { renderer.enqueue(sample) }
            }
        } else {
            enqueue = { sample in
                if layer.status == .failed { layer.flush() }
                if layer.isReadyForMoreMediaData { layer.enqueue(sample) }
            }
        }
    }

    func place(over superlayer: CALayer, size: CGSize) {
        CATransaction.begin()
        CATransaction.setDisableActions(true)
        setSize(size)
        superlayer.addSublayer(layer)
        CATransaction.commit()
    }

    /// `scale` is how much larger the player shows the picture on a screen of `size`. False when nothing changed.
    func layout(size: CGSize, scale: CGSize) -> Bool {
        guard layer.bounds.size != size else { return false }
        CATransaction.begin()
        CATransaction.setDisableActions(true)
        setSize(size)
        if isLeaving {
            // It was growing to the size it would have had on the old screen.
            layer.removeAnimation(forKey: "grow")
            layer.transform = CATransform3DMakeScale(scale.width, scale.height, 1)
        }
        CATransaction.commit()
        return true
    }

    /// Grows by `scale`, fades out over the player's picture, which is that large, and calls `completion`.
    func leave(growingBy scale: CGSize, completion: @escaping () -> Void) {
        guard !isLeaving else { return }
        isLeaving = true
        let grows = abs(scale.width - 1) > 0.001 || abs(scale.height - 1) > 0.001
        let growDuration = grows ? Self.growDuration : 0
        let target = CATransform3DMakeScale(scale.width, scale.height, 1)

        CATransaction.begin()
        CATransaction.setDisableActions(true)
        CATransaction.setCompletionBlock(completion)
        if grows {
            let grow = CABasicAnimation(keyPath: "transform")
            grow.fromValue = NSValue(caTransform3D: CATransform3DIdentity)
            grow.toValue = NSValue(caTransform3D: target)
            grow.duration = growDuration
            grow.timingFunction = CAMediaTimingFunction(name: .easeInEaseOut)
            layer.transform = target
            layer.add(grow, forKey: "grow")
        }
        let fade = CABasicAnimation(keyPath: "opacity")
        fade.fromValue = Self.opacity
        fade.toValue = 0
        fade.beginTime = layer.convertTime(CACurrentMediaTime(), from: nil) + growDuration
        fade.duration = Self.fadeDuration
        fade.fillMode = .backwards
        layer.opacity = 0
        layer.add(fade, forKey: "fade")
        CATransaction.commit()
    }

    func remove() {
        CATransaction.begin()
        CATransaction.setDisableActions(true)
        layer.removeAllAnimations()
        layer.removeFromSuperlayer()
        CATransaction.commit()
    }

    private func setSize(_ size: CGSize) {
        layer.bounds = CGRect(origin: .zero, size: size)
        layer.position = CGPoint(x: size.width / 2, y: size.height / 2)
    }
}
