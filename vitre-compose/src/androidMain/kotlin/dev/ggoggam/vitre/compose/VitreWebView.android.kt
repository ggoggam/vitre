package dev.ggoggam.vitre.compose

import android.util.Log
import android.webkit.WebView
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import dev.ggoggam.vitre.core.webview.AndroidWebViewHost
import dev.ggoggam.vitre.core.webview.PageLoadException
import dev.ggoggam.vitre.core.webview.WebViewHost
import dev.ggoggam.vitre.core.webview.WebViewIdentity
import dev.ggoggam.vitre.core.webview.detachFromParent
import dev.ggoggam.vitre.core.webview.rebindContext
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.launch

@Composable
actual fun VitreWebView(
    state: VitreWebViewState,
    modifier: Modifier,
    identity: WebViewIdentity,
) {
    val scope = rememberCoroutineScope()
    // onRelease has to close the same host the factory built, and it is handed only the WebView.
    // Remembering the host beside the factory is what connects the two; reading the controller back
    // off `state` would not, because release is exactly when `state.controller` is cleared.
    val mounted = remember { MountedHost() }
    AndroidView(
        modifier = modifier,
        factory = { context ->
            val host = AndroidWebViewHost(context, identity)
            mounted.host = host
            // The initial load goes through the controller, and is started undispatched so it takes
            // the controller's navigation lock right here — before the assignment below hands a
            // caller something it could immediately navigate with. Otherwise a workflow's first
            // Navigate could race this load and be resolved by it.
            scope.launch(start = CoroutineStart.UNDISPATCHED) {
                try {
                    host.controller.navigate(state.initialUrl)
                } catch (failure: PageLoadException) {
                    // A host page that will not load is for the workflow to report; it is not a
                    // reason to tear down the composition.
                    Log.w(TAG, "initial load of ${state.initialUrl} failed", failure)
                }
            }
            state.controller = host.controller
            host.webView
        },
        onRelease = {
            // Cleared first, so anything keyed on the controller stops before it is closed rather
            // than getting one frame in which to call a closed one.
            state.controller = null
            // onRelease runs after the view has been detached, so the host destroys the WebView
            // straight away rather than waiting for it to leave the window.
            mounted.host?.close()
            mounted.host = null
        },
    )
}

@Composable
actual fun VitreWebView(
    host: WebViewHost,
    modifier: Modifier,
) {
    val android = requireAndroid(host)
    // A closed host's WebView has been destroyed, or will be once it is off screen, and putting a
    // destroyed WebView in the hierarchy blanks the whole window rather than just its own frame.
    if (android.isClosed) return
    val webView = android.webView
    // Keyed on the WebView so that a different host is a different view, rather than an update
    // AndroidView would apply to the view it already has.
    key(webView) { HostedWebView(webView, modifier) }
}

/**
 * Puts a WebView somebody else owns on screen, and takes it off again without destroying it.
 *
 * Shared by `VitreWebView(host)` and the lanes of `VitreFrameHost(lanes)`.
 */
@Composable
internal fun HostedWebView(
    webView: WebView,
    modifier: Modifier,
) {
    val context = LocalContext.current
    AndroidView(
        modifier = modifier,
        factory = {
            // Still in the last screen's hierarchy if that screen has not been released yet, and a
            // view with a parent cannot be added to another.
            webView.detachFromParent()
            // The page's popups and dialogs need the screen's context while it is on one.
            webView.rebindContext(context)
            webView
        },
        // No destroy() — the WebView is not this composable's. Only the context goes back, so the
        // screen it was on is not kept alive by a WebView that outlives it.
        onRelease = { released -> released.rebindContext(context.applicationContext) },
    )
}

private fun requireAndroid(host: WebViewHost): AndroidWebViewHost =
    requireNotNull(host as? AndroidWebViewHost) {
        "VitreWebView(host) on Android shows an AndroidWebViewHost, not a ${host::class.simpleName}"
    }

/** Carries the factory's host across to [AndroidView]'s `onRelease`, which only sees the view. */
private class MountedHost {
    var host: AndroidWebViewHost? = null
}

private const val TAG = "VitreWebView"
