import RelayClient
import SwiftUI

@main
struct RelayApp: App {
    var body: some Scene {
        WindowGroup {
            RelayView()
                .ignoresSafeArea()
                .preferredColorScheme(.light)
        }
    }
}

struct RelayView: UIViewControllerRepresentable {
    func makeUIViewController(context: Context) -> UIViewController {
        MainViewControllerKt.MainViewController()
    }

    func updateUIViewController(_ controller: UIViewController, context: Context) {}
}
