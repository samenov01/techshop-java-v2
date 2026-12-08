import SwiftUI

/// Native iPhone shell for TechShop. The store itself (HTML/CSS/JavaScript) is served by the
/// Spring Boot backend; this app shows it in a WKWebView and handles connection problems.
@main
struct TechShopApp: App {
    var body: some Scene {
        WindowGroup {
            ShellView()
        }
    }
}
