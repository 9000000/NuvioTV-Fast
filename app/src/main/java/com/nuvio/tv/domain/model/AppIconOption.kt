package com.nuvio.tv.domain.model

enum class AppIconOption(
    val key: String,
    val requiresDonateUnlock: Boolean = false
) {
    ORIGINAL("original"),
    ARCTIC_BLUE("arctic_blue"),
    EMERALD("emerald"),
    ROSE_GOLD("rose_gold"),
    COPPER("copper"),
    GRAPHITE("graphite"),
    CRYSTAL("crystal", requiresDonateUnlock = true),
    CRYSTAL_GOLD("crystal_gold", requiresDonateUnlock = true),
    GOLD_ECLIPSE("gold_eclipse", requiresDonateUnlock = true)
}
