// swift-tools-version: 5.10
import PackageDescription

let package = Package(
    name: "HallstatKit",
    platforms: [
        .iOS(.v17),
        .macOS(.v14)
    ],
    products: [
        .library(
            name: "HallstatKit",
            targets: ["HallstatKit"]
        )
    ],
    targets: [
        .target(
            name: "HallstatKit",
            path: "Sources/HallstatKit",
            resources: [
                .process("Resources")
            ]
        ),
        .testTarget(
            name: "HallstatKitTests",
            dependencies: ["HallstatKit"],
            path: "Tests/HallstatKitTests"
        )
    ]
)
