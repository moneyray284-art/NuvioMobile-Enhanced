import Foundation
import UIKit
import QuartzCore
import CoreVideo
import Metal

class MetalLayer: CAMetalLayer {
    weak var pictureInPictureSink: PlayerPictureInPictureController?
    private let pictureInPictureLock = NSLock()
    private var consumesVideo = false
    private var presentationGeneration: UInt = 0
    private var presentationObserver: (generation: UInt, callback: (TimeInterval) -> Void)?

    func observeNextPresentedDrawable(_ callback: @escaping (TimeInterval) -> Void) {
        pictureInPictureLock.lock()
        presentationGeneration &+= 1
        presentationObserver = (presentationGeneration, callback)
        pictureInPictureLock.unlock()
    }

    func cancelPresentationObserver() {
        pictureInPictureLock.lock()
        presentationGeneration &+= 1
        presentationObserver = nil
        pictureInPictureLock.unlock()
    }

    private func attachPresentationObserver(to drawable: CAMetalDrawable, generation: UInt?) {
        guard let generation else { return }
        pictureInPictureLock.lock()
        let observer = presentationObserver?.generation == generation ? presentationObserver : nil
        if observer != nil { presentationObserver = nil }
        pictureInPictureLock.unlock()
        if let observer {
            let notify: (TimeInterval) -> Void = { [weak self] time in
                DispatchQueue.main.async { [weak self] in
                    guard let self else { return }
                    self.pictureInPictureLock.lock()
                    let current = self.presentationGeneration == generation
                    self.pictureInPictureLock.unlock()
                    if current { observer.callback(time) }
                }
            }
#if targetEnvironment(simulator)
            notify(CACurrentMediaTime())
#else
            drawable.addPresentedHandler { notify($0.presentedTime) }
#endif
        }
    }

    @objc var nuvioPiPConsumesVideo: Bool {
        get {
            pictureInPictureLock.lock()
            defer { pictureInPictureLock.unlock() }
            return consumesVideo
        }
        set {
            pictureInPictureLock.lock()
            consumesVideo = newValue
            pictureInPictureLock.unlock()
        }
    }

    @objc func nuvioEnqueuePiPFrame(_ pixelBuffer: CVPixelBuffer, presentationTime: Double, isPictureInPictureFrame: Bool) {
        pictureInPictureSink?.submit(pixelBuffer, pts: presentationTime, isPictureInPictureFrame: isPictureInPictureFrame, doviMetadata: nil)
    }

    @objc func nuvioEnqueuePiPFrame(_ pixelBuffer: CVPixelBuffer, presentationTime: Double, isPictureInPictureFrame: Bool, doviMetadata: Data?) {
        pictureInPictureSink?.submit(pixelBuffer, pts: presentationTime, isPictureInPictureFrame: isPictureInPictureFrame, doviMetadata: doviMetadata)
    }

    var onDrawablePresented: ((CAMetalDrawable) -> Void)?

    var onRenderingSuspensionChanged: ((Bool, String) -> Void)?

    var isDrawableCaptureArmed: Bool {
        get {
            captureLock.lock()
            defer { captureLock.unlock() }
            return storedIsDrawableCaptureArmed
        }
        set {
            captureLock.lock()
            storedIsDrawableCaptureArmed = newValue
            captureLock.unlock()
        }
    }

    var capturesWithoutPresentation: Bool {
        get {
            captureLock.lock()
            defer { captureLock.unlock() }
            return storedCapturesWithoutPresentation
        }
        set {
            captureLock.lock()
            storedCapturesWithoutPresentation = newValue
            captureLock.unlock()
        }
    }

    private(set) var capturedDrawableCount: UInt64 = 0

    private(set) var nextDrawableCallCount: UInt64 = 0

    private var storedIsDrawableCaptureArmed = false
    private var storedCapturesWithoutPresentation = false
    private var pendingDrawable: CAMetalDrawable?
    private let captureLock = NSLock()

    private static let failureThresholdBeforeSuspension = 2
    private static let suspendedRetryInterval: CFTimeInterval = 1.0
    private static let suspendedIdleSleep: TimeInterval = 0.03

    private var isRenderingSuspended = false
    private var isSuspensionLatched = false
    private var consecutiveAcquisitionFailures = 0
    private var lastSuspendedProbeTime: CFTimeInterval = 0

    var isSuspended: Bool {
        captureLock.lock()
        defer { captureLock.unlock() }
        return isRenderingSuspended
    }

    private static let pendingConfigWaitTimeout: TimeInterval = 0.15

    private let propertyLock = NSLock()
    private let pendingConfigGroup = DispatchGroup()
    private var pendingMainConfigCount = 0
    private var pendingCriticalConfigCount = 0

    private var storedPreferredDrawableSize: CGSize?
    private var storedOnPreferredDrawableSizeRestored: ((CGSize, CGSize) -> Void)?

    private var desiredDrawableSize: CGSize?
    private var drawableSizeGeneration: UInt64 = 0
    private var desiredPixelFormat: MTLPixelFormat?
    private var pixelFormatGeneration: UInt64 = 0
    private var desiredColorspaceSet = false
    private var desiredColorspace: CGColorSpace?
    private var colorspaceGeneration: UInt64 = 0
    private var desiredFramebufferOnly: Bool?
    private var framebufferOnlyGeneration: UInt64 = 0
    private var desiredMaximumDrawableCount: Int?
    private var maximumDrawableCountGeneration: UInt64 = 0
    private var desiredDeviceSet = false
    private var desiredDevice: MTLDevice?
    private var deviceGeneration: UInt64 = 0
    private var desiredPresentsWithTransaction: Bool?
    private var presentsWithTransactionGeneration: UInt64 = 0
    private var desiredAllowsNextDrawableTimeout: Bool?
    private var allowsNextDrawableTimeoutGeneration: UInt64 = 0
    private var desiredIsOpaque: Bool?
    private var isOpaqueGeneration: UInt64 = 0
    private var desiredContentsScale: CGFloat?
    private var contentsScaleGeneration: UInt64 = 0
    private var desiredContentsGravity: CALayerContentsGravity?
    private var contentsGravityGeneration: UInt64 = 0
    private var desiredMagnificationFilter: CALayerContentsFilter?
    private var magnificationFilterGeneration: UInt64 = 0
    private var desiredMinificationFilter: CALayerContentsFilter?
    private var minificationFilterGeneration: UInt64 = 0
    private var desiredEdrMetadataSet = false
    private var desiredEdrMetadata: CAEDRMetadata?
    private var edrMetadataGeneration: UInt64 = 0
    private var desiredWantsExtendedDynamicRangeContent: Bool?
    private var wantsExtendedDynamicRangeContentGeneration: UInt64 = 0

    var preferredDrawableSize: CGSize? {
        get {
            propertyLock.lock()
            defer { propertyLock.unlock() }
            return storedPreferredDrawableSize
        }
        set {
            propertyLock.lock()
            storedPreferredDrawableSize = newValue
            propertyLock.unlock()
        }
    }

    var onPreferredDrawableSizeRestored: ((CGSize, CGSize) -> Void)? {
        get {
            propertyLock.lock()
            defer { propertyLock.unlock() }
            return storedOnPreferredDrawableSizeRestored
        }
        set {
            propertyLock.lock()
            storedOnPreferredDrawableSizeRestored = newValue
            propertyLock.unlock()
        }
    }

    private func applyOnMain(critical: Bool, _ change: @escaping () -> Void) {
        if Thread.isMainThread {
            change()
            return
        }
        propertyLock.lock()
        pendingMainConfigCount += 1
        if critical { pendingCriticalConfigCount += 1 }
        let group = pendingConfigGroup
        group.enter()
        propertyLock.unlock()

        DispatchQueue.main.async { [weak self] in
            defer {
                if let self {
                    self.propertyLock.lock()
                    self.pendingMainConfigCount = max(0, self.pendingMainConfigCount - 1)
                    if critical {
                        self.pendingCriticalConfigCount = max(0, self.pendingCriticalConfigCount - 1)
                    }
                    self.propertyLock.unlock()
                }
                group.leave()
            }
            CATransaction.begin()
            CATransaction.setDisableActions(true)
            change()
            CATransaction.commit()
        }
    }

    override var drawableSize: CGSize {
        get { return super.drawableSize }
        set {
            guard Int(newValue.width) > 1 && Int(newValue.height) > 1 else { return }
            propertyLock.lock()
            var target = newValue
            var restoredCallback: ((CGSize, CGSize) -> Void)?
            var preferredForCallback: CGSize?
            if let preferred = storedPreferredDrawableSize,
               newValue.width < preferred.width || newValue.height < preferred.height {
                target = preferred
                restoredCallback = storedOnPreferredDrawableSizeRestored
                preferredForCallback = preferred
            }
            let unchanged = !Thread.isMainThread && desiredDrawableSize == target
            if unchanged {
                propertyLock.unlock()
                if let restoredCallback, let preferredForCallback {
                    restoredCallback(newValue, preferredForCallback)
                }
                return
            }
            desiredDrawableSize = target
            drawableSizeGeneration &+= 1
            let generation = drawableSizeGeneration
            propertyLock.unlock()

            if let restoredCallback, let preferredForCallback {
                restoredCallback(newValue, preferredForCallback)
            }
            applyOnMain(critical: true) { [weak self] in
                guard let self else { return }
                self.propertyLock.lock()
                let isCurrent = self.drawableSizeGeneration == generation
                self.propertyLock.unlock()
                if isCurrent { self.setSuperDrawableSize(target) }
            }
        }
    }

    private func setSuperDrawableSize(_ value: CGSize) { super.drawableSize = value }
    private func setSuperPixelFormat(_ value: MTLPixelFormat) { super.pixelFormat = value }
    private func setSuperColorspace(_ value: CGColorSpace?) { super.colorspace = value }
    private func setSuperFramebufferOnly(_ value: Bool) { super.framebufferOnly = value }
    private func setSuperMaximumDrawableCount(_ value: Int) { super.maximumDrawableCount = value }
    private func setSuperDevice(_ value: MTLDevice?) { super.device = value }
    private func setSuperPresentsWithTransaction(_ value: Bool) { super.presentsWithTransaction = value }
    private func setSuperAllowsNextDrawableTimeout(_ value: Bool) { super.allowsNextDrawableTimeout = value }
    private func setSuperIsOpaque(_ value: Bool) { super.isOpaque = value }
    private func setSuperContentsScale(_ value: CGFloat) { super.contentsScale = value }
    private func setSuperContentsGravity(_ value: CALayerContentsGravity) { super.contentsGravity = value }
    private func setSuperMagnificationFilter(_ value: CALayerContentsFilter) { super.magnificationFilter = value }
    private func setSuperMinificationFilter(_ value: CALayerContentsFilter) { super.minificationFilter = value }
    private func setSuperEdrMetadata(_ value: CAEDRMetadata?) { super.edrMetadata = value }
    private func setSuperWantsExtendedDynamicRangeContent(_ value: Bool) { super.wantsExtendedDynamicRangeContent = value }

    override var pixelFormat: MTLPixelFormat {
        get { return super.pixelFormat }
        set {
            propertyLock.lock()
            if !Thread.isMainThread && desiredPixelFormat == newValue {
                propertyLock.unlock()
                return
            }
            desiredPixelFormat = newValue
            pixelFormatGeneration &+= 1
            let generation = pixelFormatGeneration
            propertyLock.unlock()

            applyOnMain(critical: true) { [weak self] in
                guard let self else { return }
                self.propertyLock.lock()
                let isCurrent = self.pixelFormatGeneration == generation
                self.propertyLock.unlock()
                if isCurrent { self.setSuperPixelFormat(newValue) }
            }
        }
    }

    override var colorspace: CGColorSpace? {
        get { return super.colorspace }
        set {
            propertyLock.lock()
            if !Thread.isMainThread && desiredColorspaceSet && desiredColorspace == newValue {
                propertyLock.unlock()
                return
            }
            desiredColorspaceSet = true
            desiredColorspace = newValue
            colorspaceGeneration &+= 1
            let generation = colorspaceGeneration
            propertyLock.unlock()

            applyOnMain(critical: false) { [weak self] in
                guard let self else { return }
                self.propertyLock.lock()
                let isCurrent = self.colorspaceGeneration == generation
                self.propertyLock.unlock()
                if isCurrent { self.setSuperColorspace(newValue) }
            }
        }
    }

    override var framebufferOnly: Bool {
        get { return super.framebufferOnly }
        set {
            propertyLock.lock()
            if !Thread.isMainThread && desiredFramebufferOnly == newValue {
                propertyLock.unlock()
                return
            }
            desiredFramebufferOnly = newValue
            framebufferOnlyGeneration &+= 1
            let generation = framebufferOnlyGeneration
            propertyLock.unlock()

            applyOnMain(critical: true) { [weak self] in
                guard let self else { return }
                self.propertyLock.lock()
                let isCurrent = self.framebufferOnlyGeneration == generation
                self.propertyLock.unlock()
                if isCurrent { self.setSuperFramebufferOnly(newValue) }
            }
        }
    }

    override var maximumDrawableCount: Int {
        get { return super.maximumDrawableCount }
        set {
            propertyLock.lock()
            if !Thread.isMainThread && desiredMaximumDrawableCount == newValue {
                propertyLock.unlock()
                return
            }
            desiredMaximumDrawableCount = newValue
            maximumDrawableCountGeneration &+= 1
            let generation = maximumDrawableCountGeneration
            propertyLock.unlock()

            applyOnMain(critical: true) { [weak self] in
                guard let self else { return }
                self.propertyLock.lock()
                let isCurrent = self.maximumDrawableCountGeneration == generation
                self.propertyLock.unlock()
                if isCurrent { self.setSuperMaximumDrawableCount(newValue) }
            }
        }
    }

    override var device: MTLDevice? {
        get { return super.device }
        set {
            propertyLock.lock()
            if !Thread.isMainThread && desiredDeviceSet && desiredDevice === newValue {
                propertyLock.unlock()
                return
            }
            desiredDeviceSet = true
            desiredDevice = newValue
            deviceGeneration &+= 1
            let generation = deviceGeneration
            propertyLock.unlock()

            applyOnMain(critical: true) { [weak self] in
                guard let self else { return }
                self.propertyLock.lock()
                let isCurrent = self.deviceGeneration == generation
                self.propertyLock.unlock()
                if isCurrent { self.setSuperDevice(newValue) }
            }
        }
    }

    override var presentsWithTransaction: Bool {
        get { return super.presentsWithTransaction }
        set {
            propertyLock.lock()
            if !Thread.isMainThread && desiredPresentsWithTransaction == newValue {
                propertyLock.unlock()
                return
            }
            desiredPresentsWithTransaction = newValue
            presentsWithTransactionGeneration &+= 1
            let generation = presentsWithTransactionGeneration
            propertyLock.unlock()

            applyOnMain(critical: false) { [weak self] in
                guard let self else { return }
                self.propertyLock.lock()
                let isCurrent = self.presentsWithTransactionGeneration == generation
                self.propertyLock.unlock()
                if isCurrent { self.setSuperPresentsWithTransaction(newValue) }
            }
        }
    }

    override var allowsNextDrawableTimeout: Bool {
        get { return super.allowsNextDrawableTimeout }
        set {
            propertyLock.lock()
            if !Thread.isMainThread && desiredAllowsNextDrawableTimeout == newValue {
                propertyLock.unlock()
                return
            }
            desiredAllowsNextDrawableTimeout = newValue
            allowsNextDrawableTimeoutGeneration &+= 1
            let generation = allowsNextDrawableTimeoutGeneration
            propertyLock.unlock()

            applyOnMain(critical: false) { [weak self] in
                guard let self else { return }
                self.propertyLock.lock()
                let isCurrent = self.allowsNextDrawableTimeoutGeneration == generation
                self.propertyLock.unlock()
                if isCurrent { self.setSuperAllowsNextDrawableTimeout(newValue) }
            }
        }
    }

    override var isOpaque: Bool {
        get { return super.isOpaque }
        set {
            propertyLock.lock()
            if !Thread.isMainThread && desiredIsOpaque == newValue {
                propertyLock.unlock()
                return
            }
            desiredIsOpaque = newValue
            isOpaqueGeneration &+= 1
            let generation = isOpaqueGeneration
            propertyLock.unlock()

            applyOnMain(critical: false) { [weak self] in
                guard let self else { return }
                self.propertyLock.lock()
                let isCurrent = self.isOpaqueGeneration == generation
                self.propertyLock.unlock()
                if isCurrent { self.setSuperIsOpaque(newValue) }
            }
        }
    }

    override var contentsScale: CGFloat {
        get { return super.contentsScale }
        set {
            propertyLock.lock()
            if !Thread.isMainThread && desiredContentsScale == newValue {
                propertyLock.unlock()
                return
            }
            desiredContentsScale = newValue
            contentsScaleGeneration &+= 1
            let generation = contentsScaleGeneration
            propertyLock.unlock()

            applyOnMain(critical: false) { [weak self] in
                guard let self else { return }
                self.propertyLock.lock()
                let isCurrent = self.contentsScaleGeneration == generation
                self.propertyLock.unlock()
                if isCurrent { self.setSuperContentsScale(newValue) }
            }
        }
    }

    /// Used instead of `contentsGravity` while set, whatever the renderer asks for. Only for the main thread.
    var heldContentsGravity: CALayerContentsGravity? {
        didSet {
            propertyLock.lock()
            let gravity = heldContentsGravity ?? desiredContentsGravity ?? .resize
            propertyLock.unlock()
            CATransaction.begin()
            CATransaction.setDisableActions(true)
            setSuperContentsGravity(gravity)
            CATransaction.commit()
        }
    }

    override var contentsGravity: CALayerContentsGravity {
        get { return super.contentsGravity }
        set {
            propertyLock.lock()
            if !Thread.isMainThread && desiredContentsGravity == newValue {
                propertyLock.unlock()
                return
            }
            desiredContentsGravity = newValue
            contentsGravityGeneration &+= 1
            let generation = contentsGravityGeneration
            propertyLock.unlock()

            applyOnMain(critical: false) { [weak self] in
                guard let self else { return }
                self.propertyLock.lock()
                let isCurrent = self.contentsGravityGeneration == generation
                self.propertyLock.unlock()
                if isCurrent, self.heldContentsGravity == nil { self.setSuperContentsGravity(newValue) }
            }
        }
    }

    override var magnificationFilter: CALayerContentsFilter {
        get { return super.magnificationFilter }
        set {
            propertyLock.lock()
            if !Thread.isMainThread && desiredMagnificationFilter == newValue {
                propertyLock.unlock()
                return
            }
            desiredMagnificationFilter = newValue
            magnificationFilterGeneration &+= 1
            let generation = magnificationFilterGeneration
            propertyLock.unlock()

            applyOnMain(critical: false) { [weak self] in
                guard let self else { return }
                self.propertyLock.lock()
                let isCurrent = self.magnificationFilterGeneration == generation
                self.propertyLock.unlock()
                if isCurrent { self.setSuperMagnificationFilter(newValue) }
            }
        }
    }

    override var minificationFilter: CALayerContentsFilter {
        get { return super.minificationFilter }
        set {
            propertyLock.lock()
            if !Thread.isMainThread && desiredMinificationFilter == newValue {
                propertyLock.unlock()
                return
            }
            desiredMinificationFilter = newValue
            minificationFilterGeneration &+= 1
            let generation = minificationFilterGeneration
            propertyLock.unlock()

            applyOnMain(critical: false) { [weak self] in
                guard let self else { return }
                self.propertyLock.lock()
                let isCurrent = self.minificationFilterGeneration == generation
                self.propertyLock.unlock()
                if isCurrent { self.setSuperMinificationFilter(newValue) }
            }
        }
    }

    override var edrMetadata: CAEDRMetadata? {
        get { return super.edrMetadata }
        set {
            propertyLock.lock()
            if !Thread.isMainThread && desiredEdrMetadataSet && desiredEdrMetadata == newValue {
                propertyLock.unlock()
                return
            }
            desiredEdrMetadataSet = true
            desiredEdrMetadata = newValue
            edrMetadataGeneration &+= 1
            let generation = edrMetadataGeneration
            propertyLock.unlock()

            applyOnMain(critical: false) { [weak self] in
                guard let self else { return }
                self.propertyLock.lock()
                let isCurrent = self.edrMetadataGeneration == generation
                self.propertyLock.unlock()
                if isCurrent { self.setSuperEdrMetadata(newValue) }
            }
        }
    }

    override var wantsExtendedDynamicRangeContent: Bool {
        get { return super.wantsExtendedDynamicRangeContent }
        set {
            propertyLock.lock()
            if !Thread.isMainThread && desiredWantsExtendedDynamicRangeContent == newValue {
                propertyLock.unlock()
                return
            }
            desiredWantsExtendedDynamicRangeContent = newValue
            wantsExtendedDynamicRangeContentGeneration &+= 1
            let generation = wantsExtendedDynamicRangeContentGeneration
            propertyLock.unlock()

            applyOnMain(critical: false) { [weak self] in
                guard let self else { return }
                self.propertyLock.lock()
                let isCurrent = self.wantsExtendedDynamicRangeContentGeneration == generation
                self.propertyLock.unlock()
                if isCurrent { self.setSuperWantsExtendedDynamicRangeContent(newValue) }
            }
        }
    }

    func setRenderingSuspended(_ suspended: Bool, reason: String) {
        captureLock.lock()
        let changed = isRenderingSuspended != suspended
        isRenderingSuspended = suspended
        isSuspensionLatched = suspended
        consecutiveAcquisitionFailures = 0
        lastSuspendedProbeTime = suspended ? CACurrentMediaTime() : 0
        let stale = pendingDrawable
        pendingDrawable = nil
        captureLock.unlock()

        withExtendedLifetime(stale) {}

        if changed { onRenderingSuspensionChanged?(suspended, reason) }
    }

    func releasePendingDrawable() {
        captureLock.lock()
        let stale = pendingDrawable
        pendingDrawable = nil
        captureLock.unlock()
        withExtendedLifetime(stale) {}
    }

    override func nextDrawable() -> CAMetalDrawable? {
        captureLock.lock()
        nextDrawableCallCount &+= 1
        if isRenderingSuspended {
            let now = CACurrentMediaTime()
            let shouldProbe = now - lastSuspendedProbeTime >= Self.suspendedRetryInterval
            if shouldProbe {
                lastSuspendedProbeTime = now
            }
            let stale = pendingDrawable
            pendingDrawable = nil
            captureLock.unlock()
            withExtendedLifetime(stale) {}

            guard shouldProbe else {
                Thread.sleep(forTimeInterval: Self.suspendedIdleSleep)
                return nil
            }
        } else {
            captureLock.unlock()
        }

        if !Thread.isMainThread {
            propertyLock.lock()
            let hasPendingConfig = pendingMainConfigCount > 0
            propertyLock.unlock()
            if hasPendingConfig {
                _ = pendingConfigGroup.wait(timeout: .now() + Self.pendingConfigWaitTimeout)
                propertyLock.lock()
                let stillPendingCritical = pendingCriticalConfigCount > 0
                propertyLock.unlock()
                if stillPendingCritical {
                    return nil
                }
            }
        }

        pictureInPictureLock.lock()
        let observerGeneration = presentationObserver?.generation
        pictureInPictureLock.unlock()
        let drawable = super.nextDrawable()
        if let drawable { attachPresentationObserver(to: drawable, generation: observerGeneration) }
        let acquisitionFailed = drawable == nil

        captureLock.lock()
        var didSuspend = false
        var didResume = false
        if acquisitionFailed {
            consecutiveAcquisitionFailures += 1
            if !isRenderingSuspended &&
                consecutiveAcquisitionFailures >= Self.failureThresholdBeforeSuspension {
                isRenderingSuspended = true
                lastSuspendedProbeTime = CACurrentMediaTime()
                didSuspend = true
            }
        } else {
            consecutiveAcquisitionFailures = 0
            if isRenderingSuspended && !isSuspensionLatched {
                isRenderingSuspended = false
                lastSuspendedProbeTime = 0
                didResume = true
            }
        }

        let suspendedNow = isRenderingSuspended
        let armed = storedIsDrawableCaptureArmed
        let handler = onDrawablePresented
        let deferred = storedCapturesWithoutPresentation && !suspendedNow
        let previous = pendingDrawable
        pendingDrawable = deferred ? drawable : nil
        captureLock.unlock()

        if didSuspend { onRenderingSuspensionChanged?(true, "drawable-acquisition-stalled") }
        if didResume { onRenderingSuspensionChanged?(false, "drawable-acquired") }

        guard !suspendedNow else { return drawable }

        guard armed, let drawable, let handler else { return drawable }

        if deferred {
            if let previous {
                captureLock.lock()
                capturedDrawableCount &+= 1
                captureLock.unlock()
                handler(previous)
            }
            return drawable
        }

#if !targetEnvironment(simulator)
        drawable.addPresentedHandler { [weak self] _ in
            guard let self else { return }
            self.captureLock.lock()
            self.capturedDrawableCount &+= 1
            self.captureLock.unlock()
            handler(drawable)
        }
#endif

        return drawable
    }
}
