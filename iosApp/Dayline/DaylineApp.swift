import SwiftUI
import UIKit
import shared

private struct ComposeView: UIViewControllerRepresentable {
    func makeUIViewController(context: Context) -> UIViewController {
        MainViewControllerKt.MainViewController()
    }

    func updateUIViewController(_ uiViewController: UIViewController, context: Context) {}
}

@main
struct DaylineApp: App {
    private let background = Color(uiColor: UIColor { traits in
        traits.userInterfaceStyle == .dark
            ? UIColor(red: 0.078, green: 0.071, blue: 0.094, alpha: 1)
            : UIColor(red: 0.996, green: 0.969, blue: 1.0, alpha: 1)
    })

    var body: some Scene {
        WindowGroup {
            ZStack {
                background.ignoresSafeArea()
                ComposeView()
                    .ignoresSafeArea(.container, edges: .top)
                    .ignoresSafeArea(.keyboard)
            }
        }
    }
}
