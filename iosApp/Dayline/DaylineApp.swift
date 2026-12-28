import SwiftUI
import UIKit
import shared

private struct ComposeView: UIViewControllerRepresentable {
    func makeUIViewController(context: Context) -> UIViewController {
        MainViewControllerKt.MainViewController()
    }

    func updateUIViewController(_ uiViewController: UIViewController, context: Context) {}
}

final class AppDelegate: NSObject, UIApplicationDelegate {
    func application(
        _ application: UIApplication,
        didFinishLaunchingWithOptions launchOptions: [UIApplication.LaunchOptionsKey: Any]? = nil
    ) -> Bool {
        MainViewControllerKt.registerBackgroundRefresh()
        MainViewControllerKt.scheduleBackgroundRefresh()
        if ProcessInfo.processInfo.environment["DAYLINE_BG_REFRESH_TEST"] == "1" {
            MainViewControllerKt.runBackgroundRefreshNow()
        }
        return true
    }
}

@main
struct DaylineApp: App {
    @UIApplicationDelegateAdaptor(AppDelegate.self) private var appDelegate
    @Environment(\.scenePhase) private var scenePhase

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
            .onChange(of: scenePhase) { _, phase in
                if phase == .background {
                    MainViewControllerKt.scheduleBackgroundRefresh()
                }
            }
        }
    }
}
