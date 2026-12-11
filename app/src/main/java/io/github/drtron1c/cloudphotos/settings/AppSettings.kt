package io.github.drtron1c.cloudphotos.settings

import android.content.SharedPreferences
import androidx.compose.runtime.mutableStateOf
import kotlin.properties.ReadWriteProperty
import kotlin.reflect.KProperty

/** Preference keys, shared with background workers and the widget. */
object Keys {
    const val GRID = "grid_level"
    const val LOCK_APP = "lock_app"
    const val LOCK_PRIVATE = "lock_private_albums"
    const val ZONE = "zone"
    const val THEME = "theme_mode"
    const val ACCENT = "accent"
    const val NEWEST_TOP = "newest_on_top"
    const val ASPECT_GRID = "aspect_grid"
    const val SHOW_DURATIONS = "show_durations"
    const val SHOW_FAV_BADGE = "show_fav_badge"
    const val START_TAB = "start_tab"
    const val LIBRARY_VIEW = "library_view"
    const val AUTOPLAY = "autoplay_videos"
    const val LOOP = "loop_videos"
    const val MUTED = "start_muted"
    const val LIVE_AUTOPLAY = "live_autoplay"
    const val SLIDE_SECONDS = "slideshow_seconds"
    const val SLIDE_KEN_BURNS = "slideshow_ken_burns"
    const val SLIDE_SHUFFLE = "slideshow_shuffle"
    const val WIDGET_MODE = "widget_mode"
    const val DNS = "dns_provider"
    const val HIDE_RECENTS = "hide_in_recents"
    const val RECENTLY_VIEWED = "recently_viewed_enabled"
    const val RECENTLY_VIEWED_IDS = "recently_viewed_ids"
    const val AUTO_UPLOAD = "auto_upload"
    const val AUTO_UPLOAD_WIFI = "auto_upload_wifi"
    const val AUTO_UPLOAD_SCREENSHOTS = "auto_upload_screenshots"
    const val AUTO_UPLOAD_SINCE = "auto_upload_since"
    const val AUTO_UPLOAD_STATUS = "auto_upload_status"
    const val OFFLINE_ALBUMS = "offline_albums"
    const val OFFLINE_VIDEOS = "offline_videos"
    const val OFFLINE_STATUS = "offline_status"
    const val LAUNCHER_NAME = "launcher_name"
    const val TAB_LABELS = "tab_labels"
    const val HAPTICS = "haptics"
    const val CONFIRM_DELETE = "confirm_delete"
    const val LIBRARY_FILTER = "library_filter"
    const val LIBRARY_SORT = "library_sort"
    const val RECENT_SEARCHES = "recent_searches"
    const val PINNED = "pinned_collections"
    const val LIVE_EFFECTS = "live_effects"
    const val COPIED_EDITS = "copied_edits"
    const val EDIT_RECIPES = "edit_recipes"
    const val SHOW_SCREENSHOTS = "show_screenshots"
    const val EDITOR_APPEARANCE = "editor_appearance"
    const val SIGNATURES = "markup_signatures"
    const val UPLOAD_NOW_UNTIL = "upload_now_until"
    const val SHOW_HIDDEN_ALBUM = "show_hidden_album"
    const val SHOW_RATINGS = "show_rating_controls"
    const val FULL_HDR = "view_full_hdr"
    const val PEOPLE_SORT = "people_sort"
    const val COLLECTIONS_ORDER = "collections_order"
    const val COLLECTIONS_COLLAPSED = "collections_collapsed"
    const val COLLECTIONS_GRID = "collections_grid"
    const val CUSTOM_NAME = "custom_name"
    const val HIDE_ORIGINAL_ICON = "hide_original_icon"
    const val COMPANION_STATUS = "companion_status"
    const val LIQUID_GLASS = "liquid_glass"
    const val CHECK_UPDATES = "check_updates"
    const val LAST_SEEN_CHANGELOG = "last_seen_changelog"
    const val AI_SEARCH = "ai_search"
    const val AI_CHARGING_ONLY = "ai_charging_only"
    const val AI_STATUS = "ai_status"
    const val VPN_AUTO_CONNECT = "vpn_auto_connect"
    const val VPN_AUTO_DISCONNECT = "vpn_auto_disconnect"
    const val VPN_COUNTRY = "vpn_country"
    const val VPN_FREE_ONLY = "vpn_free_only"
    const val VPN_WHOLE_DEVICE = "vpn_whole_device"
    const val VPN_REQUIRE = "vpn_require"
    const val HIGH_REFRESH = "high_refresh"
    const val SIDEBAR = "sidebar"
    const val SPLIT_VIEWER = "split_viewer"
    const val SHARE_COMPATIBLE = "share_compatible"
    const val AI_PEOPLE = "ai_people"
    const val AI_TEXT = "ai_text"
    const val SUBJECT_LIFT_ASKED = "subject_lift_asked"
    const val MEMORIES_NOTIFY = "memories_notify"
    const val MEMORIES_LAST_NOTIFIED = "memories_last_notified"
    const val MEMORY_MUSIC = "memory_music"
    const val MEMORY_MUSIC_URI = "memory_music_uri"
    const val MEMORY_MUSIC_NAME = "memory_music_name"
    const val PLACES_MAP = "places_map"
    const val PEOPLE_NAMES = "people_names"
    const val MEDIA_CACHE_MB = "media_cache_mb"
    const val MEDIA_CACHE_KEEP = "media_cache_keep"
    // On This Device (the gallery of what's on this device) and its "Photos" home-screen shortcut.
    const val DEVICE_SOURCES = "device_sources"
    const val DEVICE_FOLDER = "device_folder"
    const val DEVICE_FILTER = "device_filter"
    const val DEVICE_VIEW = "device_view"
    const val DEVICE_SORT = "device_sort"
    const val DEVICE_SCREENSHOTS = "device_screenshots"
    const val DEVICE_COLLAPSED = "device_collapsed"
    const val SYNC_TREES_SINCE = "sync_trees_since"
    const val PHOTOS_LOCK = "photos_shortcut_lock"
    const val PHOTOS_SHORTCUT_NAME = "photos_shortcut_name"
}

/**
 * Observable app settings: reading one in a composable recomposes when it changes,
 * and every change is written straight to SharedPreferences.
 */
class AppSettings(private val prefs: SharedPreferences) {

    private inner class Pref<T>(
        private val key: String,
        default: T,
        read: SharedPreferences.(String, T) -> T,
        private val write: SharedPreferences.Editor.(String, T) -> Unit,
    ) : ReadWriteProperty<Any?, T> {
        private val state = mutableStateOf(prefs.read(key, default))
        override fun getValue(thisRef: Any?, property: KProperty<*>): T = state.value
        override fun setValue(thisRef: Any?, property: KProperty<*>, value: T) {
            state.value = value
            val editor = prefs.edit()
            write(editor, key, value)
            editor.apply()
        }
    }

    private fun bool(key: String, def: Boolean): ReadWriteProperty<Any?, Boolean> =
        Pref(key, def, { k, d -> getBoolean(k, d) }, { k, v -> putBoolean(k, v) })

    private fun int(key: String, def: Int): ReadWriteProperty<Any?, Int> =
        Pref(key, def, { k, d -> getInt(k, d) }, { k, v -> putInt(k, v) })

    private fun str(key: String, def: String): ReadWriteProperty<Any?, String> =
        Pref(key, def, { k, d -> getString(k, d) ?: d }, { k, v -> putString(k, v) })

    var gridLevel by int(Keys.GRID, 1)
    var lockApp by bool(Keys.LOCK_APP, false)
    var lockPrivateAlbums by bool(Keys.LOCK_PRIVATE, true)
    var zone by str(Keys.ZONE, "PrimarySync")

    /** "system", "light" or "dark". */
    var themeMode by str(Keys.THEME, "system")
    var accent by int(Keys.ACCENT, 0)
    var newestOnTop by bool(Keys.NEWEST_TOP, false)
    var aspectGrid by bool(Keys.ASPECT_GRID, false)
    var showDurations by bool(Keys.SHOW_DURATIONS, true)
    var showFavouriteBadges by bool(Keys.SHOW_FAV_BADGE, true)
    var tabLabels by bool(Keys.TAB_LABELS, true)
    var haptics by bool(Keys.HAPTICS, true)
    var confirmDelete by bool(Keys.CONFIRM_DELETE, true)

    /** "library", "albums" or "search". */
    var startTab by str(Keys.START_TAB, "library")
    /** "all", "days", "months" or "years". */
    var libraryView by str(Keys.LIBRARY_VIEW, "all")
    /** "all", "favourites", "edited", "photos" or "videos". */
    /** Library filters, comma-separated ("all", or any of favourites, edited, photos|videos, notinalbum, rating:N). */
    var libraryFilter by str(Keys.LIBRARY_FILTER, "all")
    /** View Options › Screenshots: off leaves screenshots out of the Library grid (they stay in Screenshots). */
    var showScreenshots by bool(Keys.SHOW_SCREENSHOTS, true)
    /** Edit › ••• › Appearance: "system", "dark" or "light". */
    var editorAppearance by str(Keys.EDITOR_APPEARANCE, "system")
    /** Markup › Signature: the signatures you made, kept for next time (this device only). */
    var signatures by str(Keys.SIGNATURES, "")
    /** Settings › Show Hidden Album (as on iPhone): off takes Hidden out of Collections and the sidebar. */
    var showHiddenAlbum by bool(Keys.SHOW_HIDDEN_ALBUM, true)
    /** Settings › Show Rating Controls (iOS 27): the stars in Info and the rating filter. */
    var showRatings by bool(Keys.SHOW_RATINGS, true)
    /** Settings › View Full HDR (as on iPhone): HDR photos and videos at their full brightness where the screen can. */
    var viewFullHdr by bool(Keys.FULL_HDR, true)
    /** People & Pets › Sort By: "photos" (most first) or "name". Favourites always come first. */
    var peopleSort by str(Keys.PEOPLE_SORT, "photos")
    /** "captured" (Date Captured, as iPhone's default) or "added" (Recently Added). */
    var librarySort by str(Keys.LIBRARY_SORT, "captured")
    /** Pinned Collections at the top of Collections, in order (as on iPhone; Modify changes them). */
    var pinnedCollections by str(Keys.PINNED, "favourites,recent_saved,places,videos,screenshots")
    /** Your last searches, newest first, one per line (on this device only). */
    var recentSearches by str(Keys.RECENT_SEARCHES, "")
    /** Live Photo effects you chose (Loop, Bounce, Long Exposure, Live Off), "id=Effect" per line; on this device only. */
    var liveEffects by str(Keys.LIVE_EFFECTS, "")
    /** The look last copied with Copy Edits (filter and Adjust values), for Paste Edits. */
    var copiedEdits by str(Keys.COPIED_EDITS, "")
    /** The look of each edited copy saved from here (JSON, "filename|date" → recipe), for Copy Edits in the viewer; this device only. */
    var editRecipes by str(Keys.EDIT_RECIPES, "")
    /** Collections: the sections' order (Reorder), which are collapsed, and the grid ("mixed", "large", "small"). */
    var collectionsOrder by str(Keys.COLLECTIONS_ORDER, "")
    var collectionsCollapsed by str(Keys.COLLECTIONS_COLLAPSED, "")
    var collectionsGrid by str(Keys.COLLECTIONS_GRID, "mixed")
    /** Tablet sidebar: headings folded away. */
    var sidebarCollapsed by str("sidebar_collapsed", "")

    var autoplayVideos by bool(Keys.AUTOPLAY, true)
    /** On by default, as in iOS 18.2+ (Settings › Photos › Loop Videos). */
    var loopVideos by bool(Keys.LOOP, true)
    /** The video scrubber: iPhone's thin progress bar ("bar") or the strip of frames ("frames"). */
    var videoScrubber by str("video_scrubber", "bar")
    var startMuted by bool(Keys.MUTED, false)
    var livePhotoAutoplay by bool(Keys.LIVE_AUTOPLAY, true)

    var slideshowSeconds by int(Keys.SLIDE_SECONDS, 4)
    var slideshowKenBurns by bool(Keys.SLIDE_KEN_BURNS, true)
    var slideshowShuffle by bool(Keys.SLIDE_SHUFFLE, false)
    /** "classic" (dissolve), "kenburns", "push", "origami" or "zoom". */
    var slideshowTheme by str("slideshow_theme", if (prefs.getBoolean(Keys.SLIDE_KEN_BURNS, true)) "kenburns" else "classic")
    /** Slideshow music: "none", a built-in style, or "custom" (your song from Memories). */
    var slideshowMusic by str("slideshow_music", "none")
    var slideshowRepeat by bool("slideshow_repeat", true)

    /** "random", "onthisday" or "favourites". */
    var widgetMode by str(Keys.WIDGET_MODE, "onthisday")

    /** "cloudflare", "quad9", "google" or "system". */
    var dnsProvider by str(Keys.DNS, "cloudflare")
    var hideInRecents by bool(Keys.HIDE_RECENTS, true)
    var recentlyViewedEnabled by bool(Keys.RECENTLY_VIEWED, false)

    var autoUpload by bool(Keys.AUTO_UPLOAD, false)
    var autoUploadWifiOnly by bool(Keys.AUTO_UPLOAD_WIFI, true)
    var autoUploadScreenshots by bool(Keys.AUTO_UPLOAD_SCREENSHOTS, true)

    var offlineVideos by bool(Keys.OFFLINE_VIDEOS, true)

    /** Launcher label preset (activity-alias name). */
    var launcherName by str(Keys.LAUNCHER_NAME, "CloudPhotos")

    /** Your own name for the app (companion app, Recents, lock screen). Empty = "Cloud Photos". */
    var customName by str(Keys.CUSTOM_NAME, "")
    /** Hide the original icon while your companion app is installed. */
    var hideOriginalIcon by bool(Keys.HIDE_ORIGINAL_ICON, false)

    val appName: String get() = customName.trim().ifEmpty { "Cloud Photos" }

    /** iOS 26-style Liquid Glass bars and buttons. */
    var liquidGlass by bool(Keys.LIQUID_GLASS, true)
    var checkUpdates by bool(Keys.CHECK_UPDATES, true)
    /** Newest change-log build whose "What's new" was dismissed. */
    var lastSeenChangelog by int(Keys.LAST_SEEN_CHANGELOG, 0)

    /** On-device AI search (picture contents). */
    var aiSearch by bool(Keys.AI_SEARCH, false)
    var aiChargingOnly by bool(Keys.AI_CHARGING_ONLY, false)

    /** Proton VPN: connect when the app opens / disconnect when you leave it. */
    var vpnAutoConnect by bool(Keys.VPN_AUTO_CONNECT, true)
    var vpnAutoDisconnect by bool(Keys.VPN_AUTO_DISCONNECT, true)
    /** Country name, or "" for the closest free country. */
    var vpnCountry by str(Keys.VPN_COUNTRY, "")
    var vpnFreeOnly by bool(Keys.VPN_FREE_ONLY, true)
    /** false = only Cloud Photos uses the VPN; true = the whole device. */
    var vpnWholeDevice by bool(Keys.VPN_WHOLE_DEVICE, false)
    /** Don't contact iCloud at all unless the VPN is connected. */
    var vpnRequire by bool(Keys.VPN_REQUIRE, false)

    /** Run the screen at its highest refresh rate (e.g. 120 / 144 Hz). */
    var highRefresh by bool(Keys.HIGH_REFRESH, true)
    /** Big screens: a sidebar instead of the tab bar. */
    var sidebar by bool(Keys.SIDEBAR, true)
    /** Big screens: open photos next to the grid instead of over it. */
    /** Photos open beside the grid on big screens. Off by default: iPad's Photos opens them full screen. */
    var splitViewer by bool(Keys.SPLIT_VIEWER, false)
    /** Share HEIC photos as JPEG ("Most Compatible"). */
    var shareCompatible by bool(Keys.SHARE_COMPATIBLE, false)
    /** Share › Options (as on iPhone), kept as the defaults for every share. */
    var shareLocation by bool("share_location", true)
    var shareCaptions by bool("share_captions", true)
    var shareAllData by bool("share_all_data", false)
    /** "automatic", "current" or "compatible" (the old Most Compatible switch decides the first default). */
    var shareFormat by str("share_format", if (prefs.getBoolean(Keys.SHARE_COMPATIBLE, false)) "automatic" else "current")

    /** Memories you deleted, favourited, renamed or made (MemoryEdits), kept on this device. */
    var memoryEdits by str("memory_edits", "")
    /** What you imported from cameras and cards ("when|name|size" lines), for Collections › Imports. */
    var imports by str("imports", "")
    /** Settings › Show Featured Content: Featured Photos, Wallpaper Suggestions and featured widgets. */
    var showFeatured by bool("show_featured", true)
    /** Settings › Show Holiday Events in Memories. */
    var showHolidays by bool("show_holidays", true)

    /** On-device AI: find faces and group them into People. */
    var aiPeople by bool(Keys.AI_PEOPLE, false)
    /** On-device AI: read the text in photos (search it, copy it). */
    var aiText by bool(Keys.AI_TEXT, false)
    /** Asked once (first touch and hold on a photo) whether to get the subject-lifting model. */
    var subjectLiftAsked by bool(Keys.SUBJECT_LIFT_ASKED, false)

    /** Daily "On This Day" notification. */
    var memoriesNotify by bool(Keys.MEMORIES_NOTIFY, false)
    /** Memory soundtrack: "gentle", "bright", "dreamy", "custom" or "none". */
    var memoryMusic by str(Keys.MEMORY_MUSIC, "gentle")
    var memoryMusicUri by str(Keys.MEMORY_MUSIC_URI, "")
    var memoryMusicName by str(Keys.MEMORY_MUSIC_NAME, "")
    /** Places: show the OpenStreetMap map (loads map pictures from openstreetmap.org). */
    var placesMap by bool(Keys.PLACES_MAP, false)

    /** Temporary cache for videos and GIFs: size limit in MB (0 = off). */
    var mediaCacheMb by int(Keys.MEDIA_CACHE_MB, 1024)
    /** How long cached videos are kept: "session" (until the app closes), "day", "week" or "month". */
    var mediaCacheKeep by str(Keys.MEDIA_CACHE_KEEP, "week")

    /** On This Device: where it looks (see DeviceSources; empty = every folder). */
    var deviceSources by str(Keys.DEVICE_SOURCES, "")
    /** On This Device: the folder shown ("" = all of them). */
    var deviceFolder by str(Keys.DEVICE_FOLDER, "")
    /** On This Device: the Library's filter ("all", or one of DeviceFilter.OPTIONS). */
    var deviceFilter by str(Keys.DEVICE_FILTER, "all")
    /** On This Device: Years, Months or All (as the iCloud Library). */
    var deviceView by str(Keys.DEVICE_VIEW, "all")
    /** On This Device: Sort By "captured" (Date Captured) or "added" (Recently Added). */
    var deviceSort by str(Keys.DEVICE_SORT, "captured")
    /** On This Device: View Options › Screenshots (shown in the Library). */
    var deviceScreenshots by bool(Keys.DEVICE_SCREENSHOTS, true)
    /** On This Device: the Collections sections folded away. */
    var deviceCollapsed by str(Keys.DEVICE_COLLAPSED, "")
    /** The "Photos" home-screen shortcut asks for your fingerprint (or PIN) every time it opens. */
    var photosLock by bool(Keys.PHOTOS_LOCK, false)
    /** The home-screen shortcut's name. */
    var photosShortcutName by str(Keys.PHOTOS_SHORTCUT_NAME, "Photos")

    fun raw(): SharedPreferences = prefs

    companion object {
        val ACCENTS = listOf(
            "Blue" to 0xFF007AFF,
            "Purple" to 0xFFAF52DE,
            "Pink" to 0xFFFF2D55,
            "Red" to 0xFFFF3B30,
            "Orange" to 0xFFFF9500,
            "Yellow" to 0xFFFFB800,
            "Green" to 0xFF34C759,
            "Teal" to 0xFF30B0C7,
            "Indigo" to 0xFF5856D6,
            "Graphite" to 0xFF8E8E93,
        )

        /** Launcher name presets → activity-alias class suffix (see AndroidManifest). */
        val LAUNCHER_NAMES = listOf(
            "CloudPhotos" to "Cloud Photos",
            "Photos" to "Photos",
            "Gallery" to "Gallery",
            "Pictures" to "Pictures",
            "Memories" to "Memories",
            "Album" to "Album",
            "Cloud" to "Cloud",
        )
    }
}
