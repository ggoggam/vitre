package dev.ggoggam.vitre.core.frame

import dev.ggoggam.vitre.core.net.NetworkTap

/**
 * A set of lanes, one WebView each, owned by the caller rather than by a screen.
 *
 * Implementations: `AndroidWebViewPool`, `IosWebViewPool` and `CefWebViewPool`. Each can be built
 * and driven with no composable involved — from a `Service`, a `Worker` or a background task — and
 * shown, when and if the caller wants, with `VitreFrameHost(lanes)` from `vitre-compose`, which
 * displays the lanes without taking ownership of them.
 */
interface WebViewPool : AutoCloseable {
    val laneIds: List<String>

    /** Everything the pool's network interception saw, across every lane. */
    val tap: NetworkTap

    /** The queue that hands lanes to workflows. */
    val pool: FramePool

    /** Whether [close] has been called. `VitreFrameHost(lanes)` shows nothing for a closed pool. */
    val isClosed: Boolean

    /**
     * Puts every lane on its placeholder.
     *
     * Not load-bearing — the lanes are drivable the moment they exist — but a lane still showing
     * the last run's results is indistinguishable from one that has already finished this run.
     */
    suspend fun open()

    /**
     * Stops the [pool], closes every lane's controller and releases the WebViews behind them.
     * Idempotent, and safe to call while the lanes are on screen: a WebView that cannot be released
     * while it is still in a view hierarchy is released when it leaves.
     */
    override fun close()
}
