import SwiftUI
import HallstatKit

#if os(iOS)
import UIKit
#endif

@main
struct HallstatApp: App {
    @StateObject private var viewModel = HallstatViewModel()

    init() {
        #if os(iOS)
        UIApplication.shared.isIdleTimerDisabled = true
        #endif
    }

    var body: some Scene {
        WindowGroup {
            HallstatRootView(viewModel: viewModel)
        }
    }
}
