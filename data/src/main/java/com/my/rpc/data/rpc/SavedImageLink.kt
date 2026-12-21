package com.my.rpc.data.rpc

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull

/**
 * A saved presence image link together with the time it was uploaded.
 *
 * The default upload endpoint returns a Discord attachment URL whose
 * signed expiry (`ex=`) is 24 hours after issue, so a saved link cannot
 * be reused forever: after [SavedImageLinks.MAX_AGE_MS] it is treated as
 * stale and the image is uploaded again. Links saved by older versions
 * have no timestamp ([savedAt] == 0) and are always stale, which makes
 * them rebuild themselves on first use after updating.
 */
@Serializable
data class SavedImageLink(
    val url: String,
    val savedAt: Long = 0L,
)

object SavedImageLinks {
    /** Re-upload after 20 hours, keeping a margin before the 24-hour expiry. */
    const val MAX_AGE_MS: Long = 20L * 60 * 60 * 1000

    /**
     * Entries older than this are dropped when the map is next saved, so
     * icons/artwork for apps and songs that are no longer used do not
     * accumulate forever. Stale-but-retained entries still serve as a
     * fallback if a re-upload fails.
     */
    const val RETENTION_MS: Long = 7L * 24 * 60 * 60 * 1000

    /**
     * Play Store icon links point at Google's CDN and do not expire like
     * uploaded attachment URLs, so they are only refreshed monthly (the
     * listing page is over a megabyte, so fetching it often is wasteful).
     */
    const val PLAY_MAX_AGE_MS: Long = 30L * 24 * 60 * 60 * 1000

    fun isFresh(
        link: SavedImageLink,
        now: Long,
        maxAgeMs: Long = MAX_AGE_MS,
    ): Boolean {
        val age = now - link.savedAt
        return link.savedAt > 0 && age in 0 until maxAgeMs
    }

    /**
     * Returns the saved link while it is fresh; otherwise uploads again.
     * If the upload fails, the stale link is returned as a fallback
     * (it may still resolve, e.g. Imgur-backed links) instead of showing
     * no image at all. The caller only updates the saved timestamp on a
     * successful upload, so a failed refresh is retried next time.
     */
    suspend fun resolve(
        saved: SavedImageLink?,
        now: Long,
        upload: suspend () -> String?,
    ): String? {
        if (saved != null && isFresh(saved, now)) return saved.url
        return upload() ?: saved?.url
    }

    fun decode(data: String): Map<String, SavedImageLink> {
        val root = try {
            Json.parseToJsonElement(data).jsonObject
        } catch (e: Exception) {
            return emptyMap()
        }
        val result = HashMap<String, SavedImageLink>()
        for ((key, value) in root) {
            val link = when (value) {
                // Legacy format: package name -> URL string, no timestamp.
                is JsonPrimitive -> value.contentOrNull?.let { SavedImageLink(it) }
                is JsonObject -> {
                    val url = value["url"]?.jsonPrimitive?.contentOrNull
                    val savedAt = value["savedAt"]?.jsonPrimitive?.longOrNull ?: 0L
                    url?.let { SavedImageLink(it, savedAt) }
                }
                else -> null
            }
            if (link != null && link.url.isNotEmpty()) {
                result[key] = link
            }
        }
        return result
    }

    fun encode(links: Map<String, SavedImageLink>): String =
        Json.encodeToString(HashMap(links))

    /** Drops legacy (timestamp-less) and long-unused entries. */
    fun prune(
        links: Map<String, SavedImageLink>,
        now: Long,
        retentionMs: Long = RETENTION_MS,
    ): Map<String, SavedImageLink> =
        links.filterValues { it.savedAt > 0 && now - it.savedAt <= retentionMs }
}
