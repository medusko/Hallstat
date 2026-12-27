import XCTest
@testable import HallstatKit

final class HallstatCacheTests: XCTestCase {
    func testLruEvictsOldestWhenCountExceeded() {
        let cache = HallstatLRUCache<Int>(maxEntries: 3, maxTotalCost: 1_000)
        cache.setValue(1, forKey: "a", cost: 1)
        cache.setValue(2, forKey: "b", cost: 1)
        cache.setValue(3, forKey: "c", cost: 1)
        // Touch "a" so "b" becomes the least recently used entry.
        XCTAssertEqual(cache.value(forKey: "a"), 1)
        cache.setValue(4, forKey: "d", cost: 1)
        XCTAssertEqual(cache.count, 3)
        XCTAssertNil(cache.value(forKey: "b"))
        XCTAssertEqual(cache.value(forKey: "a"), 1)
        XCTAssertEqual(cache.value(forKey: "d"), 4)
    }

    func testLruEnforcesByteBudget() {
        let cache = HallstatLRUCache<Data>(maxEntries: 100, maxTotalCost: 100)
        for i in 0..<10 {
            cache.setValue(Data(repeating: 0, count: 30), forKey: "k\(i)", cost: 30)
            XCTAssertLessThanOrEqual(cache.totalCost, 100)
        }
        XCTAssertEqual(cache.count, 3)
        XCTAssertNotNil(cache.value(forKey: "k9"))
        XCTAssertNil(cache.value(forKey: "k0"))
    }

    func testLruRejectsOversizedItemAndReplacesCost() {
        let cache = HallstatLRUCache<String>(maxEntries: 10, maxTotalCost: 50)
        cache.setValue("big", forKey: "big", cost: 51)
        XCTAssertNil(cache.value(forKey: "big"))
        XCTAssertEqual(cache.totalCost, 0)

        cache.setValue("x", forKey: "x", cost: 20)
        cache.setValue("y", forKey: "x", cost: 5)
        XCTAssertEqual(cache.totalCost, 5)
        XCTAssertEqual(cache.value(forKey: "x"), "y")

        cache.removeAll()
        XCTAssertEqual(cache.count, 0)
        XCTAssertEqual(cache.totalCost, 0)
    }

    func testTileImageCacheDecodesOncePerKeyAndCachesFailures() {
        let cache = HallstatTileImageCache()
        let garbage = PositionedTileData(zoom: 7, tileX: 1, tileY: 2, data: Data([0x00, 0x01, 0x02]), cacheKey: "bad:7:1:2")
        XCTAssertNil(cache.image(for: garbage))
        XCTAssertNil(cache.image(for: garbage))
        XCTAssertEqual(cache.count, 1)
        cache.removeAll()
        XCTAssertEqual(cache.count, 0)
    }

    func testPositionedTileEqualityUsesCacheKey() {
        let a = PositionedTileData(zoom: 7, tileX: 1, tileY: 2, data: Data([1, 2, 3]), cacheKey: "osm:7:1:2")
        let b = PositionedTileData(zoom: 7, tileX: 1, tileY: 2, data: Data([1, 2, 3]), cacheKey: "osm:7:1:2")
        let c = PositionedTileData(zoom: 7, tileX: 1, tileY: 2, data: Data([1, 2, 3]), cacheKey: "radar:99:7:1:2")
        XCTAssertEqual(a, b)
        XCTAssertNotEqual(a, c)
    }

    func testFormatterCacheReusesInstances() {
        let tz = TimeZone(identifier: "America/Los_Angeles")!
        let f1 = HallstatFormatterCache.formatter(format: "HH:mm", timeZone: tz)
        let f2 = HallstatFormatterCache.formatter(format: "HH:mm", timeZone: tz)
        XCTAssertTrue(f1 === f2)
        let f3 = HallstatFormatterCache.formatter(format: "HH:mm", timeZone: TimeZone(identifier: "Asia/Tokyo")!)
        XCTAssertFalse(f1 === f3)
        let noon = Date(timeIntervalSince1970: 1_766_606_400) // 2025-12-24 20:00 UTC
        XCTAssertEqual(f1.string(from: noon), "12:00")
    }

    func testNetworkClientPurgeClearsMapCaches() {
        let client = HallstatNetworkClient()
        client.purgeMapCaches()
        XCTAssertEqual(client.tileDataCacheCount, 0)
        XCTAssertEqual(client.mapSnapshotCacheCount, 0)
    }
}
