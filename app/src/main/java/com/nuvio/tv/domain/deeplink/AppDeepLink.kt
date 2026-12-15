package com.nuvio.tv.domain.deeplink

sealed interface AppDeepLink {
    data class Meta(
        val type: String,
        val id: String
    ) : AppDeepLink

    data class AddonInstall(
        val manifestUrl: String
    ) : AppDeepLink

    data class Party(
        val code: String
    ) : AppDeepLink

    data class LiveTv(
        val channel: String? = null,
        val id: String? = null,
        val tvgId: String? = null,
        val name: String? = null,
        val streamUrl: String? = null,
        val playlist: String? = null,
        val fullscreen: Boolean = true,
    ) : AppDeepLink {
        val hasChannelTarget: Boolean
            get() = !channel.isNullOrBlank() ||
                !id.isNullOrBlank() ||
                !tvgId.isNullOrBlank() ||
                !name.isNullOrBlank() ||
                !streamUrl.isNullOrBlank()
    }
}
