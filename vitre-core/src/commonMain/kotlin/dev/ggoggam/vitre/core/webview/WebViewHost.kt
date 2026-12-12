package dev.ggoggam.vitre.core.webview

/**
 * One WebView, and the [controller] driving it, owned by the caller rather than by a screen.
 *
 * `VitreWebView(state)` in `vitre-compose` builds its WebView when it is composed and destroys it
 * when it leaves, which is right for a page that exists to be looked at and wrong for one that has
 * work to finish: a page in the middle of a workflow should not be torn down because the user
 * opened another screen, and a page driven from a `Service`, a `Worker` or a background task has no
 * screen at all. A host is that WebView with the screen taken out of the picture. Whoever builds it
 * keeps it for as long as they like, shows it with `VitreWebView(host)` when — and only when — they
 * want it on screen, and [close]s it when they are done.
 *
 * Implementations: `AndroidWebViewHost`, `IosWebViewHost` and `CefWebViewHost`. Build and use one
 * on the main thread, as with every controller.
 *
 * What a host does not change is what the platform does to a WebView nobody can see. Android keeps
 * running it, but throttles a hidden page's own timers and, once the app is in the background,
 * cuts its network and freezes its process unless something such as a foreground service keeps the
 * app alive. iOS suspends the whole app a few seconds after it leaves the screen. The host keeps the
 * page from being destroyed; it does not keep the process awake.
 */
interface WebViewHost : AutoCloseable {
    /** Drives the page. Closed by [close], after which its calls fail. */
    val controller: WebViewController

    /**
     * Whether [close] has been called. A closed host's WebView is gone, or about to be, and
     * `VitreWebView(host)` shows nothing for it.
     */
    val isClosed: Boolean

    /**
     * Closes the [controller] and releases the WebView. Idempotent.
     *
     * Safe to call while the WebView is still on screen: where the platform cannot release a
     * WebView that is still in a view hierarchy, the release waits for it to leave.
     */
    override fun close()
}
