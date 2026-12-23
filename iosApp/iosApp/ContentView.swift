import SwiftUI
import UIKit
import ImageStudioShared

struct ComposeView: UIViewControllerRepresentable {
    private let visionHost = AppleVisionHost()

    func makeUIViewController(context: Context) -> UIViewController {
        MainViewControllerKt.MainViewController(nativeHost: visionHost)
    }

    func updateUIViewController(_ uiViewController: UIViewController, context: Context) {}
}

struct ContentView: View {
    var body: some View {
        ComposeView()
            .ignoresSafeArea(.keyboard)
            .ignoresSafeArea()
    }
}
