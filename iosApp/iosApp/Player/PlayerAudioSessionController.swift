import AVFoundation
import CallKit
import UIKit

/// Keeps normal playback eligible for Now Playing without taking audio away from calls.
final class PlayerAudioSessionController: NSObject, CXCallObserverDelegate {
    private let callObserver = CXCallObserver()
    private var isActive = false
    private var interruptionObserver: NSObjectProtocol?
    private var activeObserver: NSObjectProtocol?
    private var isInterrupted = false
    /// The system stopped the audio output; mpv doesn't notice and has to open it again.
    var onInterruptionEnded: (() -> Void)?
    var onConfigurationChanged: (() -> Void)?
    var onRouteChanged: ((_ lostHeadphones: Bool) -> Void)?
    private var routeObserver: NSObjectProtocol?

    func activate() {
        if !isActive {
            isActive = true
            callObserver.setDelegate(self, queue: .main)
            interruptionObserver = NotificationCenter.default.addObserver(
                forName: AVAudioSession.interruptionNotification,
                object: AVAudioSession.sharedInstance(), queue: .main
            ) { [weak self] notification in
                self?.handleInterruption(notification)
            }
            activeObserver = NotificationCenter.default.addObserver(
                forName: UIApplication.didBecomeActiveNotification, object: nil, queue: .main
            ) { [weak self] _ in
                // iOS doesn't always report the end of an interruption.
                guard let self, self.isActive, self.isInterrupted else { return }
                self.configure()
                self.finishInterruption()
            }
        }
        observeRoute()
        configure()
    }

    private func handleInterruption(_ notification: Notification) {
        guard isActive,
              let value = notification.userInfo?[AVAudioSessionInterruptionTypeKey] as? UInt,
              let type = AVAudioSession.InterruptionType(rawValue: value) else { return }
        guard type == .ended else {
            isInterrupted = true
            return
        }
        // Restore the session, but leave the player's play/pause decision unchanged.
        configure()
        let options = AVAudioSession.InterruptionOptions(
            rawValue: notification.userInfo?[AVAudioSessionInterruptionOptionKey] as? UInt ?? 0
        )
        // In the background, only start making sound again when iOS says so.
        if options.contains(.shouldResume) || UIApplication.shared.applicationState == .active {
            finishInterruption()
        }
    }

    private func finishInterruption() {
        isInterrupted = false
        onInterruptionEnded?()
    }

    private func observeRoute() {
        guard routeObserver == nil else { return }
        routeObserver = NotificationCenter.default.addObserver(
            forName: AVAudioSession.routeChangeNotification,
            object: AVAudioSession.sharedInstance(), queue: .main
        ) { [weak self] notification in
            guard let self, self.isActive,
                  let value = notification.userInfo?[AVAudioSessionRouteChangeReasonKey] as? UInt,
                  let reason = AVAudioSession.RouteChangeReason(rawValue: value),
                  reason == .newDeviceAvailable || reason == .oldDeviceUnavailable || reason == .override else { return }
            let previous = notification.userInfo?[AVAudioSessionRouteChangePreviousRouteKey] as? AVAudioSessionRouteDescription
            let personal: Set<AVAudioSession.Port> = [.headphones, .bluetoothA2DP, .bluetoothLE, .bluetoothHFP, .usbAudio]
            let lost = reason == .oldDeviceUnavailable &&
                (previous?.outputs.contains { personal.contains($0.portType) } ?? false)
            self.onRouteChanged?(lost)
        }
    }

    func deactivate() {
        isActive = false
        if let routeObserver {
            NotificationCenter.default.removeObserver(routeObserver)
            self.routeObserver = nil
        }
        callObserver.setDelegate(nil, queue: nil)
        if let interruptionObserver {
            NotificationCenter.default.removeObserver(interruptionObserver)
            self.interruptionObserver = nil
        }
        if let activeObserver {
            NotificationCenter.default.removeObserver(activeObserver)
            self.activeObserver = nil
        }
        isInterrupted = false
        do {
            try AVAudioSession.sharedInstance().setActive(false, options: .notifyOthersOnDeactivation)
        } catch {
            print("[NowPlaying] Failed to deactivate audio session: \(error)")
        }
    }

    func callObserver(_ callObserver: CXCallObserver, callChanged call: CXCall) {
        guard isActive else { return }
        // Include ringing, outgoing and held calls, and keep mixing until the last call ends.
        // Use the event for this call even if the observer's snapshot hasn't caught up yet.
        let hasCall = !call.hasEnded || callObserver.calls.contains {
            $0.uuid != call.uuid && !$0.hasEnded
        }
        configure(hasCall: hasCall)
    }

    private func configure(hasCall: Bool? = nil) {
        let session = AVAudioSession.sharedInstance()
        let mixing = hasCall ?? callObserver.calls.contains { !$0.hasEnded }
        let options: AVAudioSession.CategoryOptions = mixing ? [.mixWithOthers] : []
        // Declare video so iOS does not present playback as music; long-form policies cannot mix.
        let policy: AVAudioSession.RouteSharingPolicy = mixing ? .default : .longFormVideo
        do {
            if session.category != .playback || session.mode != .moviePlayback ||
                session.categoryOptions != options || session.routeSharingPolicy != policy {
                try session.setCategory(.playback, mode: .moviePlayback, policy: policy, options: options)
            }
            try session.setActive(true)
            onConfigurationChanged?()
        } catch {
            print("[NowPlaying] Failed to activate audio session (call mixing: \(mixing)): \(error)")
        }
    }

    deinit {
        if let routeObserver { NotificationCenter.default.removeObserver(routeObserver) }
        if let interruptionObserver {
            NotificationCenter.default.removeObserver(interruptionObserver)
        }
        if let activeObserver { NotificationCenter.default.removeObserver(activeObserver) }
    }
}
