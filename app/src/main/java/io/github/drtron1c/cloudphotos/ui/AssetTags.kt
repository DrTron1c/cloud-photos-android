package io.github.drtron1c.cloudphotos.ui

/** Your star rating (0 = none, 1–5) and keywords for a photo or video, kept on this device (iOS 27's ratings and keywords). */
data class AssetTags(val rating: Int = 0, val keywords: List<String> = emptyList()) {
    val isEmpty: Boolean get() = rating == 0 && keywords.isEmpty()

    /** Tapping the star you already gave takes the rating away, as on iPhone. */
    fun rate(stars: Int): AssetTags = copy(rating = if (stars == rating) 0 else stars.coerceIn(0, 5))

    fun withKeyword(k: String): AssetTags {
        val t = k.trim().replace(Regex("\\s+"), " ")
        if (t.isEmpty() || keywords.any { it.equals(t, ignoreCase = true) }) return this
        return copy(keywords = keywords + t)
    }

    fun withoutKeyword(k: String): AssetTags = copy(keywords = keywords.filterNot { it.equals(k, ignoreCase = true) })
}
