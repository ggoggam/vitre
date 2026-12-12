package dev.ggoggam.vitre.core.webview

import android.content.Context
import android.content.MutableContextWrapper
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.webkit.WebView

/**
 * A [WebViewHost] on Android: one `WebView` and its [AndroidWebViewController].
 *
 * Built with no view hierarchy in sight, and fully drivable that way: an Android WebView that is
 * not attached to a window still loads pages and runs their script; it only stops drawing them.
 * Show it with `VitreWebView(host)` from `vitre-compose`, as often and for as long as you like.
 *
 * **Which context to pass.** A host that outlives one screen should be built from the
 * *application* context, because the WebView keeps the context it was built with for as long as it
 * lives, and an `Activity` held that long is a leak. The WebView's context is a
 * [MutableContextWrapper] for exactly this reason: whenever the host is on screen, `VitreWebView`
 * points it at the screen's own context, which is what the page's `<select>` popups, dialogs and
 * autofill need, and points it back at the application when the host leaves the screen.
 */
class AndroidWebViewHost(
    context: Context,
    /** What the WebView tells sites it is. See [WebViewIdentity]. */
    identity: WebViewIdentity = WebViewIdentity.WebView,
    navigationTimeoutMs: Long = DEFAULT_NAVIGATION_TIMEOUT_MS,
    scriptTimeoutMs: Long = DEFAULT_SCRIPT_TIMEOUT_MS,
) : WebViewHost {
    /** The platform view. Put it on screen with `VitreWebView(host)` rather than by hand. */
    val webView: WebView =
        WebView(MutableContextWrapper(context)).apply {
            // See applyVitreLayoutParams: without it every `vh` unit resolves to zero.
            applyVitreLayoutParams()
            applyVitreWebSettings(identity)
            // No webViewClient here: AndroidWebViewController installs its own to observe page
            // loads, and overwriting it would break every awaited navigate().
        }

    override val controller: AndroidWebViewController =
        AndroidWebViewController(
            webView = webView,
            navigationTimeoutMs = navigationTimeoutMs,
            scriptTimeoutMs = scriptTimeoutMs,
        )

    override var isClosed: Boolean = false
        private set

    override fun close() {
        if (isClosed) return
        isClosed = true
        controller.close()
        webView.destroyWhenDetached()
    }
}

/**
 * Points the context this WebView was built with at [context], if it was built with a
 * [MutableContextWrapper] — as every WebView this library builds is. Does nothing otherwise.
 *
 * `VitreWebView` and `VitreFrameHost` call this as they put a WebView on screen and take it off, so
 * that the page has the screen's context while it is visible and only the application's while it is
 * not. A caller that mounts a host's WebView by hand should do the same.
 */
fun WebView.rebindContext(context: Context) {
    (this.context as? MutableContextWrapper)?.baseContext = context
}

/**
 * Removes this WebView from whatever parent holds it, so it can be put somewhere else.
 *
 * A view can have one parent at a time, and adding one that already has a parent throws. A host
 * that is moved from one screen to another can still be in the first one's hierarchy when the
 * second one mounts it — Compose does not promise the order — so the newer screen takes it.
 */
fun WebView.detachFromParent() {
    (parent as? ViewGroup)?.removeView(this)
}

/**
 * `destroy()`, now if this WebView is off screen, or as soon as it leaves the window otherwise.
 *
 * `destroy()` on a WebView that is still in a view hierarchy crashes, and a host can be closed by
 * code that has no idea whether a screen is still showing it. Deferred through the main looper
 * rather than run inside the detach callback, because that callback arrives while the parent is
 * still walking its children.
 */
internal fun WebView.destroyWhenDetached() {
    if (!isAttachedToWindow) {
        detachFromParent()
        destroy()
        return
    }
    addOnAttachStateChangeListener(
        object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(view: View) = Unit

            override fun onViewDetachedFromWindow(view: View) {
                view.removeOnAttachStateChangeListener(this)
                Handler(Looper.getMainLooper()).post {
                    detachFromParent()
                    destroy()
                }
            }
        },
    )
}
