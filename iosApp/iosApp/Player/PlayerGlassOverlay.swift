import UIKit

/// Native iOS glass backing layer mounted inside `PlayerHostViewController` right above the
/// `MPVPlayerViewController` Metal video view and beneath Compose's transparent HUD overlay.
///
/// On iOS 26+, each registered player control / panel / badge pill renders using Apple's real
/// `UIGlassEffect` inside a `UIGlassContainerEffect`, automatically adapting to video luminance,
/// HDR/Dolby Vision frames, system Clear <-> Tinted glass, and Reduce Transparency.
/// On iOS 18 and earlier, it falls back to `UIBlurEffect(style: .systemUltraThinMaterialDark)`.
final class PlayerGlassOverlayView: UIView {

    struct RegionSpec: Equatable {
        let frame: CGRect
        let topLeftRadius: CGFloat
        let topRightRadius: CGFloat
        let bottomLeftRadius: CGFloat
        let bottomRightRadius: CGFloat
        let tintRed: CGFloat
        let tintGreen: CGFloat
        let tintBlue: CGFloat
        let tintAlpha: CGFloat
        let alpha: CGFloat

        func hasSameTint(as other: RegionSpec) -> Bool {
            abs(tintRed - other.tintRed) < 0.004 &&
                abs(tintGreen - other.tintGreen) < 0.004 &&
                abs(tintBlue - other.tintBlue) < 0.004 &&
                abs(tintAlpha - other.tintAlpha) < 0.004
        }

        private var effectiveCorners: (tl: CGFloat, tr: CGFloat, bl: CGFloat, br: CGFloat, isCapsule: Bool) {
            let maxRadius = min(frame.width, frame.height) / 2
            let tl = min(max(topLeftRadius, 0), maxRadius)
            let tr = min(max(topRightRadius, 0), maxRadius)
            let bl = min(max(bottomLeftRadius, 0), maxRadius)
            let br = min(max(bottomRightRadius, 0), maxRadius)
            let allEqual = abs(tl - tr) < 0.5 && abs(tl - bl) < 0.5 && abs(tl - br) < 0.5
            let isCapsule = allEqual && maxRadius > 0 && tl >= maxRadius - 0.5
            return (tl, tr, bl, br, isCapsule)
        }

        func hasSameCornerStyle(as other: RegionSpec) -> Bool {
            let lhs = effectiveCorners
            let rhs = other.effectiveCorners
            if lhs.isCapsule && rhs.isCapsule { return true }
            if lhs.isCapsule != rhs.isCapsule { return false }
            return abs(lhs.tl - rhs.tl) < 0.25 &&
                abs(lhs.tr - rhs.tr) < 0.25 &&
                abs(lhs.bl - rhs.bl) < 0.25 &&
                abs(lhs.br - rhs.br) < 0.25
        }

        /// Dense dark overlays (side panels, menus, modals) are mounted outside the HUD
        /// `UIGlassContainerEffect` so they never liquid-merge with nearby fading control pills
        /// and always layer cleanly above HUD controls. Luminous light-tinted HUD buttons (e.g.
        /// Play/Pause) stay inside the HUD `UIGlassContainerEffect`.
        var isDarkDenseTint: Bool {
            let luminance = 0.2126 * tintRed + 0.7152 * tintGreen + 0.0722 * tintBlue
            return tintAlpha > 0.12 && luminance < 0.35
        }

        var isPanelSurface: Bool {
            isDarkDenseTint
        }
    }

    private final class RegionEntry {
        enum VisualState {
            case materialized
            case dematerialized
        }

        let effectView: UIVisualEffectView
        let fallbackTintView: UIView?
        var isPanelSurface: Bool
        var spec: RegionSpec
        var visualState: VisualState

        init(
            effectView: UIVisualEffectView,
            fallbackTintView: UIView?,
            isPanelSurface: Bool,
            spec: RegionSpec,
            visualState: VisualState
        ) {
            self.effectView = effectView
            self.fallbackTintView = fallbackTintView
            self.isPanelSurface = isPanelSurface
            self.spec = spec
            self.visualState = visualState
        }
    }

    private final class DematerializingEntry {
        let effectView: UIVisualEffectView

        init(effectView: UIVisualEffectView) {
            self.effectView = effectView
        }

        func cancel() {
            effectView.layer.removeAllAnimations()
            effectView.effect = nil
            effectView.removeFromSuperview()
        }
    }

    /// Darkens the video behind the controls. Kept below the glass, which would look dull under it.
    private final class ShadeView: UIView {
        override class var layerClass: AnyClass { CAGradientLayer.self }

        func update(topAlpha: CGFloat, bottomAlpha: CGFloat) {
            (layer as? CAGradientLayer)?.colors = [
                UIColor.black.withAlphaComponent(topAlpha).cgColor,
                UIColor.black.withAlphaComponent(bottomAlpha).cgColor,
            ]
        }
    }

    private var shades: [Int32: ShadeView] = [:]
    private var glassContainerView: UIVisualEffectView?
    private let panelContainerView: UIView = {
        let view = UIView()
        view.backgroundColor = .clear
        view.isUserInteractionEnabled = false
        view.autoresizingMask = [.flexibleWidth, .flexibleHeight]
        return view
    }()
    private var entries: [Int32: RegionEntry] = [:]
    private var dematerializingEntries: [DematerializingEntry] = []

    deinit {
        for pending in dematerializingEntries {
            pending.cancel()
        }
    }

    override init(frame: CGRect) {
        super.init(frame: frame)
        backgroundColor = .clear
        isUserInteractionEnabled = false
        overrideUserInterfaceStyle = .dark
        clipsToBounds = true

        if #available(iOS 26.0, *) {
            let containerEffect = UIGlassContainerEffect()
            containerEffect.spacing = 12
            let container = UIVisualEffectView(effect: containerEffect)
            container.frame = bounds
            container.autoresizingMask = [.flexibleWidth, .flexibleHeight]
            container.isUserInteractionEnabled = false
            container.isHidden = true
            addSubview(container)
            glassContainerView = container
        }

        panelContainerView.frame = bounds
        panelContainerView.isHidden = true
        addSubview(panelContainerView)
    }

    @available(*, unavailable)
    required init?(coder: NSCoder) {
        fatalError("init(coder:) has not been implemented")
    }

    func setRegion(id: Int32, spec: RegionSpec) {
        guard spec.frame.width > 0.5,
              spec.frame.height > 0.5,
              spec.alpha > 0.001,
              spec.frame.origin.x.isFinite,
              spec.frame.origin.y.isFinite,
              spec.frame.width.isFinite,
              spec.frame.height.isFinite
        else {
            removeRegion(id: id)
            return
        }

        if let existing = entries[id] {
            if existing.spec == spec { return }
            let previous = existing.spec
            existing.spec = spec
            updateEntry(existing, previous: previous, next: spec)
            return
        }

        let entry = makeEntry(for: spec)
        entries[id] = entry
        mountEffectView(entry.effectView, isPanelSurface: entry.isPanelSurface)

        if #available(iOS 26.0, *) {
            // Commit initial frame & cornerConfiguration before animating UIGlassEffect so UIKit
            // doesn't snap geometry on the first frame.
            UIView.performWithoutAnimation {
                entry.effectView.layoutIfNeeded()
            }
            // Drive materialization with a single CoreAnimation transition rather than scrubbing a
            // paused UIViewPropertyAnimator on every Compose frame (which saturates RenderServer
            // over live MoltenVK video when sliding full-height panels or fading 10+ HUD pills).
            let targetEffect = makeGlassEffect(for: spec)
            let duration: TimeInterval = entry.isPanelSurface ? 0.22 : 0.18
            entry.visualState = .materialized
            UIView.animate(
                withDuration: duration,
                delay: 0,
                options: [.beginFromCurrentState, .allowUserInteraction, .curveEaseOut]
            ) { [weak view = entry.effectView] in
                view?.effect = targetEffect
            }
        } else {
            if spec.alpha >= 0.99 {
                entry.effectView.alpha = 0
                UIView.animate(
                    withDuration: 0.14,
                    delay: 0,
                    options: [.beginFromCurrentState, .allowUserInteraction]
                ) {
                    entry.effectView.alpha = spec.alpha
                }
            } else {
                entry.effectView.alpha = spec.alpha
            }
        }
    }

    func removeRegion(id: Int32) {
        guard let entry = entries.removeValue(forKey: id) else { return }
        if #available(iOS 26.0, *) {
            let view = entry.effectView
            let alreadyFinishedFadeOut = entry.visualState == .dematerialized && entry.spec.alpha <= 0.15
            if !alreadyFinishedFadeOut && entry.spec.alpha > 0.05 {
                // Continue from the current presentation state without resetting view.effect back
                // to a full UIGlassEffect (which would flash 100% glass on mid-fade cancel).
                let remainingDuration = max(0.05, min(0.12, 0.12 * Double(entry.spec.alpha)))
                let pending = DematerializingEntry(effectView: view)
                dematerializingEntries.append(pending)
                UIView.animate(
                    withDuration: remainingDuration,
                    delay: 0,
                    options: [.beginFromCurrentState, .allowUserInteraction, .curveEaseOut]
                ) {
                    view.effect = nil
                } completion: { [weak self, weak pending] _ in
                    guard let self, let pending else { return }
                    self.finishDematerializing(pending)
                }
                return
            }
            view.layer.removeAllAnimations()
            view.effect = nil
        }
        entry.effectView.removeFromSuperview()
        updateContainerVisibility()
    }

    func setShade(id: Int32, frame: CGRect, topAlpha: CGFloat, bottomAlpha: CGFloat, alpha: CGFloat) {
        let shade: ShadeView
        if let existing = shades[id] {
            shade = existing
        } else {
            shade = ShadeView()
            shade.isUserInteractionEnabled = false
            shades[id] = shade
            insertSubview(shade, at: 0)
        }
        UIView.performWithoutAnimation {
            shade.frame = frame
            shade.alpha = alpha
            shade.update(topAlpha: topAlpha, bottomAlpha: bottomAlpha)
        }
    }

    func removeShade(id: Int32) {
        shades.removeValue(forKey: id)?.removeFromSuperview()
    }

    func clearRegions() {
        for shade in shades.values {
            shade.removeFromSuperview()
        }
        shades.removeAll()
        for pending in dematerializingEntries {
            pending.cancel()
        }
        dematerializingEntries.removeAll()
        for entry in entries.values {
            entry.effectView.layer.removeAllAnimations()
            entry.effectView.effect = nil
            entry.effectView.removeFromSuperview()
        }
        entries.removeAll()
        if let container = glassContainerView {
            for subview in container.contentView.subviews {
                subview.layer.removeAllAnimations()
                (subview as? UIVisualEffectView)?.effect = nil
                subview.removeFromSuperview()
            }
            container.isHidden = true
        }
        for subview in panelContainerView.subviews {
            subview.layer.removeAllAnimations()
            (subview as? UIVisualEffectView)?.effect = nil
            subview.removeFromSuperview()
        }
        panelContainerView.isHidden = true
    }

    private func mountEffectView(_ view: UIVisualEffectView, isPanelSurface: Bool) {
        if #available(iOS 26.0, *) {
            if isPanelSurface {
                panelContainerView.isHidden = false
                panelContainerView.addSubview(view)
            } else if let container = glassContainerView {
                container.isHidden = false
                container.contentView.addSubview(view)
            } else {
                addSubview(view)
            }
        } else {
            if isPanelSurface {
                panelContainerView.isHidden = false
                panelContainerView.addSubview(view)
            } else {
                insertSubview(view, belowSubview: panelContainerView)
            }
        }
    }

    private func finishDematerializing(_ pending: DematerializingEntry) {
        dematerializingEntries.removeAll { $0 === pending }
        pending.effectView.layer.removeAllAnimations()
        pending.effectView.effect = nil
        pending.effectView.removeFromSuperview()
        updateContainerVisibility()
    }

    private func updateContainerVisibility() {
        if let container = glassContainerView {
            container.isHidden = container.contentView.subviews.isEmpty
        }
        panelContainerView.isHidden = panelContainerView.subviews.isEmpty
    }

    private func makeEntry(for spec: RegionSpec) -> RegionEntry {
        if #available(iOS 26.0, *) {
            // Start with effect = nil so materialization animates smoothly without popping.
            let effectView = UIVisualEffectView(effect: nil)
            effectView.isUserInteractionEnabled = false
            effectView.frame = spec.frame
            applyCornerConfiguration(to: effectView, spec: spec)
            return RegionEntry(
                effectView: effectView,
                fallbackTintView: nil,
                isPanelSurface: spec.isPanelSurface,
                spec: spec,
                visualState: .dematerialized
            )
        } else {
            let effectView = UIVisualEffectView(effect: UIBlurEffect(style: .systemUltraThinMaterialDark))
            effectView.isUserInteractionEnabled = false
            effectView.clipsToBounds = true
            effectView.layer.cornerCurve = .continuous
            effectView.frame = spec.frame

            let tintView = UIView(frame: effectView.contentView.bounds)
            tintView.autoresizingMask = [.flexibleWidth, .flexibleHeight]
            tintView.isUserInteractionEnabled = false
            effectView.contentView.addSubview(tintView)

            applyFallbackTint(to: tintView, spec: spec)
            applyFallbackCorners(to: effectView, spec: spec)
            return RegionEntry(
                effectView: effectView,
                fallbackTintView: tintView,
                isPanelSurface: spec.isPanelSurface,
                spec: spec,
                visualState: .materialized
            )
        }
    }

    private func updateEntry(_ entry: RegionEntry, previous: RegionSpec, next: RegionSpec) {
        let view = entry.effectView
        if entry.isPanelSurface != next.isPanelSurface {
            entry.isPanelSurface = next.isPanelSurface
            UIView.performWithoutAnimation {
                view.removeFromSuperview()
                mountEffectView(view, isPanelSurface: entry.isPanelSurface)
                updateContainerVisibility()
            }
        }
        if view.frame != next.frame {
            UIView.performWithoutAnimation {
                view.frame = next.frame
            }
        }
        if #available(iOS 26.0, *) {
            if !previous.hasSameCornerStyle(as: next) {
                UIView.performWithoutAnimation {
                    applyCornerConfiguration(to: view, spec: next)
                }
            }
            let tintChanged = !previous.hasSameTint(as: next)
            let alphaDelta = next.alpha - previous.alpha
            updateGlassAppearance(for: entry, next: next, alphaDelta: alphaDelta, tintChanged: tintChanged)
        } else {
            if abs(view.alpha - next.alpha) > 0.002 {
                view.alpha = next.alpha
            }
            if !previous.hasSameTint(as: next), let tintView = entry.fallbackTintView {
                applyFallbackTint(to: tintView, spec: next)
            }
            if !previous.hasSameCornerStyle(as: next) {
                applyFallbackCorners(to: view, spec: next)
            }
        }
    }

    @available(iOS 26.0, *)
    private func updateGlassAppearance(
        for entry: RegionEntry,
        next: RegionSpec,
        alphaDelta: CGFloat,
        tintChanged: Bool
    ) {
        let view = entry.effectView

        // Detect transition from materialized -> dematerializing when Compose starts fading out.
        if alphaDelta < -0.002 && next.alpha < 0.96 {
            if entry.visualState != .dematerialized {
                entry.visualState = .dematerialized
                // Compose fades most of the way out early on (FastOutSlowInEasing). A slow start or
                // a longer fade here leaves empty glass on screen after the icons are gone.
                let duration = max(0.08, 0.13 * Double(next.alpha))
                UIView.animate(
                    withDuration: duration,
                    delay: 0,
                    options: [.beginFromCurrentState, .allowUserInteraction, .curveEaseOut]
                ) { [weak view] in
                    view?.effect = nil
                }
            }
            return
        }

        // Detect reversal back into visible/entering state, or reaching resting full opacity.
        if (alphaDelta > 0.002 || next.alpha >= 0.995) && entry.visualState != .materialized {
            entry.visualState = .materialized
            let targetEffect = makeGlassEffect(for: next)
            let duration: TimeInterval = entry.isPanelSurface ? 0.22 : 0.18
            UIView.animate(
                withDuration: duration,
                delay: 0,
                options: [.beginFromCurrentState, .allowUserInteraction, .curveEaseOut]
            ) { [weak view] in
                view?.effect = targetEffect
            }
            return
        }

        if tintChanged && entry.visualState == .materialized {
            view.effect = makeGlassEffect(for: next)
        }
    }

    @available(iOS 26.0, *)
    private func makeGlassEffect(for spec: RegionSpec) -> UIGlassEffect {
        let effect = UIGlassEffect(style: .regular)
        // Near-clear player controls leave tintColor nil so Apple's adaptive .regular glass
        // natively responds to Clear <-> Tinted system preferences and bright/dark video scenes.
        // Dense dark panels/menus apply a dark tint for text legibility; luminous light controls
        // (such as Play/Pause) keep a subtle light sheen inside the HUD glass container.
        if spec.isDarkDenseTint {
            let clampedAlpha = min(spec.tintAlpha * 0.72, 0.72)
            effect.tintColor = UIColor(
                red: spec.tintRed,
                green: spec.tintGreen,
                blue: spec.tintBlue,
                alpha: clampedAlpha
            )
        } else if spec.tintAlpha > 0.12 {
            let clampedAlpha = min(spec.tintAlpha * 0.75, 0.35)
            effect.tintColor = UIColor(
                red: spec.tintRed,
                green: spec.tintGreen,
                blue: spec.tintBlue,
                alpha: clampedAlpha
            )
        }
        return effect
    }

    @available(iOS 26.0, *)
    private func applyCornerConfiguration(to view: UIVisualEffectView, spec: RegionSpec) {
        let maxRadius = min(spec.frame.width, spec.frame.height) / 2
        let tl = min(max(spec.topLeftRadius, 0), maxRadius)
        let tr = min(max(spec.topRightRadius, 0), maxRadius)
        let bl = min(max(spec.bottomLeftRadius, 0), maxRadius)
        let br = min(max(spec.bottomRightRadius, 0), maxRadius)
        let allEqual = abs(tl - tr) < 0.5 && abs(tl - bl) < 0.5 && abs(tl - br) < 0.5

        if allEqual && maxRadius > 0 && tl >= maxRadius - 0.5 {
            view.cornerConfiguration = .capsule()
        } else if allEqual {
            view.cornerConfiguration = .corners(radius: .fixed(tl))
        } else {
            view.cornerConfiguration = .corners(
                topLeftRadius: .fixed(tl),
                topRightRadius: .fixed(tr),
                bottomLeftRadius: .fixed(bl),
                bottomRightRadius: .fixed(br)
            )
        }
    }

    private func applyFallbackTint(to tintView: UIView, spec: RegionSpec) {
        if spec.isDarkDenseTint {
            tintView.backgroundColor = UIColor(
                red: spec.tintRed,
                green: spec.tintGreen,
                blue: spec.tintBlue,
                alpha: min(spec.tintAlpha * 0.65, 0.70)
            )
        } else if spec.tintAlpha > 0.12 {
            tintView.backgroundColor = UIColor(
                red: spec.tintRed,
                green: spec.tintGreen,
                blue: spec.tintBlue,
                alpha: min(spec.tintAlpha * 0.8, 0.32)
            )
        } else {
            tintView.backgroundColor = UIColor.white.withAlphaComponent(0.05)
        }
    }

    private func applyFallbackCorners(to view: UIVisualEffectView, spec: RegionSpec) {
        let maxRadius = min(spec.frame.width, spec.frame.height) / 2
        let tl = min(max(spec.topLeftRadius, 0), maxRadius)
        let tr = min(max(spec.topRightRadius, 0), maxRadius)
        let bl = min(max(spec.bottomLeftRadius, 0), maxRadius)
        let br = min(max(spec.bottomRightRadius, 0), maxRadius)
        let radius = max(tl, tr, bl, br)
        var mask: CACornerMask = []
        if tl > 0.5 { mask.insert(.layerMinXMinYCorner) }
        if tr > 0.5 { mask.insert(.layerMaxXMinYCorner) }
        if bl > 0.5 { mask.insert(.layerMinXMaxYCorner) }
        if br > 0.5 { mask.insert(.layerMaxXMaxYCorner) }
        view.layer.cornerRadius = radius
        view.layer.maskedCorners = mask.isEmpty
            ? [.layerMinXMinYCorner, .layerMaxXMinYCorner, .layerMinXMaxYCorner, .layerMaxXMaxYCorner]
            : mask
    }
}
