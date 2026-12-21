package com.my.rpc.data.rpc

/**
 * Extracts an app's icon URL from its Google Play listing page.
 *
 * Google Play has no public API for arbitrary app listings, but the
 * details page carries the icon as its `og:image`, hosted on
 * play-lh.googleusercontent.com. Using that URL as an external presence
 * image avoids uploading the icon bitmap anywhere; apps that are not on
 * Play (sideloaded, region-locked, delisted, system apps) simply fail
 * this lookup and fall back to the upload path.
 */
object PlayStoreIcon {
    private val OG_IMAGE_REGEX = Regex(
        """<meta\s+property="og:image"\s+content="([^"]+)""""
    )

    fun detailsUrl(packageName: String, language: String, country: String): String =
        "https://play.google.com/store/apps/details?id=$packageName&hl=$language&gl=$country"

    /**
     * Returns the icon URL normalized to a 512x512 image, or null when
     * the page has no Play-hosted og:image (e.g. a 404 page).
     */
    fun parseIconUrl(html: String): String? {
        val raw = OG_IMAGE_REGEX.find(html)?.groupValues?.get(1) ?: return null
        val url = raw.replace("&amp;", "&")
        if (!url.startsWith("https://play-lh.googleusercontent.com/")) return null
        // Strip any existing size/crop suffix (e.g. "=s0-br30") and
        // request a square 512px image, which suits presence assets.
        return url.substringBefore('=') + "=w512-h512"
    }
}
