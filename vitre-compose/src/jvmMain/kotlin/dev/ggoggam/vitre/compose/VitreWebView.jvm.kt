package dev.ggoggam.vitre.compose

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import dev.ggoggam.vitre.core.webview.CefWebViewHost
import dev.ggoggam.vitre.core.webview.PageLoadException
import dev.ggoggam.vitre.core.webview.WebViewHost
import dev.ggoggam.vitre.core.webview.WebViewIdentity
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.launch

/**
 * The desktop host. Two differences from the other two platforms are visible to a caller.
 *
 * **The page is Compose content, not a platform view.** It renders offscreen and is drawn as an
 * image, so anything the host draws over it — a sheet, a dialog, a toolbar — appears over it, and
 * the lane clips and scrolls like any other composable. See `CefSurface` for why windowed rendering
 * was the wrong trade here.
 *
 * **The browser cannot be built synchronously.**
 *
 * `CefRuntime.newClient()` suspends, and the browser is created on the EDT, so `state.controller`
 * stays null for a frame or two longer here than on Android or iOS, where the WebView exists the
 * moment the composable is measured. That is not a new contract, though: `controller` is
 * documented as null until the view is mounted, and an effect keyed on it already handles the wait.
 * A host that wants to show a spinner should key it on `state.controller == null` rather than
 * assume the first frame has one.
 *
 * Chromium must have been started (`CefRuntime.init`) before this composable enters the composition.
 */
@Composable
actual fun VitreWebView(
    state: VitreWebViewState,
    modifier: Modifier,
    // Chromium's agent is already a browser's: there is nothing for an identity to change here.
    @Suppress("UNUSED_PARAMETER") identity: WebViewIdentity,
) {
    var mounted by remember(state) { mutableStateOf<CefWebViewHost?>(null) }

    LaunchedEffect(state) {
        val host = CefWebViewHost.create()
        mounted = host
        // Started undispatched so it takes the controller's navigation lock right here — before the
        // assignment below hands a caller something it could immediately navigate with. Otherwise a
        // workflow's first Navigate could race this load and be resolved by it. Same reasoning, and
        // the same ordering, as the Android host.
        launch(start = CoroutineStart.UNDISPATCHED) {
            try {
                host.controller.navigate(state.initialUrl)
            } catch (failure: PageLoadException) {
                // A host page that will not load is for the workflow to report; it is not a reason
                // to tear down the composition.
                System.err.println("VitreWebView: initial load of ${state.initialUrl} failed: ${failure.message}")
            }
        }
        state.controller = host.controller
    }

    DisposableEffect(state) {
        onDispose {
            // Cleared first, so anything keyed on the controller stops before it is closed rather
            // than getting one frame in which to call a closed one.
            state.controller = null
            mounted?.close()
        }
    }

    // Drawn only once there is a browser to draw. Before that the host's own background shows
    // through, which is what a caller wants while the browser is still being created.
    mounted?.let { host -> CefSurfaceView(surface = host.surface, modifier = modifier) }
}

/**
 * Draws a browser the caller owns. The browser renders offscreen either way, so leaving the
 * composition stops the drawing and nothing else.
 */
@Composable
actual fun VitreWebView(
    host: WebViewHost,
    modifier: Modifier,
) {
    val cef =
        requireNotNull(host as? CefWebViewHost) {
            "VitreWebView(host) on the desktop shows a CefWebViewHost, not a ${host::class.simpleName}"
        }
    // A closed host's browser is gone, the same on every platform.
    if (cef.isClosed) return
    CefSurfaceView(surface = cef.surface, modifier = modifier)
}
