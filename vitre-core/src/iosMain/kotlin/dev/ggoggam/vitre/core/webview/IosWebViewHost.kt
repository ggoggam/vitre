package dev.ggoggam.vitre.core.webview

import kotlinx.cinterop.ExperimentalForeignApi
import platform.CoreGraphics.CGRectMake
import platform.WebKit.WKContentMode
import platform.WebKit.WKWebView
import platform.WebKit.WKWebViewConfiguration
import platform.WebKit.WKWebpagePreferences

/**
 * A [WebViewHost] on iOS: one `WKWebView` and its [IosWebViewController].
 *
 * Show it with `VitreWebView(host)` from `vitre-compose`, as often and for as long as you like; the
 * page survives every screen it is shown on.
 *
 * It does not need to be on screen to be driven. On the iOS 27.2 simulator a host that was never
 * in a window loaded pages, answered scripts and finished workflows; only the page's own timers
 * slowed, to about one tick in one and a half seconds. That is a different answer from the one the
 * test suite's `LaneWindow` records, where a `WKWebView` outside a window does not finish
 * navigations: the tests run in a binary that is not a `UIApplication`, which may be the
 * difference. Measure on a device before relying on either.
 */
@OptIn(ExperimentalForeignApi::class)
class IosWebViewHost(
    /** What the WebView tells sites it is. See [WebViewIdentity]. */
    identity: WebViewIdentity = WebViewIdentity.WebView,
    navigationTimeoutMs: Long = DEFAULT_NAVIGATION_TIMEOUT_MS,
    scriptTimeoutMs: Long = DEFAULT_SCRIPT_TIMEOUT_MS,
) : WebViewHost {
    /** The platform view. Put it on screen with `VitreWebView(host)` rather than by hand. */
    val webView: WKWebView =
        WKWebView(
            frame = CGRectMake(0.0, 0.0, 0.0, 0.0),
            configuration =
                WKWebViewConfiguration().apply {
                    // The phone's page on an iPad too, as Android's WebView always gets; an iPad
                    // otherwise asks for the desktop site, which a workflow written against the
                    // mobile one cannot drive.
                    defaultWebpagePreferences =
                        WKWebpagePreferences().apply { preferredContentMode = WKContentMode.WKContentModeMobile }
                    // Video in the page, as Android's WebView plays it. An iPhone's WKWebView
                    // otherwise takes every play() into the fullscreen player, over the app.
                    allowsInlineMediaPlayback = true
                    applyVitreIdentity(identity)
                },
        )

    // IosWebViewController installs its own navigation delegate; nothing may replace it, or awaited
    // navigations would never resume.
    override val controller: IosWebViewController =
        IosWebViewController(
            webView = webView,
            navigationTimeoutMs = navigationTimeoutMs,
            scriptTimeoutMs = scriptTimeoutMs,
        )

    override var isClosed: Boolean = false
        private set

    override fun close() {
        if (isClosed) return
        isClosed = true
        // The close() is what actually frees the WKWebView: its configuration retains the script
        // message handler strongly, so without it the whole graph outlives the host.
        controller.close()
        // WKWebView has no destroy(). Stopping the load is what keeps a page that is still fetching
        // from running on after its owner is done with it.
        webView.stopLoading()
    }
}
