import SwiftUI
import KitShared

@main
struct KitTrialApp: App {
    var body: some Scene { WindowGroup { KitView().ignoresSafeArea() } }
}

struct KitView: UIViewControllerRepresentable {
    func makeUIViewController(context: UIViewControllerRepresentableContext<KitView>) -> UIViewController { MainKt.MainViewController() }
    func updateUIViewController(_ v: UIViewController, context: UIViewControllerRepresentableContext<KitView>) {}
}
