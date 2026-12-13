package dev.ggoggam.vitre.core.webview

import org.cef.CefClient

/**
 * A [WebViewHost] on the desktop: one JCEF browser, its client, and its [CefWebViewController].
 *
 * The browser renders offscreen whether or not anything draws it, so a host is fully drivable with
 * nothing on screen. Draw it with `VitreWebView(host)` from `vitre-compose`, or draw [surface]
 * yourself.
 *
 * Start Chromium with [CefRuntime.init] before calling [create].
 */
class CefWebViewHost private constructor(
    private val client: CefClient,
    override val controller: CefWebViewController,
) : WebViewHost {
    /** What the browser paints into. See [CefSurface]. */
    val surface: CefSurface get() = controller.surface

    override var isClosed: Boolean = false
        private set

    /**
     * Tears down the browser and its client, in that order: a client disposed first would dispose a
     * browser that still holds a renderer process.
     */
    override fun close() {
        if (isClosed) return
        isClosed = true
        controller.disposeBrowser()
        runCatching { client.dispose() }
    }

    companion object {
        /**
         * Builds a host with a client of its own. A `CefClient` holds one load handler and the
         * controller claims it, so two browsers on one client would take each other's page loads.
         */
        suspend fun create(
            navigationTimeoutMs: Long = DEFAULT_NAVIGATION_TIMEOUT_MS,
            scriptTimeoutMs: Long = DEFAULT_SCRIPT_TIMEOUT_MS,
        ): CefWebViewHost {
            val client = CefRuntime.newClient()
            val controller =
                try {
                    CefWebViewController.create(
                        client = client,
                        navigationTimeoutMs = navigationTimeoutMs,
                        scriptTimeoutMs = scriptTimeoutMs,
                    )
                } catch (failure: Throwable) {
                    runCatching { client.dispose() }
                    throw failure
                }
            return CefWebViewHost(client, controller)
        }
    }
}
