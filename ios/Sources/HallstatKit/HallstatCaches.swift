import Foundation
import SwiftUI
#if os(iOS)
import UIKit
#elseif canImport(AppKit)
import AppKit
#endif

/// Thread-safe least-recently-used cache bounded by both entry count and total byte cost.
///
/// Hallstat runs 24/7 on wall-mounted tablets with as little as 2 GB of RAM, so every
/// in-memory cache must have a hard ceiling instead of growing until the system kills the app.
public final class HallstatLRUCache<Value> {
    private struct Entry {
        let value: Value
        let cost: Int
        var tick: UInt64
    }

    public let maxEntries: Int
    public let maxTotalCost: Int

    private let lock = NSLock()
    private var entries: [String: Entry] = [:]
    private var totalCostStorage = 0
    private var clock: UInt64 = 0

    public init(maxEntries: Int, maxTotalCost: Int) {
        self.maxEntries = max(1, maxEntries)
        self.maxTotalCost = max(1, maxTotalCost)
    }

    public var count: Int {
        lock.lock()
        defer { lock.unlock() }
        return entries.count
    }

    public var totalCost: Int {
        lock.lock()
        defer { lock.unlock() }
        return totalCostStorage
    }

    public func value(forKey key: String) -> Value? {
        lock.lock()
        defer { lock.unlock() }
        guard var entry = entries[key] else { return nil }
        clock &+= 1
        entry.tick = clock
        entries[key] = entry
        return entry.value
    }

    public func setValue(_ value: Value, forKey key: String, cost: Int) {
        let safeCost = max(0, cost)
        lock.lock()
        defer { lock.unlock() }
        // A single item larger than the whole budget is never retained.
        guard safeCost <= maxTotalCost else {
            if let old = entries.removeValue(forKey: key) { totalCostStorage -= old.cost }
            return
        }
        clock &+= 1
        if let old = entries[key] { totalCostStorage -= old.cost }
        entries[key] = Entry(value: value, cost: safeCost, tick: clock)
        totalCostStorage += safeCost
        evictIfNeededLocked()
    }

    public func removeValue(forKey key: String) {
        lock.lock()
        defer { lock.unlock() }
        if let old = entries.removeValue(forKey: key) { totalCostStorage -= old.cost }
    }

    public func removeAll() {
        lock.lock()
        defer { lock.unlock() }
        entries.removeAll(keepingCapacity: false)
        totalCostStorage = 0
    }

    private func evictIfNeededLocked() {
        guard entries.count > maxEntries || totalCostStorage > maxTotalCost else { return }
        // Evict oldest first. Sorting only happens on overflow, which is rare relative to reads.
        let ordered = entries.sorted { $0.value.tick < $1.value.tick }
        for (key, entry) in ordered {
            if entries.count <= maxEntries && totalCostStorage <= maxTotalCost { break }
            entries.removeValue(forKey: key)
            totalCostStorage -= entry.cost
        }
    }
}

/// Decoded map tile images, shared by every map Canvas.
///
/// Before this cache, each Canvas pass called `UIImage(data:)` for every visible tile. With the
/// wind overlay animating at 22 fps that meant decoding dozens of PNGs per second (61% CPU on an
/// iPad 6) and handing RenderBox a brand new image identity every frame, which let GPU texture
/// memory climb to roughly 830 MB before iOS terminated the app.
public final class HallstatTileImageCache {
    public static let shared = HallstatTileImageCache()

    private final class Box {
        let image: Image?
        init(_ image: Image?) { self.image = image }
    }

    /// 256 x 256 RGBA tiles are about 256 KB decoded. 32 MB holds roughly 120 tiles, enough for the
    /// base, label, and eight-frame radar layers of one viewport plus a neighbor.
    private let cache = HallstatLRUCache<Box>(maxEntries: 160, maxTotalCost: 32 * 1024 * 1024)
    #if os(iOS)
    private var memoryObserver: NSObjectProtocol?
    #endif

    public init() {
        #if os(iOS)
        memoryObserver = NotificationCenter.default.addObserver(
            forName: UIApplication.didReceiveMemoryWarningNotification,
            object: nil,
            queue: nil
        ) { [weak self] _ in
            self?.removeAll()
        }
        #endif
    }

    deinit {
        #if os(iOS)
        if let memoryObserver { NotificationCenter.default.removeObserver(memoryObserver) }
        #endif
    }

    public var count: Int { cache.count }

    public func removeAll() {
        cache.removeAll()
    }

    /// Returns a decoded, display-ready image for the tile, decoding at most once per cache key.
    public func image(for tile: PositionedTileData) -> Image? {
        let key = tile.cacheKey.isEmpty
            ? "anon:\(tile.zoom):\(tile.tileX):\(tile.tileY):\(tile.data.count):\(tile.data.hashValue)"
            : tile.cacheKey
        if let hit = cache.value(forKey: key) {
            return hit.image
        }
        let decoded = Self.decode(tile.data)
        // Failed decodes are cached too so a corrupt tile is not re-decoded on every frame.
        cache.setValue(Box(decoded.image), forKey: key, cost: decoded.cost)
        return decoded.image
    }

    private static func decode(_ data: Data) -> (image: Image?, cost: Int) {
        #if os(iOS)
        guard let raw = UIImage(data: data) else { return (nil, 64) }
        // Force the PNG decode now (once) instead of lazily inside every render pass.
        let ready = raw.preparingForDisplay() ?? raw
        let px = Int(ready.size.width * ready.scale) * Int(ready.size.height * ready.scale)
        return (Image(uiImage: ready), max(1, px * 4))
        #elseif canImport(AppKit)
        guard let ns = NSImage(data: data) else { return (nil, 64) }
        let px = Int(ns.size.width) * Int(ns.size.height)
        return (Image(nsImage: ns), max(1, px * 4))
        #else
        return (nil, 64)
        #endif
    }
}

/// Reuses `DateFormatter` instances. Creating one is expensive (ICU setup) and several views
/// built new formatters on every body evaluation, including every radar loop frame.
public enum HallstatFormatterCache {
    private static let lock = NSLock()
    private static var formatters: [String: DateFormatter] = [:]

    public static func formatter(
        format: String,
        timeZone: TimeZone = .current,
        localeId: String? = nil,
        uppercaseAmPm: Bool = false
    ) -> DateFormatter {
        let key = "\(format)|\(timeZone.identifier)|\(timeZone.secondsFromGMT())|\(localeId ?? "-")|\(uppercaseAmPm)"
        lock.lock()
        defer { lock.unlock() }
        if let hit = formatters[key] { return hit }
        let fmt = DateFormatter()
        if let localeId { fmt.locale = Locale(identifier: localeId) }
        if uppercaseAmPm {
            fmt.amSymbol = "AM"
            fmt.pmSymbol = "PM"
        }
        fmt.timeZone = timeZone
        fmt.dateFormat = format
        // Bounded: formats x time zones in use stays small, but never let it grow without limit.
        if formatters.count > 64 { formatters.removeAll() }
        formatters[key] = fmt
        return fmt
    }
}
