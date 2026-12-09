import SwiftUI
import WebKit

/// WKWebView hosting the TechShop web app. Same-origin pages stay inside the app;
/// other links open in Safari. Pull to refresh reloads the page.
struct WebView: UIViewRepresentable {
    let url: URL
    let reloadToken: Int
    @Binding var state: LoadState
    let onSettings: () -> Void

    func makeCoordinator() -> Coordinator { Coordinator(self) }

    func makeUIView(context: Context) -> WKWebView {
        let config = WKWebViewConfiguration()
        config.websiteDataStore = .default()      // keeps localStorage: token, guest id, language
        config.allowsInlineMediaPlayback = true
        let web = WKWebView(frame: .zero, configuration: config)
        web.navigationDelegate = context.coordinator
        web.uiDelegate = context.coordinator
        web.isOpaque = false
        web.backgroundColor = .systemGroupedBackground   // matches the page background in light and dark
        web.scrollView.contentInsetAdjustmentBehavior = .never
        web.scrollView.bounces = false
        web.allowsBackForwardNavigationGestures = false
        web.customUserAgent = nil
        #if DEBUG
        if #available(iOS 16.4, *) { web.isInspectable = true }
        #endif

        let settings = UILongPressGestureRecognizer(target: context.coordinator, action: #selector(Coordinator.openSettings(_:)))
        settings.numberOfTouchesRequired = 3
        settings.minimumPressDuration = 0.8
        web.addGestureRecognizer(settings)

        context.coordinator.load(web, url: url)
        return web
    }

    func updateUIView(_ web: WKWebView, context: Context) {
        context.coordinator.parent = self
        if context.coordinator.reloadToken != reloadToken || context.coordinator.url != url {
            context.coordinator.reloadToken = reloadToken
            context.coordinator.load(web, url: url)
        }
    }

    final class Coordinator: NSObject, WKNavigationDelegate, WKUIDelegate {
        var parent: WebView
        var reloadToken: Int
        var url: URL?

        init(_ parent: WebView) {
            self.parent = parent
            self.reloadToken = parent.reloadToken
        }

        func load(_ web: WKWebView, url: URL) {
            self.url = url
            var request = URLRequest(url: url)
            request.timeoutInterval = 8
            request.cachePolicy = .reloadRevalidatingCacheData
            web.load(request)
        }

        @objc func openSettings(_ gesture: UILongPressGestureRecognizer) {
            if gesture.state == .began { parent.onSettings() }
        }

        func webView(_ webView: WKWebView, didFinish navigation: WKNavigation!) {
            parent.state = .ready
        }

        func webView(_ webView: WKWebView, didFail navigation: WKNavigation!, withError error: Error) {
            fail(error)
        }

        func webView(_ webView: WKWebView, didFailProvisionalNavigation navigation: WKNavigation!, withError error: Error) {
            fail(error)
        }

        func webViewWebContentProcessDidTerminate(_ webView: WKWebView) {
            webView.reload()
        }

        private func fail(_ error: Error) {
            if (error as NSError).code == NSURLErrorCancelled { return }
            parent.state = .failed(error.localizedDescription)
        }

        func webView(_ webView: WKWebView, decidePolicyFor action: WKNavigationAction,
                     decisionHandler: @escaping (WKNavigationActionPolicy) -> Void) {
            guard let target = action.request.url else { return decisionHandler(.allow) }
            let sameOrigin = target.host == url?.host && target.port == url?.port
            if sameOrigin || target.scheme == "about" || target.scheme == "blob" || target.scheme == "data" {
                decisionHandler(.allow)
            } else {
                UIApplication.shared.open(target)
                decisionHandler(.cancel)
            }
        }

        // window.alert / confirm from the web app become native alerts.
        func webView(_ webView: WKWebView, runJavaScriptAlertPanelWithMessage message: String,
                     initiatedByFrame frame: WKFrameInfo, completionHandler: @escaping () -> Void) {
            present(message, cancel: nil) { _ in completionHandler() }
        }

        func webView(_ webView: WKWebView, runJavaScriptConfirmPanelWithMessage message: String,
                     initiatedByFrame frame: WKFrameInfo, completionHandler: @escaping (Bool) -> Void) {
            present(message, cancel: "Отмена") { completionHandler($0) }
        }

        private func present(_ message: String, cancel: String?, done: @escaping (Bool) -> Void) {
            let alert = UIAlertController(title: nil, message: message, preferredStyle: .alert)
            if let cancel { alert.addAction(UIAlertAction(title: cancel, style: .cancel) { _ in done(false) }) }
            alert.addAction(UIAlertAction(title: "OK", style: .default) { _ in done(true) })
            let scene = UIApplication.shared.connectedScenes.first as? UIWindowScene
            scene?.keyWindow?.rootViewController?.topmost.present(alert, animated: true)
        }
    }
}

private extension UIViewController {
    var topmost: UIViewController { presentedViewController?.topmost ?? self }
}
