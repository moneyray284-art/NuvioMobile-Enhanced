import Foundation
import Libmpv

/// Which subtitles mpv has loaded and which one of them it shows.
///
/// mpv only reads the subtitles that are selected. Selecting another one of the film's own makes it drop what it has
/// loaded, go back eleven seconds and load that part again, and the picture stands still meanwhile. But two can be selected
/// at once, so the one that is no longer shown stays selected and hidden, and showing it again takes no time.
///
/// Everything that takes `mpv` belongs on the queue of the player's mpv calls.
final class MPVSubtitlePlaces {
    enum Place: CaseIterable {
        case first
        case second

        /// The options of mpv's second subtitle have the names of the first one's with this in front.
        var prefix: String { self == .first ? "" : "secondary-" }
        var track: String { self == .first ? "current-tracks/sub" : "current-tracks/sub2" }
    }

    private struct Held {
        let place: Place
        let trackId: Int
        let isExternal: Bool
    }

    private let lock = NSLock()
    private var storedShown: Place? = .first
    private var storedIsDrawnByApp = false

    /// The place of the subtitle that is shown, nil while subtitles are off.
    private(set) var shown: Place? {
        get {
            lock.lock()
            defer { lock.unlock() }
            return storedShown
        }
        set {
            lock.lock()
            defer { lock.unlock() }
            storedShown = newValue
        }
    }

    private var isDrawnByApp: Bool {
        get {
            lock.lock()
            defer { lock.unlock() }
            return storedIsDrawnByApp
        }
        set {
            lock.lock()
            defer { lock.unlock() }
            storedIsDrawnByApp = newValue
        }
    }

    /// For an mpv that has just been created.
    func start(in mpv: OpaquePointer) {
        shown = .first
        applyVisibility(in: mpv)
    }

    /// For a file that mpv has opened but not selected any tracks of. `trackIds` are the film's own subtitles to load with
    /// it, the most important one first. Nil leaves the choice to mpv, or to what was chosen in the file before.
    func open(trackIds: [Int]?, showsFirst: Bool, in mpv: OpaquePointer) {
        guard let trackIds, let first = trackIds.first else {
            if shown == .second {
                set("sid", Self.string("secondary-sid", in: mpv) ?? "auto", in: mpv)
                shown = .first
            }
            set("secondary-sid", "no", in: mpv)
            applyVisibility(in: mpv)
            return
        }
        // Matroska has the subtitles between the pictures, so loading another one costs nothing. A stream of many small
        // files has them in files of their own, which are only worth it for a subtitle that is seen.
        let loadsSecond = trackIds.count > 1 && Self.string("current-demuxer", in: mpv) == "mkv"
        let format = Self.string("file-format", in: mpv) ?? ""
        let loadsHidden = !format.hasPrefix("hls") && !format.hasPrefix("dash")
        set("secondary-sid", loadsSecond ? "\(trackIds[1])" : "no", in: mpv)
        set("sid", showsFirst || loadsHidden ? "\(first)" : "no", in: mpv)
        shown = showsFirst ? .first : nil
        applyVisibility(in: mpv)
    }

    /// Shows a subtitle, or none for nil. The one of the film that was shown stays loaded.
    func show(_ trackId: Int?, in mpv: OpaquePointer) {
        let held = Place.allCases.compactMap { heldTrack(at: $0, in: mpv) }
        guard let trackId else {
            if let external = held.first(where: { $0.place == shown && $0.isExternal }) {
                set("\(external.place.prefix)sid", "no", in: mpv)
            }
            shown = nil
            applyVisibility(in: mpv)
            return
        }
        if held.isEmpty, Self.string("secondary-sid", in: mpv) == "\(trackId)" {
            // The file is still opening, and one track cannot take both places.
            set("secondary-sid", "no", in: mpv)
        }
        if let place = held.first(where: { $0.trackId == trackId })?.place {
            shown = place
        } else {
            let place = placeForAnother(besides: held)
            guard set("\(place.prefix)sid", "\(trackId)", in: mpv) else { return }
            shown = place
        }
        applyVisibility(in: mpv)
    }

    func shownTrackId(in mpv: OpaquePointer) -> Int? {
        shown.flatMap { heldTrack(at: $0, in: mpv)?.trackId }
    }

    /// The app draws text subtitles itself for some styles. mpv then only reads them.
    func setDrawnByApp(_ drawnByApp: Bool, in mpv: OpaquePointer) {
        isDrawnByApp = drawnByApp
        applyVisibility(in: mpv)
    }

    /// An add-on's subtitle is a small file of its own that can be selected again at any time, so it makes way first.
    private func placeForAnother(besides held: [Held]) -> Place {
        let external = held.filter(\.isExternal)
        if external.count == 1 { return external[0].place }
        let free = Place.allCases.first { place in !held.contains { $0.place == place } }
        return free ?? (shown == .second ? .first : .second)
    }

    private func heldTrack(at place: Place, in mpv: OpaquePointer) -> Held? {
        guard let trackId = Self.string("\(place.track)/id", in: mpv).flatMap({ Int($0) }) else { return nil }
        return Held(place: place, trackId: trackId, isExternal: Self.string("\(place.track)/external", in: mpv) == "yes")
    }

    private func applyVisibility(in mpv: OpaquePointer) {
        let visible = isDrawnByApp ? nil : shown
        // The one that goes is hidden first, so that there are never two on the screen.
        for place in Place.allCases where place != visible {
            set("\(place.prefix)sub-visibility", "no", in: mpv)
        }
        if let visible { set("\(visible.prefix)sub-visibility", "yes", in: mpv) }
    }

    @discardableResult
    private func set(_ name: String, _ value: String, in mpv: OpaquePointer) -> Bool {
        mpv_set_property_string(mpv, name, value) >= 0
    }

    private static func string(_ name: String, in mpv: OpaquePointer) -> String? {
        guard let value = mpv_get_property_string(mpv, name) else { return nil }
        defer { mpv_free(value) }
        return String(cString: value)
    }
}
