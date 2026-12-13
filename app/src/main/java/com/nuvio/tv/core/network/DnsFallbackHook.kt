package com.nuvio.tv.core.network

/**
 * Minimal hook allowing optional feature modules (such as Live TV DynamicHostFallback)
 * to provide a live alternate host without coupling IPv4FirstDns to feature packages.
 */
object DnsFallbackHook {
    @Volatile
    var fallbackHostResolver: ((hostname: String) -> String?)? = null
}
