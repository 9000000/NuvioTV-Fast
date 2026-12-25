package com.nuvio.tv.ui.screens.collection

import com.nuvio.tv.domain.model.AddonCatalogCollectionSource
import com.nuvio.tv.domain.model.CollectionSource
import com.nuvio.tv.domain.model.TmdbCollectionSource
import com.nuvio.tv.domain.model.TraktCollectionSource

fun collectionSourceKeys(sources: List<CollectionSource>): List<String> {
    val seen = HashMap<String, Int>()
    return sources.map { source ->
        val key = collectionSourceKey(source)
        val occurrence = seen.getOrDefault(key, 0)
        seen[key] = occurrence + 1
        if (occurrence == 0) key else "$key#$occurrence"
    }
}

fun collectionSourceKey(source: CollectionSource): String = when (source) {
    is AddonCatalogCollectionSource -> "addon_${source.addonId}_${source.type}_${source.catalogId}_${source.genre.orEmpty()}"
    is TmdbCollectionSource -> "tmdb_${source.sourceType}_${source.tmdbId}_${source.mediaType}_${source.sortBy}_${source.title}_${source.filters.hashCode()}"
    is TraktCollectionSource -> "trakt_${source.traktListId}_${source.mediaType}_${source.sortBy}_${source.sortHow}_${source.title}"
}
