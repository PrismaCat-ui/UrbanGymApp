import SwiftUI
import Foundation

@main
@MainActor
struct UrbanGymApp: App {
    @StateObject private var store = AppStore()
    @StateObject private var health = HealthStepsManager()

    var body: some Scene {
        WindowGroup {
            RootView()
                .environmentObject(store)
                .environmentObject(health)
                .preferredColorScheme(.dark)
                .tint(.ugYellow)
        }
    }
}
