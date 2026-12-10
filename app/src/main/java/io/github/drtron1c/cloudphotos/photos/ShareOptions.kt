package io.github.drtron1c.cloudphotos.photos

/**
 * Share › Options, as on iPhone: Location and Captions in the copies, All Photos Data (the
 * original as well as the edit), and Send As — Automatic (HEIC photos as JPEG), Current (as they
 * are) or Most Compatible (JPEG photos and H.264 videos).
 */
data class ShareOptions(
    val location: Boolean = true,
    val captions: Boolean = true,
    val allData: Boolean = false,
    val format: String = AUTOMATIC,
) {
    companion object {
        const val AUTOMATIC = "automatic"
        const val CURRENT = "current"
        const val COMPATIBLE = "compatible"
        val FORMATS = listOf(AUTOMATIC to "Automatic", CURRENT to "Current", COMPATIBLE to "Most Compatible")
    }
}
