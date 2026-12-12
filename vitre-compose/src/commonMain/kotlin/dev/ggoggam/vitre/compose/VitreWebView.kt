package dev.ggoggam.vitre.compose

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import dev.ggoggam.vitre.core.webview.WebViewController
import dev.ggoggam.vitre.core.webview.WebViewHost
import dev.ggoggam.vitre.core.webview.WebViewIdentity

/**
 * Hosts a platform WebView, publishing its [WebViewController] on [state] while it is mounted.
 *
 * ```
 * val webViewState = rememberVitreWebViewState("https://example.com")
 * val controller = webViewState.controller
 *
 * LaunchedEffect(controller) {
 *     val page = controller ?: return@LaunchedEffect
 *     WorkflowEngine(page).run(workflow).collect { … }
 * }
 *
 * VitreWebView(state = webViewState, modifier = Modifier.fillMaxSize())
 * ```
 *
 * The WebView is created once and `state.initialUrl` is loaded into it once, on mount; a later
 * change to that URL is not a navigation and does nothing. Everything after the first page is the
 * controller's job — that is what `navigate` is for.
 *
 * On leaving the composition, `state.controller` goes null, the controller is closed, and the
 * platform WebView is torn down. A controller taken from [state] must not outlive the composable:
 * calls made on it afterwards fail with `IllegalStateException`. For a page that has to outlive the
 * screen — one a workflow is still driving, or one driven with no screen at all — own a
 * [WebViewHost] instead and show it with the other `VitreWebView`.
 *
 * [identity] is what the WebView tells sites it is, read once when the WebView is created: the
 * platform's WebView by default, or the phone's browser with [WebViewIdentity.Browser].
 */
@Composable
expect fun VitreWebView(
    state: VitreWebViewState,
    modifier: Modifier = Modifier,
    identity: WebViewIdentity = WebViewIdentity.WebView,
)

/**
 * Shows a WebView the caller owns, without taking ownership of it.
 *
 * ```
 * // Somewhere that outlives the screen: a ViewModel, a service, an app-wide object.
 * val host = AndroidWebViewHost(applicationContext)        // or IosWebViewHost(), CefWebViewHost.create()
 * scope.launch { WorkflowEngine(host.controller).run(workflow).collect { … } }
 *
 * // On a screen, whenever there is one to show it on:
 * VitreWebView(host = host, modifier = Modifier.fillMaxSize())
 *
 * // When the work is done, from the owner:
 * host.close()
 * ```
 *
 * Leaving the composition takes the WebView off screen and nothing more: the page, the workflow
 * driving it and the controller all carry on, and the next `VitreWebView(host)` shows the page as
 * it is by then. Closing the host is the owner's call, never this composable's.
 *
 * A WebView can be on screen in one place at a time. Showing the same host in a second place moves
 * it there.
 *
 * [host] must be the platform's own host — `AndroidWebViewHost`, `IosWebViewHost` or
 * `CefWebViewHost` — because this has to put that host's platform view on screen.
 */
@Composable
expect fun VitreWebView(
    host: WebViewHost,
    modifier: Modifier = Modifier,
)
