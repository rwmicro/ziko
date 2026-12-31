import SwiftUI
import UIKit
import ComposeApp

/// Affiche l'interface Compose Multiplatform partagée (composeApp/src/commonMain).
struct ComposeView: UIViewControllerRepresentable {
    func makeUIViewController(context: Context) -> UIViewController {
        MainViewControllerKt.MainViewController()
    }

    func updateUIViewController(_ uiViewController: UIViewController, context: Context) {}
}

struct ContentView: View {
    var body: some View {
        ZStack {
            // Le temps que Compose dessine sa première image : la même chose que l'écran de lancement.
            Color("LaunchBackground")
            Image("LaunchMascot")
            ComposeView()
        }
        .ignoresSafeArea()
    }
}
