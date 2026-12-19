import SwiftUI
import Foundation
import UIKit

extension Color {
    static let ugBackground = Color(red: 0.04, green: 0.04, blue: 0.04)
    static let ugCard = Color(red: 0.11, green: 0.11, blue: 0.12)
    static let ugCardElevated = Color(red: 0.17, green: 0.17, blue: 0.18)
    static let ugYellow = Color(red: 1.0, green: 0.83, blue: 0.0)
    static let ugMuted = Color(red: 0.72, green: 0.72, blue: 0.74)
    static let ugTrack = Color(red: 0.22, green: 0.22, blue: 0.24)
}

struct UgCard<Content: View>: View {
    private let content: Content

    init(@ViewBuilder content: () -> Content) {
        self.content = content()
    }

    var body: some View {
        content
            .padding(14)
            .frame(maxWidth: .infinity, alignment: .leading)
            .background(Color.ugCard)
            .clipShape(RoundedRectangle(cornerRadius: 18, style: .continuous))
    }
}

private struct UgScreenBackground: ViewModifier {
    func body(content: Content) -> some View {
        content.background(Color.ugBackground.ignoresSafeArea())
    }
}

extension View {
    func ugBackground() -> some View {
        modifier(UgScreenBackground())
    }
}

struct MacroProgressRow: View {
    let title: String
    let consumed: Double
    let minG: Double
    let maxG: Double
    let targetG: Double
    let unit: String

    var body: some View {
        VStack(alignment: .leading, spacing: 4) {
            HStack {
                Text(title).font(.subheadline)
                Spacer()
                Text("\(formatGrams(consumed)) / \(formatGrams(minG))–\(formatGrams(maxG)) \(unit)")
                    .font(.subheadline)
                    .foregroundStyle(Color.ugMuted)
            }
            GeometryReader { geo in
                ZStack(alignment: .leading) {
                    Capsule().fill(Color.ugTrack)
                    Capsule().fill(Color.ugYellow)
                        .frame(width: consumed > 0 ? max(4, geo.size.width * CGFloat(progress)) : 0)
                }
            }
            .frame(height: 7)
        }
    }

    private var progress: Double {
        guard targetG > 0 else { return 0 }
        return min(max(consumed / targetG, 0), 1)
    }
}

struct UgTextField: View {
    let title: String
    @Binding var text: String
    var keyboard: UIKeyboardType = .default

    var body: some View {
        VStack(alignment: .leading, spacing: 4) {
            Text(title).font(.caption).foregroundStyle(Color.ugMuted)
            TextField("", text: $text)
                .keyboardType(keyboard)
                .padding(10)
                .background(Color.ugCardElevated)
                .clipShape(RoundedRectangle(cornerRadius: 10, style: .continuous))
        }
    }
}
