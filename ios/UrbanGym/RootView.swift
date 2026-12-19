import SwiftUI
import Foundation

struct RootView: View {
    @EnvironmentObject private var store: AppStore
    @State private var selectedTab: Int = 0

    var body: some View {
        ZStack(alignment: .bottom) {
            TabView(selection: $selectedTab) {
                DiaryView(goProfile: { selectedTab = 3 })
                    .tabItem { Label("Дневник", systemImage: "fork.knife") }
                    .tag(0)
                WorkoutsView()
                    .tabItem { Label("Тренировки", systemImage: "dumbbell.fill") }
                    .tag(1)
                ProgressTabView(goProfile: { selectedTab = 3 })
                    .tabItem { Label("Прогресс", systemImage: "chart.line.uptrend.xyaxis") }
                    .tag(2)
                ProfileView()
                    .tabItem { Label("Профиль", systemImage: "person.fill") }
                    .tag(3)
            }
            .tint(.ugYellow)

            if let toast = store.toast {
                Text(toast)
                    .font(.footnote.weight(.medium))
                    .foregroundStyle(.white)
                    .multilineTextAlignment(.center)
                    .padding(.horizontal, 16)
                    .padding(.vertical, 10)
                    .background(Color.ugCardElevated)
                    .clipShape(Capsule())
                    .padding(.horizontal, 24)
                    .padding(.bottom, 76)
                    .transition(.opacity)
            }
        }
        .animation(.easeInOut(duration: 0.2), value: store.toast)
        .onAppear {
            if store.profile == nil {
                selectedTab = 3
            }
        }
    }
}
