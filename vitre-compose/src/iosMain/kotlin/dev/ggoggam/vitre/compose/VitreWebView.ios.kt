package dev.ggoggam.vitre.compose

import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.UIKitView
import dev.ggoggam.vitre.core.webview.IosWebViewHost
import dev.ggoggam.vitre.core.webview.PageLoadException
import dev.ggoggam.vitre.core.webview.WebViewHost
import dev.ggoggam.vitre.core.webview.WebViewIdentity
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.launch
import platform.WebKit.WKWebView

@OptIn(ExperimentalForeignApi::class)
@Composable
actual fun VitreWebView(
    state: VitreWebViewState,
    modifier: Modifier,
    identity: WebViewIdentity,
) {
    val scope = rememberCoroutineScope()
    // onRelease has to close the same host the factory built, and it is handed only the WKWebView.
    // Remembering the host beside the factory is what connects the two; reading the controller back
    // off `state` would not, because release is exactly when `state.controller` is cleared.
    val mounted = remember { MountedHost() }
    UIKitView(
        modifier = modifier,
        factory = {
            val host = IosWebViewHost(identity)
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
                    println("VitreWebView: initial load of ${state.initialUrl} failed: ${failure.message}")
                }
            }
            state.controller = host.controller
            host.webView
        },
        onRelease = {
            // Cleared first, so anything keyed on the controller stops before it is closed rather
            // than getting one frame in which to call a closed one.
            state.controller = null
            mounted.host?.close()
            mounted.host = null
        },
    )
}

@OptIn(ExperimentalForeignApi::class)
@Composable
actual fun VitreWebView(
    host: WebViewHost,
    modifier: Modifier,
) {
    val ios =
        requireNotNull(host as? IosWebViewHost) {
            "VitreWebView(host) on iOS shows an IosWebViewHost, not a ${host::class.simpleName}"
        }
    // A closed host has nothing left to show, the same on every platform.
    if (ios.isClosed) return
    val webView = ios.webView
    // Keyed on the WebView so that a different host is a different view, rather than an update
    // UIKitView would apply to the view it already has.
    key(webView) { HostedWebView(webView, modifier) }
}

/**
 * Puts a `WKWebView` somebody else owns on screen, and takes it off again without closing it.
 *
 * Shared by `VitreWebView(host)` and the lanes of `VitreFrameHost(lanes)`.
 */
@OptIn(ExperimentalForeignApi::class)
@Composable
internal fun HostedWebView(
    webView: WKWebView,
    modifier: Modifier,
) {
    UIKitView(
        modifier = modifier,
        factory = {
            // Still in the last screen's hierarchy if that screen has not been released yet. UIKit
            // would move it on its own; doing it here keeps the order of events the same as Android.
            webView.removeFromSuperview()
            webView
        },
        // Nothing to release: the WebView is not this composable's, and UIKitView takes it out of
        // its container itself.
    )
}

/** Carries the factory's host across to [UIKitView]'s `onRelease`, which only sees the view. */
private class MountedHost {
    var host: IosWebViewHost? = null
}
