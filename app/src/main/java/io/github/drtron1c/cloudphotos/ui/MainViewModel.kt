package io.github.drtron1c.cloudphotos.ui

import android.app.Application
import android.content.Intent
import android.graphics.Bitmap
import coil3.request.allowHardware
import coil3.toBitmap
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.drtron1c.cloudphotos.BuildConfig
import io.github.drtron1c.cloudphotos.ai.ModelState
import io.github.drtron1c.cloudphotos.ai.SmartIndexWorker
import io.github.drtron1c.cloudphotos.CloudPhotosApp
import io.github.drtron1c.cloudphotos.update.ChangeEntry
import io.github.drtron1c.cloudphotos.update.Changelog
import io.github.drtron1c.cloudphotos.vpn.VpnState
import io.github.drtron1c.cloudphotos.auth.AuthException
import io.github.drtron1c.cloudphotos.auth.AuthOutcome
import io.github.drtron1c.cloudphotos.auth.CodeDelivery
import io.github.drtron1c.cloudphotos.auth.TrustedPhone
import io.github.drtron1c.cloudphotos.auth.TwoFactorInfo
import io.github.drtron1c.cloudphotos.net.SessionExpiredException
import io.github.drtron1c.cloudphotos.photos.AlbumKind
import io.github.drtron1c.cloudphotos.photos.AlbumSpec
import io.github.drtron1c.cloudphotos.photos.Asset
import io.github.drtron1c.cloudphotos.photos.Uniquify
import io.github.drtron1c.cloudphotos.photos.AssetList
import io.github.drtron1c.cloudphotos.photos.IndexEntry
import io.github.drtron1c.cloudphotos.photos.LocalCopies
import io.github.drtron1c.cloudphotos.photos.LibraryIndex
import io.github.drtron1c.cloudphotos.photos.MediaList
import io.github.drtron1c.cloudphotos.photos.SharedAlbum
import io.github.drtron1c.cloudphotos.photos.StaticList
import io.github.drtron1c.cloudphotos.photos.SubsetList
import io.github.drtron1c.cloudphotos.photos.UserAlbum
import io.github.drtron1c.cloudphotos.photos.Version
import io.github.drtron1c.cloudphotos.identity.CustomLauncher
import io.github.drtron1c.cloudphotos.identity.LauncherApk
import io.github.drtron1c.cloudphotos.settings.AppIdentity
import io.github.drtron1c.cloudphotos.settings.Keys
import io.github.drtron1c.cloudphotos.work.AutoUploadWorker
import io.github.drtron1c.cloudphotos.work.OfflineWorker
import io.github.drtron1c.cloudphotos.work.WidgetWorker
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.UnknownHostException
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

sealed interface Phase {
    data object Starting : Phase
    data class Login(val appleId: String, val error: String? = null, val busy: Boolean = false) : Phase
    data class TwoFactor(
        val info: TwoFactorInfo,
        val error: String? = null,
        val busy: Boolean = false,
        val notice: String? = null,
    ) : Phase
    data class Waiting(val message: String) : Phase
    data class Failed(val message: String) : Phase
    data object Ready : Phase
}

/** The activity side of picture-in-picture (kept weakly by the view model). */
interface PipHost {
    fun setPipCandidate(playing: Boolean, w: Int, h: Int)
    fun enterPipNow()
}

sealed interface Route {
    /** A grid of any registered list (album, shared album, search results, utilities…). */
    data class Grid(val key: String) : Route
    data class Viewer(val key: String, val index: Int) : Route
    data class Slideshow(val key: String, val index: Int) : Route
    data class Editor(val key: String, val index: Int) : Route
    data object Settings : Route
    data object AllAlbums : Route
    data object AppIdentity : Route
    data object Vpn : Route
    data object Memories : Route
    data class MemoryPlayer(val id: String) : Route
    data object People : Route
    data class Person(val id: String) : Route
    data object Places : Route
    data object Similar : Route
    data object Trips : Route
    /** Import from a camera, SD card or USB drive (as on iPad). */
    data object Import : Route
    /** On This Device's folders, syncing to iCloud and the "Photos" home-screen shortcut. */
    data object DeviceSettings : Route
    /** On This Device's Collections (Recent Days, Albums, Media Types, Utilities), as iCloud's. */
    data object DeviceCollections : Route
    /** Every folder on this device, as albums (Collections › Albums ›). */
    data object DeviceAlbums : Route
    data class Trim(val key: String, val index: Int) : Route

    /** Covers the whole window (photo viewer, slideshow, editor…), even next to a sidebar. */
    val fullScreen: Boolean
        get() = this is Viewer || this is Slideshow || this is Editor || this is MemoryPlayer || this is Trim
}

enum class Tab {
    Library, Albums, Search,
    /** On This Device: photos and videos on this device (not in iCloud). */
    Device,
}

/** One block in the Days view: a day header or a photo position. */
sealed interface GridEntry {
    data class Header(val title: String, val subtitle: String?, val key: String) : GridEntry
    data class Item(val index: Int) : GridEntry
}

/** A month or year card in the Months / Years views. */
data class Period(val key: String, val title: String, val subtitle: String, val first: Int, val last: Int, val cover: Int)

/** Export: either [assets], or all of [list]. */
class ExportRequest(val title: String, val assets: List<Asset>, val list: MediaList?) {
    val size get() = if (assets.isNotEmpty()) assets.size else list?.count ?: 0
}

/** Marks drags that start in Cloud Photos (so dropping them back in doesn't re-upload). */
val DRAG_FROM_HERE = Any()

/** The on-device Utilities collections, in iPhone's order. */
val UTILITY_KINDS = listOf("receipts", "handwriting", "illustrations", "qr", "documents", "ids")
val UTILITY_TITLES = mapOf(
    "receipts" to "Receipts", "handwriting" to "Handwriting", "illustrations" to "Illustrations",
    "qr" to "QR Codes", "documents" to "Documents", "ids" to "Identity Documents",
)
val UTILITY_ICONS = mapOf(
    "receipts" to "receipts", "handwriting" to "handwriting", "illustrations" to "illustrations",
    "qr" to "qr", "documents" to "documents", "ids" to "ids",
)

/** The photo's thumbnail under your finger while dragging it to another app. */
class ThumbShadow(view: android.view.View, private val bmp: Bitmap) : android.view.View.DragShadowBuilder(view) {
    private val side = (view.resources.displayMetrics.density * 120).toInt()
    private val w = if (bmp.width >= bmp.height) side else side * bmp.width / bmp.height.coerceAtLeast(1)
    private val h = if (bmp.height >= bmp.width) side else side * bmp.height / bmp.width.coerceAtLeast(1)

    override fun onProvideShadowMetrics(outShadowSize: android.graphics.Point, outShadowTouchPoint: android.graphics.Point) {
        outShadowSize.set(w.coerceAtLeast(1), h.coerceAtLeast(1))
        outShadowTouchPoint.set(w / 2, h / 2)
    }

    override fun onDrawShadow(canvas: android.graphics.Canvas) {
        canvas.drawBitmap(bmp, null, android.graphics.Rect(0, 0, w, h), android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG))
    }
}

/**
 * Everything the screens show and do. [deviceOnly]: the "Photos" home-screen shortcut — only what's
 * on this device, opened straight away (no iCloud sign-in, nothing goes online unless you upload).
 */
class MainViewModel @JvmOverloads constructor(app: Application, val deviceOnly: Boolean = false) : AndroidViewModel(app) {
    private val graph = (app as CloudPhotosApp).graph
    val settings = graph.settings
    val imageLoader get() = graph.imageLoader
    val http get() = graph.http
    val mediaCache get() = graph.mediaCache
    val vpn get() = graph.vpn
    val updates get() = graph.updates
    private val prefs get() = graph.prefs

    var phase by mutableStateOf<Phase>(Phase.Starting)
        private set
    /** The sign-in at start-up (declared before init, which starts it). */
    private var startupJob: kotlinx.coroutines.Job? = null
    /** What the launch screen says is happening (declared before init: start-up begins there). */
    var startupStatus by mutableStateOf("Starting…")
        private set
    var tab by mutableStateOf(
        when (settings.startTab) {
            "albums" -> Tab.Albums
            "search" -> Tab.Search
            "device" -> Tab.Device
            else -> Tab.Library
        }
    )
    val stack = mutableStateListOf<Route>()
    /** List key + index the viewer was closed on, so the grid can scroll to it. */
    var lastViewed by mutableStateOf<Pair<String, Int>?>(null)
    var librarySelecting by mutableStateOf(false)
    /** Bumped when the Library tab is tapped again: jump to the newest photos. */
    var scrollToNewest by mutableIntStateOf(0)
    /** Where a Years/Months tap should land in the next view: (view, position). */
    var pendingJump by mutableStateOf<Pair<String, Int>?>(null)
    private var lastForegroundCheck = 0L

    /** No connection at start-up, showing albums kept offline. */
    var offlineMode by mutableStateOf(false)
        private set

    /** Whether opening asks for your fingerprint: the app's own lock, or the "Photos" shortcut's. */
    val lockOn: Boolean get() = if (deviceOnly) settings.photosLock else settings.lockApp

    var locked by mutableStateOf(lockOn)
        private set
    /** Set while the photo picker / share sheet is open so returning doesn't re-lock. */
    var expectingExternal = false

    var userAlbums by mutableStateOf<List<UserAlbum>>(emptyList())
        private set
    var sharedAlbums by mutableStateOf<List<SharedAlbum>>(emptyList())
        private set
    var albumsLoading by mutableStateOf(false)
        private set
    var zones by mutableStateOf(listOf("PrimarySync"))
        private set
    val zone get() = settings.zone

    var busy by mutableStateOf<String?>(null)
        private set
    var uploadStatus by mutableStateOf<String?>(null)
        private set
    var rememberPassword by mutableStateOf(graph.authState.savedPassword != null)
        private set
    /** Names of downloaded offline files (kept in memory so cells don't touch the disk). */
    private var offlineNames by mutableStateOf<Set<String>>(emptySet())
    var offlineAlbums by mutableStateOf<List<AlbumSpec>>(emptyList())
        private set
    var recentlyViewed by mutableStateOf<List<String>>(emptyList())
        private set

    val appleId get() = graph.authState.appleId
    val fullName get() = graph.authState.fullName
    val canUpload get() = graph.authState.photosUploadUrl != null && !offlineMode

    val index = LibraryIndex(graph.photos, viewModelScope, graph.indexDir)

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val messages: SharedFlow<String> = _messages

    private val lists = HashMap<String, MediaList>()
    private val reauthMutex = Mutex()

    /** Change-log sections to announce after an update (declared before init, which fills it). */
    var whatsNew by mutableStateOf<List<ChangeEntry>>(emptyList())

    // Your own app name & icon (declared before init, which reads them).
    /** Picture handed over by the viewer's "Use as App Icon". */
    var iconSource by mutableStateOf<Any?>(null)
    /** Label of the installed companion app, or null when it isn't installed. */
    var companionLabel by mutableStateOf<String?>(null)
    /** Bumped whenever the saved name / picture change. */
    var identityVersion by mutableIntStateOf(0)
    var needsInstallPermission by mutableStateOf(false)
    var companionConflict by mutableStateOf(false)
    private var pendingCompanion: Pair<String, Bitmap>? = null

    // ---------------- On This Device (declared before init, which uses them) ----------------

    /** A change Android asks you to confirm (moving to its bin, favouriting…): shown by DeviceRequestHost. */
    class DeviceRequest(val sender: android.content.IntentSender, val onResult: (Boolean) -> Unit)

    /** Whether the app may see the photos and videos on this device (all, only ones you picked, none). */
    var deviceAccess by mutableStateOf(io.github.drtron1c.cloudphotos.photos.DeviceMedia.access(app))
        private set
    /** Where On This Device looks (Settings › On This Device › Folders). */
    var deviceSources by mutableStateOf(io.github.drtron1c.cloudphotos.photos.DeviceSources.decode(settings.deviceSources))
        private set
    /** The folders On This Device shows (for its folder menu), newest first. */
    var deviceFolders by mutableStateOf<List<io.github.drtron1c.cloudphotos.photos.DeviceFolder>>(emptyList())
        private set
    /** Every folder of photos / videos Android knows about (for choosing folders). */
    var deviceAllFolders by mutableStateOf<List<io.github.drtron1c.cloudphotos.photos.DeviceFolder>>(emptyList())
        private set
    /** Names of the folders added with the folder picker. */
    var deviceTreeNames by mutableStateOf<Map<String, String>>(emptyMap())
        private set
    /** Device items already in iCloud: uploaded from here, or saved from iCloud by this app. */
    var deviceUploaded by mutableStateOf<Set<String>>(emptySet())
    /** What On This Device's Collections show (counts, covers, Recent Days), from the last read of the device. */
    var deviceSummary by mutableStateOf(io.github.drtron1c.cloudphotos.photos.DeviceSummary.EMPTY)
        private set
    /** The "Photos" window's tab: Library or Collections (Tab.Library / Tab.Albums). */
    var deviceWindowTab by mutableStateOf(Tab.Library)
    var deviceRequest by mutableStateOf<DeviceRequest?>(null)
    /** The "Photos" shortcut, with the app locked: iCloud actions there ask for the app's unlock first. */
    private var deviceGuardPassed = false
    private val deviceScanLock = Mutex()
    @Volatile private var deviceScanCache: List<io.github.drtron1c.cloudphotos.photos.DeviceItem>? = null
    @Volatile private var deviceScanGeneration = 0
    private var deviceObserver: android.database.ContentObserver? = null
    private var deviceChangeJob: kotlinx.coroutines.Job? = null
    /** The device changed while a photo of it was open: reload once it's closed (so it doesn't jump). */
    private var deviceStale = false
    private var deviceWatching = false
    /** An upload from On This Device has been seen running (so its end is announced once). */
    private var deviceUploadSeen = false

    init {
        if (deviceOnly) startDeviceOnly() else startApp()
        watchDeviceUploads()
    }

    /** The "Photos" home-screen shortcut: straight to what's on this device. */
    private fun startDeviceOnly() {
        tab = Tab.Device
        watchDevice()
    }

    private fun startApp() {
        graph.photos.zoneName = zone
        graph.reauthHandler = { reauthenticate() }
        recentlyViewed = loadRecentlyViewed()
        refreshOffline()
        refreshCompanion()
        loadWhatsNew()
        // Start-up first: it brings the VPN up (if set) before anything else goes online.
        startupJob = viewModelScope.launch { startup() }
        // Smart Search can search what's already analysed straight away; the analysing itself starts
        // once your library is open (see scheduleBackgroundWork), never racing the sign-in.
        if (settings.aiSearch || settings.aiPeople || settings.aiText) {
            viewModelScope.launch { smart.index(); vision.load() }
        }
        io.github.drtron1c.cloudphotos.settings.AppShortcuts.publish(getApplication())
        if (settings.memoriesNotify) io.github.drtron1c.cloudphotos.memories.OnThisDayWorker.schedule(getApplication(), true)
        viewModelScope.launch {
            CustomLauncher.events.collect {
                toast(it)
                refreshCompanion()
            }
        }
    }

    fun toast(msg: String) {
        _messages.tryEmit(msg)
    }

    private fun friendly(e: Throwable): String = when (e) {
        is AuthException -> e.message ?: "Sign-in failed."
        is UnknownHostException -> e.message?.takeIf { it.contains("encrypted DNS") } ?: "You're offline. Check your internet connection."
        is SessionExpiredException -> "Your iCloud session expired. Please sign in again."
        is IOException -> e.message ?: "Network error."
        else -> e.message ?: e.javaClass.simpleName
    }

    // ---------------- sign-in ----------------

    /**
     * Device tests: opens the library from [AppGraph.photos] (a made-up stand-in) as if signed in,
     * without any of the real sign-in, so screens can be photographed with sample pictures.
     */
    @androidx.annotation.VisibleForTesting
    internal fun openForPreview() {
        startupJob?.cancel()
        offlineMode = false
        zones = listOf("PrimarySync")
        phase = Phase.Ready
        index.open(zone)
        watchLibraryForIndex()
        loadAlbums()
    }

    private suspend fun startup() {
        startupStatus = "Starting…"
        phase = Phase.Starting
        val auth = graph.auth
        // Proton VPN first, so nothing reaches the network outside it.
        if (vpn.shouldAutoConnect()) {
            startupStatus = "Connecting to Proton VPN…"
            val ok = vpn.connect()
            if (!ok && settings.vpnRequire) {
                phase = Phase.Failed(
                    "Proton VPN couldn't connect, and “Only use the internet through the VPN” is on, so Cloud Photos is waiting. " +
                        ((vpn.state.value as? VpnState.Failed)?.message ?: "")
                )
                return
            }
        }
        // Online now (through the VPN, if used): look for a newer build. (Checking any earlier
        // raced the VPN, failed, and then didn't look again for half an hour.)
        updates.checkOnLaunch()
        startupStatus = "Signing in to iCloud…"
        try {
            if (auth.resume()) {
                afterSignedIn(); return
            }
            val silent = runCatching { auth.silentSignIn() }.getOrNull()
            when (silent) {
                is AuthOutcome.SignedIn -> { afterSignedIn(); return }
                is AuthOutcome.NeedsTwoFactor -> { phase = Phase.TwoFactor(silent.info); return }
                null -> Unit
            }
            phase = Phase.Login(graph.authState.appleId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            if (e is IOException && e !is SessionExpiredException) {
                if (offlineAlbums.isNotEmpty() && withContext(Dispatchers.IO) { graph.offline.hasAnyContent(prefs) }) {
                    enterOfflineMode(); return
                }
                phase = Phase.Failed(if (e is UnknownHostException) friendly(e) else "Couldn't reach iCloud: ${friendly(e)}")
            } else {
                phase = Phase.Login(graph.authState.appleId, friendly(e))
            }
        }
    }

    private fun enterOfflineMode() {
        offlineMode = true
        lists.clear()
        phase = Phase.Ready
        toast("You're offline — showing albums kept on this device")
    }

    fun retryStartup() {
        offlineMode = false
        lists.clear()
        startupJob = viewModelScope.launch { startup() }
    }

    fun signIn(appleId: String, password: String, remember: Boolean) {
        if (appleId.isBlank() || password.isEmpty()) return
        phase = Phase.Login(appleId, busy = true)
        viewModelScope.launch {
            try {
                when (val r = graph.auth.signIn(appleId, password)) {
                    is AuthOutcome.SignedIn -> {
                        graph.auth.rememberPassword(if (remember) password else null)
                        rememberPassword = remember
                        afterSignedIn()
                    }
                    is AuthOutcome.NeedsTwoFactor -> {
                        graph.auth.rememberPassword(if (remember) password else null)
                        rememberPassword = remember
                        phase = Phase.TwoFactor(r.info)
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                phase = Phase.Login(appleId, friendly(e))
            }
        }
    }

    fun submitCode(code: String) {
        val p = phase as? Phase.TwoFactor ?: return
        if (p.busy) return
        phase = p.copy(busy = true, error = null)
        viewModelScope.launch {
            try {
                graph.auth.verifyCode(code, p.info.delivery)
                afterSignedIn()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                phase = p.copy(busy = false, error = friendly(e), notice = null)
            }
        }
    }

    fun resendToDevices() {
        val p = phase as? Phase.TwoFactor ?: return
        viewModelScope.launch {
            graph.auth.pushToDevices()
            phase = p.copy(info = p.info.copy(delivery = CodeDelivery.Devices), error = null, notice = "A new code was sent to your devices.")
        }
    }

    fun sendSms(phone: TrustedPhone) {
        val p = phase as? Phase.TwoFactor ?: return
        viewModelScope.launch {
            try {
                graph.auth.sendSms(phone)
                phase = p.copy(info = p.info.copy(delivery = CodeDelivery.Sms(phone)), error = null, notice = "Code sent by text to ${phone.number}.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                phase = p.copy(error = friendly(e))
            }
        }
    }

    fun cancelSignIn() {
        phase = Phase.Login(graph.authState.appleId)
    }

    private suspend fun afterSignedIn() {
        offlineMode = false
        phase = Phase.Waiting("Opening your library…")
        try {
            graph.auth.ensureWebAccess { msg -> phase = Phase.Waiting(msg) }
            phase = Phase.Waiting("Opening your library…")
            val available = runCatching { graph.photos.zones() }.getOrDefault(listOf("PrimarySync"))
            zones = available.filter { it == "PrimarySync" || it.startsWith("SharedSync") }.ifEmpty { listOf("PrimarySync") }
            if (zone !in zones) setZoneInternal("PrimarySync")
            var state = graph.photos.indexingState()
            var tries = 0
            while (state != "FINISHED" && tries < 10) {
                phase = Phase.Waiting("iCloud is still preparing your library for the web…")
                delay(6000)
                state = graph.photos.indexingState()
                tries++
            }
            if (state != "FINISHED") {
                phase = Phase.Failed("iCloud hasn't finished preparing your photo library for web access yet. Try again in a few minutes.")
                return
            }
            phase = Phase.Ready
            index.open(zone)
            watchLibraryForIndex()
            loadAlbums()
            scheduleBackgroundWork()
            consumePendingOpen()
        } catch (e: CancellationException) {
            throw e
        } catch (e: SessionExpiredException) {
            phase = Phase.Login(graph.authState.appleId, friendly(e))
        } catch (e: Throwable) {
            phase = Phase.Failed(friendly(e))
        }
    }

    private var indexWatcherStarted = false

    /** Bumped once the Library list exists, so the watcher below sees its count. */
    private var libraryListMade by mutableIntStateOf(0)

    private fun watchLibraryForIndex() {
        if (indexWatcherStarted) return
        indexWatcherStarted = true
        // Make the Library list outside any snapshot (one made while snapshotFlow is reading
        // never reported its count, so the index never started), then follow its count.
        viewModelScope.launch {
            snapshotFlow { Triple(phase == Phase.Ready && !offlineMode, zone, settings.newestOnTop) }
                .collect { (ready, _, _) -> if (ready) { list(AlbumSpec.LIBRARY); libraryListMade++ } }
        }
        viewModelScope.launch {
            snapshotFlow {
                libraryListMade
                if (phase == Phase.Ready && !offlineMode) lists[keyFor(AlbumSpec.LIBRARY)]?.count ?: -1 else -1
            }
                .distinctUntilChanged()
                .collect { if (it > 0) index.sync(it) }
        }
    }

    private fun scheduleBackgroundWork() {
        val ctx = getApplication<Application>()
        AutoUploadWorker.schedule(ctx, settings.autoUpload, settings.autoUploadWifiOnly)
        OfflineWorker.schedule(ctx, offlineAlbums.isNotEmpty())
        // On-device analysis (Smart Search, People, text) — now that you're signed in.
        graph.sessionReady = true
        if (settings.aiSearch || settings.aiPeople || settings.aiText) {
            if (aiStatus().startsWith("Waiting for you to sign in")) {
                prefs.edit().putString(Keys.AI_STATUS, if (settings.aiChargingOnly) "Waiting until your device is charging" else "Starting…").apply()
            }
            SmartIndexWorker.start(ctx, settings)
        }
    }

    /** CloudKit rejected us mid-session: try to quietly get a new session. */
    private suspend fun reauthenticate(): Boolean = reauthMutex.withLock {
        withContext(Dispatchers.Main) {
            val auth = graph.auth
            if (runCatching { auth.resume() }.getOrDefault(false)) return@withContext true
            when (val r = runCatching { auth.silentSignIn() }.getOrNull()) {
                is AuthOutcome.SignedIn -> true
                is AuthOutcome.NeedsTwoFactor -> {
                    graph.sessionReady = false
                    phase = Phase.TwoFactor(r.info); false
                }
                null -> {
                    graph.sessionReady = false
                    phase = Phase.Login(graph.authState.appleId, "Your iCloud session expired. Please sign in again.")
                    false
                }
            }
        }
    }

    fun signOut() {
        viewModelScope.launch {
            busy = "Signing out…"
            graph.sessionReady = false
            graph.auth.signOut()
            lists.clear()
            userAlbums = emptyList()
            sharedAlbums = emptyList()
            stack.clear()
            tab = Tab.Library
            rememberPassword = false
            settings.autoUpload = false
            // Markup's saved signatures are personal: they go with the account.
            settings.signatures = ""
            // So are your memories' titles, the ones you made, and what the widget knows.
            settings.memoryEdits = ""
            settings.imports = ""
            importItems = null
            memoryEdits = io.github.drtron1c.cloudphotos.memories.MemoryEdits()
            withContext(Dispatchers.IO) { io.github.drtron1c.cloudphotos.work.WidgetFeed.clear(getApplication<Application>().filesDir) }
            prefs.edit().remove("widget_album").remove("widget_album_title").remove("widget_person_name").apply()
            withContext(Dispatchers.IO) { io.github.drtron1c.cloudphotos.work.ShuffleWallpaper.clear(getApplication()); Stickers.deleteAll() }
            refreshShuffleCount()
            AutoUploadWorker.schedule(getApplication(), false, true)
            // Nothing waits to go up to the next account, and the "uploaded" marks were for this one.
            io.github.drtron1c.cloudphotos.work.DeviceUploadWorker.clear(getApplication())
            withContext(Dispatchers.IO) { io.github.drtron1c.cloudphotos.photos.DeviceMedia.forgetUploaded(getApplication()) }
            deviceUploaded = emptySet()
            // Leave nothing of the library behind on this device.
            clearOffline()
            clearRecentlyViewed()
            offlineMode = false
            index.reset()
            withContext(Dispatchers.IO) { imageLoader.diskCache?.clear() }
            imageLoader.memoryCache?.clear()
            busy = null
            phase = Phase.Login(graph.authState.appleId)
        }
    }

    // ---------------- lists ----------------

    private fun handleError(e: Throwable) {
        if (e is CancellationException) return
        if (e is SessionExpiredException) {
            if (phase is Phase.Ready && !offlineMode) phase = Phase.Login(graph.authState.appleId, friendly(e))
            return
        }
        if (offlineMode) return
        toast(friendly(e))
    }

    private fun keyFor(spec: AlbumSpec): String = when (spec.kind) {
        AlbumKind.Shared, AlbumKind.Virtual, AlbumKind.Device -> spec.key + if (settings.newestOnTop) "/t" else "/b"
        else -> spec.key + "@" + zone + (if (settings.newestOnTop) "/t" else "/b") + (if (offlineMode) "/offline" else "")
    }

    /** The list for a CloudKit / shared album (created on first use). */
    fun list(spec: AlbumSpec): MediaList {
        val key = keyFor(spec)
        return lists.getOrPut(key) { create(spec, key).also { it.start() } }
    }

    fun listByKey(key: String): MediaList? = lists[key]

    private fun create(spec: AlbumSpec, key: String): MediaList {
        val newestTop = settings.newestOnTop
        // On this device: read from the device (works offline, and without iCloud).
        if (spec.kind == AlbumKind.Device) {
            watchDevice()
            return io.github.drtron1c.cloudphotos.photos.DeviceList(key, spec, viewModelScope, { e -> if (e !is CancellationException) toast(friendly(e)) }) {
                deviceItems(spec, newestTop)
            }
        }
        if (offlineMode) {
            return StaticList(key, spec, viewModelScope, ::handleError, staleMs = 0) {
                val all = withContext(Dispatchers.IO) { graph.offline.manifest(spec.key) } ?: emptyList()
                // Hidden photos stay out of everything but Hidden, offline copies included.
                val items = if (spec.kind == AlbumKind.Hidden || spec.kind == AlbumKind.Deleted) all else all.filter { !it.isHidden && !it.isDeleted }
                if (newestTop) items.reversed() else items
            }
        }
        return when (spec.kind) {
            AlbumKind.Shared -> StaticList(key, spec, viewModelScope, ::handleError) {
                val album = SharedAlbum.fromJson(JSONObject(spec.filterJson ?: "{}"))
                val items = graph.photos.sharedAlbumAssets(album)
                if (newestTop) items.reversed() else items
            }
            else -> AssetList(key, spec, graph.photos, viewModelScope, newestTop, ::handleError)
        }
    }

    private fun library(): AssetList? = list(AlbumSpec.LIBRARY) as? AssetList

    val indexMatchesLibrary: Boolean
        get() {
            // Only looks: never starts the library list (this is read inside snapshotFlow blocks,
            // which mustn't change anything). Reading libraryListMade re-runs them once it's made.
            libraryListMade
            val lib = lists[keyFor(AlbumSpec.LIBRARY)] as? AssetList ?: return false
            return index.ready && lib.count >= 0 && index.entries.size == lib.count
        }

    /**
     * A collection computed from the library index (search results, filters, utilities).
     * Returns null while the index is still being built.
     */
    fun virtualList(
        id: String,
        title: String,
        icon: String = "photo",
        order: ((List<IndexedValue<IndexEntry>>) -> List<IndexedValue<IndexEntry>>)? = null,
        filter: (IndexEntry) -> Boolean,
    ): MediaList? {
        val lib = library() ?: return null
        if (!indexMatchesLibrary) return null
        val matches = index.entries.withIndex().filter { filter(it.value) }
        val ordered = order?.invoke(matches) ?: matches.sortedBy { lib.positionOfRank(it.index) }
        val spec = AlbumSpec.virtual(id, title, icon)
        val list = SubsetList(
            key = keyFor(spec),
            spec = spec,
            base = lib,
            positions = ordered.map { lib.positionOfRank(it.index) },
            ids = ordered.map { it.value.id },
            onMoved = { viewModelScope.launch { indexOutOfStep() } },
        )
        lists[list.key] = list
        return list
    }

    fun openList(list: MediaList) = open(Route.Grid(list.key))

    fun openAlbum(spec: AlbumSpec) = openList(list(spec))

    // ----- utilities / filters / search built on the index -----

    private val zoneId: ZoneId get() = ZoneId.systemDefault()
    private fun day(millis: Long): LocalDate = Instant.ofEpochMilli(millis).atZone(zoneId).toLocalDate()

    fun recentlyEditedList() = virtualList("edited", "Recently Edited", "edited") { it.edited }

    // ----- album membership (the "Not in an Album" filter and Merge) -----

    private var membership: Map<String, Set<String>>? = null
    private val membershipLock = kotlinx.coroutines.sync.Mutex()
    /** Every item that's in at least one of your albums (null until looked up). */
    var inAnyAlbum by mutableStateOf<Set<String>?>(null)
        private set
    private var membershipJob: kotlinx.coroutines.Job? = null

    private suspend fun idsOf(spec: AlbumSpec): Set<String> {
        val total = graph.photos.count(spec)
        val ids = HashSet<String>()
        var start = 0
        while (start < total) {
            val page = graph.photos.page(spec, start, 100)
            if (page.isEmpty()) break
            page.forEach { ids += it.id }
            start += page.size
        }
        return ids
    }

    /** Which items each of your albums holds (album record name → item ids). */
    suspend fun albumMembership(fresh: Boolean = false): Map<String, Set<String>> = membershipLock.withLock {
        if (!fresh) membership?.let { return@withLock it }
        val out = HashMap<String, Set<String>>()
        withContext(Dispatchers.IO) { for (al in userAlbums) out[al.recordName] = idsOf(AlbumSpec.user(al.recordName, al.title)) }
        membership = out
        inAnyAlbum = out.values.flatten().toHashSet()
        out
    }

    private fun loadAlbumMembership() {
        if (membershipJob?.isActive == true) return
        membershipJob = viewModelScope.launch {
            runCatching { albumMembership() }.onFailure { if (it is CancellationException) throw it; handleError(it) }
        }
    }

    private fun albumsChanged() {
        membership = null
        if (inAnyAlbum != null) { inAnyAlbum = null; loadAlbumMembership() }
    }

    /** Screenshots (for View Options › Screenshots off). */
    var screenshotIds by mutableStateOf<Set<String>?>(null)
        private set
    private var screenshotJob: kotlinx.coroutines.Job? = null

    private fun loadScreenshots() {
        if (screenshotJob?.isActive == true) return
        screenshotJob = viewModelScope.launch {
            runCatching { screenshotIds = withContext(Dispatchers.IO) { idsOf(AlbumSpec.SCREENSHOTS) } }
                .onFailure { if (it is CancellationException) throw it; handleError(it) }
        }
    }

    /** The Library's filters, as a set (empty = All Items). */
    fun libraryFilters(): Set<String> =
        settings.libraryFilter.split(',').map { it.trim() }.filter { it.isNotEmpty() && it != "all" }.toSet()

    /** Still looking up what a filter needs (album contents, screenshots). */
    val filterLoading: Boolean
        get() = ("notinalbum" in libraryFilters() && inAnyAlbum == null) || (!settings.showScreenshots && screenshotIds == null)

    /**
     * The Library with iPhone's filters combined (Favourites, Edited, Photos or Videos, Not in an
     * Album, a star rating), in captured or added order. Null while the index (or what a filter
     * needs) is still loading; plain Library when nothing applies.
     */
    fun filteredLibrary(keys: Set<String>, byAdded: Boolean): MediaList? {
        val hideShots = !settings.showScreenshots
        if (keys.isEmpty() && !hideShots && !byAdded) return list(AlbumSpec.LIBRARY)
        val notInAlbum = "notinalbum" in keys
        val inAlbums = if (notInAlbum) inAnyAlbum ?: run { loadAlbumMembership(); return null } else emptySet()
        val shots = if (hideShots) screenshotIds ?: run { loadScreenshots(); return null } else emptySet()
        val minStars = keys.firstOrNull { it.startsWith("rating:") }?.substringAfter(':')?.toIntOrNull() ?: 0
        val keep: (IndexEntry) -> Boolean = { e ->
            ("favourites" !in keys || e.favourite) &&
                ("edited" !in keys || e.edited) &&
                ("photos" !in keys || !e.video) &&
                ("videos" !in keys || e.video) &&
                (!notInAlbum || e.id !in inAlbums) &&
                (minStars == 0 || tagsOf(e.id).rating >= minStars) &&
                (!hideShots || e.id !in shots)
        }
        val id = keys.sorted().joinToString("+").ifEmpty { "all" } + (if (hideShots) "-shots" else "")
        return if (byAdded) {
            virtualList("sort:added:$id", "Library", order = { m -> m.sortedWith(compareBy({ it.value.added }, { it.value.date })) }, filter = keep)
        } else virtualList("filter:$id", "Library", filter = keep)
    }

    // ----- Duplicates › Merge -----

    /** Every item of [list], loading pages as needed. */
    private suspend fun allOf(list: MediaList): List<Asset> {
        val out = ArrayList<Asset>()
        for (i in 0 until list.count) {
            var a = list[i]
            var tries = 0
            while (a == null && tries < 200) { list.ensure(i); delay(40); a = list[i]; tries++ }
            a?.let { out += it }
        }
        return out
    }

    /**
     * Merge (Duplicates, like iPhone): of each set of identical copies the first one added stays,
     * gaining the others' favourite, caption, rating, keywords and albums; the rest go to Recently
     * Deleted (for 30 days).
     */
    fun mergeDuplicates(list: MediaList, chosen: List<Asset>, done: () -> Unit = {}) {
        viewModelScope.launch {
            busy = "Merging…"
            try {
                val sums = index.entries.associate { it.id to it.checksum }
                val wanted = chosen.mapNotNull { sums[it.id]?.takeIf { s -> s.isNotEmpty() } }.toSet()
                val everything = allOf(list).filter { !it.isHidden && !it.isDeleted }
                val groups = everything.filter { sums[it.id] in wanted }.groupBy { sums[it.id] }.filter { it.value.size > 1 }
                if (groups.isEmpty()) { busy = null; toast("Nothing to merge"); done(); return@launch }
                val added = index.entries.associate { it.id to it.added }
                val members = albumMembership(fresh = true)
                val drop = ArrayList<Asset>()
                for ((_, copies) in groups) {
                    val sorted = copies.sortedWith(compareBy({ added[it.id] ?: Long.MAX_VALUE }, { it.date }))
                    var keep = sorted.first()
                    val others = sorted.drop(1)
                    if (!keep.isFavorite && others.any { it.isFavorite }) keep = graph.photos.setFavorite(keep, true)
                    if (keep.caption.isNullOrBlank()) others.firstOrNull { !it.caption.isNullOrBlank() }?.caption?.let { keep = graph.photos.setCaption(keep, it) }
                    var tags = tagsOf(keep.id)
                    for (o in others) {
                        val t = tagsOf(o.id)
                        if (t.rating > tags.rating) tags = tags.copy(rating = t.rating)
                        t.keywords.forEach { k -> tags = tags.withKeyword(k) }
                    }
                    if (tags != tagsOf(keep.id)) setTags(keep.id, tags)
                    for ((album, ids) in members) {
                        if (keep.id !in ids && others.any { it.id in ids }) graph.photos.addToAlbum(album, listOf(keep))
                    }
                    forEachListContaining(keep.id) { it.update(keep) }
                    drop += others
                }
                busy = null
                albumsChanged()
                val n = groups.size
                delete(drop) {
                    toast(if (n == 1) "Merged — the extra copies are in Recently Deleted" else "Merged $n sets — the extra copies are in Recently Deleted")
                    done()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                busy = null
                handleError(e)
            }
        }
    }

    fun duplicatesList(): MediaList? {
        if (!indexMatchesLibrary) return null
        val groups = index.entries.withIndex()
            .filter { it.value.checksum.isNotEmpty() }
            .groupBy { it.value.checksum }
            .filter { it.value.size > 1 }
        val dupIds = groups.values.flatten().map { it.value.id }.toSet()
        val lib = library() ?: return null
        return virtualList("duplicates", "Duplicates", "duplicates", order = { matches ->
            matches.sortedWith(compareBy({ groups[it.value.checksum]?.minOf { g -> lib.positionOfRank(g.index) } ?: 0 }, { lib.positionOfRank(it.index) }))
        }) { it.id in dupIds }
    }

    fun onThisDayList(): MediaList? {
        val today = LocalDate.now(zoneId)
        return virtualList("onthisday", "On This Day", "onthisday") {
            val d = day(it.date)
            d.monthValue == today.monthValue && d.dayOfMonth == today.dayOfMonth && d.year < today.year
        }
    }

    /** Recently Shared (iPhone's Utilities): what you shared from here, newest first, on this device only. */
    var recentlyShared by mutableStateOf(prefs.getString("recently_shared_ids", "")!!.split(',').filter { it.isNotBlank() })
        private set

    private fun noteShared(assets: List<Asset>) {
        if (!settings.recentlyViewedEnabled) return
        // Only iCloud items (never Hidden ones, nor what's on this device).
        val ids = assets.filter { !it.isHidden && !it.isOnDevice }.map { it.id }
        if (ids.isEmpty()) return
        val next = (ids + recentlyShared.filter { it !in ids }).take(200)
        recentlyShared = next
        prefs.edit().putString("recently_shared_ids", next.joinToString(",")).apply()
    }

    fun recentlySharedList(): MediaList? {
        val pos = recentlyShared.withIndex().associate { it.value to it.index }
        return virtualList("shared-recently", "Recently Shared", "shared", order = { m -> m.sortedBy { pos[it.value.id] ?: 0 } }) { it.id in pos }
    }

    fun recentlyViewedList(): MediaList? {
        val order = recentlyViewed
        val pos = order.withIndex().associate { it.value to it.index }
        return virtualList("viewed", "Recently Viewed", "viewed", order = { m -> m.sortedBy { pos[it.value.id] ?: 0 } }) { it.id in pos }
    }

    /** Library filter (Favourites / Edited / Photos / Videos). Null = whole library. */
    /** The library in the order photos were added to iCloud (iPhone's "Recently Added" sort), with [filter] applied. */
    fun libraryByAdded(filter: String): MediaList? {
        val keep: (IndexEntry) -> Boolean = when (filter) {
            "favourites" -> { e -> e.favourite }
            "videos" -> { e -> e.video }
            "photos" -> { e -> !e.video }
            "edited" -> { e -> e.edited }
            else -> { _ -> true }
        }
        return virtualList("sort:added:$filter", "Library", order = { m -> m.sortedWith(compareBy({ it.value.added }, { it.value.date })) }, filter = keep)
    }

    /** Remembers a search for the Search tab's "Recent" list (the last ten; on this device only). */
    fun rememberSearch(query: String) {
        val q = query.trim()
        if (q.isEmpty()) return
        val list = listOf(q) + settings.recentSearches.lines().filter { it.isNotBlank() && !it.equals(q, ignoreCase = true) }
        settings.recentSearches = list.take(10).joinToString("\n")
        recentSearches = settings.recentSearches.lines().filter { it.isNotBlank() }
    }

    fun clearRecentSearches() {
        settings.recentSearches = ""
        recentSearches = emptyList()
    }

    var recentSearches by mutableStateOf(settings.recentSearches.lines().filter { it.isNotBlank() })
        private set

    fun filteredLibrary(filter: String): MediaList? = when (filter) {
        "favourites" -> list(AlbumSpec.FAVORITES)
        "videos" -> list(AlbumSpec.VIDEOS)
        "photos" -> virtualList("filter:photos", "Photos") { !it.video }
        "edited" -> recentlyEditedList()
        else -> null
    }

    fun search(query: String): MediaList? {
        val m = SearchQuery.parse(query) ?: return null
        return virtualList("search:" + query.trim().lowercase(), query.trim(), "search") { m.matches(it, zoneId) }
    }

    /** Smart search is on and has analysed photos. */
    val smartReady: Boolean get() = settings.aiSearch && smart.modelState.value is ModelState.Ready && smart.indexed.value > 0

    /**
     * Search and open the results. File names win when they match (e.g. "IMG_1234"); otherwise,
     * with on-device AI search on, the words are matched against what's in the pictures.
     */
    fun runSearch(query: String) {
        if (query.isBlank()) return
        if (!indexMatchesLibrary) {
            toast("Still organising your library… ${(index.progress * 100).toInt()}%")
            return
        }
        // Your star ratings ("4 stars" = four or more) and keywords narrow the search first.
        val (rest, tagIds) = tagFilter(query)
        if (tagIds != null && rest.isBlank()) {
            val title = query.trim()
            idsList("search:" + title.lowercase(), title, tagIds.toList(), "search", keepOrder = false)?.let { openList(it) }
            return
        }
        val original = query.trim()
        @Suppress("NAME_SHADOWING") val query = rest
        var m = SearchQuery.parse(query) ?: return
        // A person's name ("Anna beach 2025") narrows the search to their photos.
        var personIds: Set<String>? = null
        var personName: String? = null
        if (settings.aiPeople && m.hasPhrase) {
            val words = m.phrase.split(" ")
            for (p in people.filter { it.person.name.isNotBlank() }) {
                val name = p.person.name.lowercase()
                val first = name.substringBefore(' ')
                val hit = when {
                    m.phrase.contains(name) -> name
                    first.length >= 3 && first in words -> first
                    else -> null
                }
                if (hit != null) {
                    personIds = p.assetIds.toSet()
                    personName = p.person.name
                    SearchQuery.parse(query.lowercase().replace(hit, " "))?.let { m = it }
                    break
                }
            }
        }
        if (tagIds != null) personIds = personIds?.intersect(tagIds) ?: tagIds
        val title = original
        if (personIds != null && !m.hasPhrase) {
            val ids = personIds
            virtualList("search:" + title.lowercase(), title, "search") { it.id in ids && m.matchesFilters(it, zoneId) }?.let { openList(it) }
            return
        }
        val byName = index.entries.count { m.matches(it, zoneId) && (personIds == null || it.id in personIds) }
        val textReady = settings.aiText && vision.textDone.value > 0
        if (!m.hasPhrase || byName > 0 || (!smartReady && !textReady)) {
            val ids = personIds
            virtualList("search:" + title.lowercase(), title, "search") { m.matches(it, zoneId) && (ids == null || it.id in ids) }?.let { openList(it) }
            if (byName == 0 && m.hasPhrase && (settings.aiSearch || settings.aiText) && !smartReady && !textReady) {
                toast("On-device AI search is still getting ready — see Settings › Smart Search")
            }
            return
        }
        val phrase = m.phrase
        viewModelScope.launch {
            busy = "Searching…"
            try {
                // Only the visible library: the index never contains Hidden or Recently Deleted items.
                val candidates = index.entries.filter { m.matchesFilters(it, zoneId) && (personIds == null || it.id in personIds) }.map { it.id }
                // Words written in the photo (signs, documents, screenshots) come first…
                val byText = if (textReady) withContext(Dispatchers.Default) { vision.searchText(phrase, candidates) } else emptyList()
                // …then what the picture shows.
                val (ranked, confident) = if (smartReady) smart.rank(phrase, candidates) else emptyList<Pair<String, Float>>() to false
                busy = null
                val order = LinkedHashMap<String, Int>()
                byText.forEach { order.putIfAbsent(it, order.size) }
                ranked.forEach { order.putIfAbsent(it.first, order.size) }
                if (order.isEmpty()) {
                    toast("Nothing found for “$title”")
                    return@launch
                }
                val list = virtualList(
                    "smart:" + title.lowercase(), title, "search",
                    order = { matches -> matches.sortedBy { order[it.value.id] ?: Int.MAX_VALUE } },
                ) { it.id in order }
                if (list != null) {
                    if (!confident && byText.isEmpty()) toast("No clear matches — showing the closest photos")
                    else if (personName != null) toast("Photos of $personName")
                    openList(list)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                busy = null
                toast("Smart search failed: ${e.message ?: e.javaClass.simpleName}")
            }
        }
    }

    val smart get() = graph.smart

    fun setAiSearch(on: Boolean) {
        settings.aiSearch = on
        val app = getApplication<Application>()
        if (on) {
            viewModelScope.launch { smart.index() }
            SmartIndexWorker.start(app, settings)
        } else SmartIndexWorker.stop(app)
    }

    fun setAiChargingOnly(on: Boolean) {
        settings.aiChargingOnly = on
        val app = getApplication<Application>()
        if (settings.aiSearch) {
            SmartIndexWorker.stop(app)
            SmartIndexWorker.start(app, settings)
        }
    }

    fun deleteAiData() {
        val app = getApplication<Application>()
        SmartIndexWorker.stop(app)
        settings.aiSearch = false
        smart.deleteAll()
        prefs.edit().remove(Keys.AI_STATUS).apply()
        toast("On-device AI data deleted")
    }

    fun aiStatus(): String = prefs.getString(Keys.AI_STATUS, "") ?: ""

    /** Search's Top Results: the newest items matching the dates, types, names and tags in [query]. */
    fun topResults(query: String, n: Int): List<String> {
        if (!index.ready) return emptyList()
        val (rest, tagIds) = tagFilter(query)
        val m = if (rest.isBlank()) null else SearchQuery.parse(rest)
        if (m == null && tagIds == null) return emptyList()
        return index.entries.asSequence()
            .filter { (tagIds == null || it.id in tagIds) && (m == null || m.matches(it, zoneId)) }
            .sortedByDescending { it.date }
            .take(n).map { it.id }.toList()
    }

    fun searchCount(query: String): Int {
        val m = SearchQuery.parse(query) ?: return 0
        if (!index.ready) return -1
        return index.entries.count { m.matches(it, zoneId) }
    }

    /** Years present in the library, newest first (for search suggestions). */
    fun years(): List<Int> = index.entries.asSequence().map { day(it.date).year }.distinct().sortedDescending().toList()

    /** Dates of the whole library in display order (for Days / Months / Years). */
    private fun libraryDates(): List<Long>? {
        val lib = library() ?: return null
        if (!indexMatchesLibrary) return null
        val e = index.entries
        val n = e.size
        return List(n) { d -> e[if (settings.newestOnTop) d else n - 1 - d].date }
    }

    fun daySections(): List<GridEntry>? {
        val dates = libraryDates() ?: return null
        val out = ArrayList<GridEntry>(dates.size + dates.size / 8)
        var current: LocalDate? = null
        val fmtThisYear = DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.getDefault())
        val fmt = DateTimeFormatter.ofPattern("EEEE d MMMM yyyy", Locale.getDefault())
        val thisYear = LocalDate.now(zoneId).year
        dates.forEachIndexed { i, millis ->
            val d = day(millis)
            if (d != current) {
                current = d
                out += GridEntry.Header(if (d.year == thisYear) d.format(fmtThisYear) else d.format(fmt), null, "day:$d:$i")
            }
            out += GridEntry.Item(i)
        }
        return out
    }

    fun periods(byYear: Boolean): List<Period>? {
        val dates = libraryDates() ?: return null
        val out = ArrayList<Period>()
        var start = 0
        fun keyOf(m: Long): Int { val d = day(m); return if (byYear) d.year else d.year * 100 + d.monthValue }
        for (i in 1..dates.size) {
            if (i == dates.size || keyOf(dates[i]) != keyOf(dates[start])) {
                val d = day(dates[start])
                val n = i - start
                val title = if (byYear) d.year.toString() else d.format(DateTimeFormatter.ofPattern("MMMM yyyy", Locale.getDefault()))
                val cover = if (settings.newestOnTop) start else i - 1
                // Start index keeps keys unique even if a stray date splits a year/month in two.
                out += Period("${keyOf(dates[start])}:$start", title, if (n == 1) "1 item" else "%,d items".format(n), start, i - 1, cover)
                start = i
            }
        }
        return out
    }

    // ---------------- albums ----------------

    fun loadAlbums() {
        if (albumsLoading || offlineMode) return
        albumsLoading = true
        viewModelScope.launch {
            try {
                userAlbums = if (zone == "PrimarySync") graph.photos.userAlbums() else emptyList()
                albumFolders = if (zone == "PrimarySync") graph.photos.lastFolders else emptyList()
                sharedAlbums = runCatching { graph.photos.sharedAlbums() }.getOrDefault(emptyList())
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                handleError(e)
            } finally {
                albumsLoading = false
            }
        }
    }

    fun refreshAll() {
        lists.values.forEach { it.refresh() }
        loadAlbums()
    }

    private fun setZoneInternal(z: String) {
        settings.zone = z
        graph.photos.zoneName = z
    }

    fun switchZone(z: String) {
        if (z == zone) return
        setZoneInternal(z)
        stack.clear()
        lists.clear()
        userAlbums = emptyList()
        index.open(z)
        loadAlbums()
    }

    fun setNewestOnTop(on: Boolean) {
        if (settings.newestOnTop == on) return
        settings.newestOnTop = on
        stack.removeAll { it !is Route.Settings }
        lists.clear()
    }

    /** Folders of albums (made on iPhone, or with New Folder). */
    var albumFolders by mutableStateOf<List<UserAlbum>>(emptyList())
        private set

    /** Runs an album change, shows [ok], then loads the albums again. */
    private fun albumChange(working: String, ok: String, done: () -> Unit = {}, work: suspend () -> Unit) {
        viewModelScope.launch {
            busy = working
            try {
                work()
                toast(ok)
                albumsChanged()
                delay(800)
                loadAlbums()
                done()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                handleError(e)
            } finally {
                busy = null
            }
        }
    }

    fun renameAlbum(album: UserAlbum, name: String) {
        val title = name.trim()
        if (title.isEmpty() || title == album.title) return
        albumChange("Renaming…", if (album.isFolder) "Folder renamed" else "Album renamed") {
            graph.photos.renameAlbum(album.recordName, title)
            userAlbums = userAlbums.map { if (it.recordName == album.recordName) it.copy(title = title) else it }
            albumFolders = albumFolders.map { if (it.recordName == album.recordName) it.copy(title = title) else it }
        }
    }

    /** Delete Album: its photos stay in the library (as on iPhone). */
    fun deleteAlbum(album: UserAlbum, done: () -> Unit = {}) {
        albumChange("Deleting “${album.title}”…", if (album.isFolder) "Folder deleted — its albums are still in My Albums" else "Album deleted — its photos are still in your library", done) {
            if (album.isFolder) {
                // Move what's inside out to the top level first, so no album goes missing with it.
                for (child in userAlbums.filter { it.parent == album.recordName } + albumFolders.filter { it.parent == album.recordName }) {
                    graph.photos.moveAlbum(child.recordName, album.parent)
                }
                userAlbums = userAlbums.map { if (it.parent == album.recordName) it.copy(parent = album.parent) else it }
                albumFolders = albumFolders.map { if (it.parent == album.recordName) it.copy(parent = album.parent) else it }
            }
            graph.photos.deleteAlbum(album.recordName)
            userAlbums = userAlbums.filter { it.recordName != album.recordName }
            albumFolders = albumFolders.filter { it.recordName != album.recordName }
            setPinned(this, "album:${album.recordName}", false)
        }
    }

    fun createFolder(name: String) {
        val title = name.trim()
        if (title.isEmpty()) return
        albumChange("Creating “$title”…", "Folder “$title” created") {
            val id = graph.photos.createFolder(title)
            albumFolders = albumFolders + UserAlbum(id, title, isFolder = true)
        }
    }

    fun moveAlbum(album: UserAlbum, folder: UserAlbum?) {
        albumChange("Moving…", if (folder == null) "Moved out of the folder" else "Moved to “${folder.title}”") {
            graph.photos.moveAlbum(album.recordName, folder?.recordName)
            userAlbums = userAlbums.map { if (it.recordName == album.recordName) it.copy(parent = folder?.recordName) else it }
            albumFolders = albumFolders.map { if (it.recordName == album.recordName) it.copy(parent = folder?.recordName) else it }
        }
    }

    /** Remove from Album: the photos stay in the library. */
    fun removeFromAlbum(album: UserAlbum, assets: List<Asset>, done: () -> Unit = {}) {
        albumChange("Removing…", if (assets.size == 1) "Removed from “${album.title}”" else "${assets.size} removed from “${album.title}”", done) {
            val n = graph.photos.removeFromAlbum(album, assets)
            if (n == 0) throw io.github.drtron1c.cloudphotos.photos.PhotosApiException("iCloud didn't remove them. Pull to refresh and try again.")
            lists[keyFor(AlbumSpec.user(album.recordName, album.title))]?.refresh()
        }
    }

    /** The album a list shows, if it's one of yours. */
    fun userAlbumOf(list: MediaList): UserAlbum? =
        if (list.spec.kind != AlbumKind.User) null else userAlbums.firstOrNull { AlbumSpec.user(it.recordName, it.title).key == list.spec.key }

    /**
     * An album sorted and filtered (••• › Sort, Filter), from its contents and the library index;
     * [filter]: "all", "favourites", "edited", "photos" or "videos".
     */
    suspend fun albumView(album: UserAlbum, newestFirst: Boolean, filter: String): MediaList? {
        val members = albumMembership()[album.recordName] ?: return null
        val test: (IndexEntry) -> Boolean = when (filter) {
            "favourites" -> { e -> e.favourite }
            "edited" -> { e -> e.edited }
            "photos" -> { e -> !e.video }
            "videos" -> { e -> e.video }
            else -> { _ -> true }
        }
        val picked = index.entries.filter { it.id in members && test(it) }.sortedBy { it.date }.map { it.id }
        val ids = if (newestFirst) picked.reversed() else picked
        val word = when (filter) { "favourites" -> " · Favourites"; "edited" -> " · Edited"; "photos" -> " · Photos"; "videos" -> " · Videos"; else -> "" }
        return idsList("albumview:${album.recordName}:$newestFirst:$filter", album.title + word, ids, "album")
    }

    fun createAlbum(name: String, assets: List<Asset> = emptyList(), done: () -> Unit = {}) {
        val title = name.trim()
        if (title.isEmpty()) return
        viewModelScope.launch {
            busy = "Creating “$title”…"
            try {
                val id = graph.photos.createAlbum(title)
                if (assets.isNotEmpty()) graph.photos.addToAlbum(id, assets)
                userAlbums = userAlbums + UserAlbum(id, title)
                toast(if (assets.isEmpty()) "Album “$title” created" else "Added ${assets.size} to “$title”")
                delay(1500)
                loadAlbums()
                done()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                handleError(e)
            } finally {
                busy = null
            }
        }
    }

    fun addToAlbum(album: UserAlbum, assets: List<Asset>, done: () -> Unit = {}) {
        if (assets.isEmpty()) return
        viewModelScope.launch {
            busy = "Adding to “${album.title}”…"
            try {
                graph.photos.addToAlbum(album.recordName, assets)
                lists[keyFor(AlbumSpec.user(album.recordName, album.title))]?.refresh()
                albumsChanged()
                toast(if (assets.size == 1) "Added to “${album.title}”" else "Added ${assets.size} items to “${album.title}”")
                done()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                handleError(e)
            } finally {
                busy = null
            }
        }
    }

    // ---------------- offline ----------------

    private fun refreshOffline() {
        offlineAlbums = graph.offline.albums(prefs)
        viewModelScope.launch {
            offlineNames = withContext(Dispatchers.IO) { graph.offline.dir.list()?.toHashSet() ?: emptySet() }
        }
    }

    fun isOffline(spec: AlbumSpec) = offlineAlbums.any { it.key == spec.key }

    fun setOffline(spec: AlbumSpec, keep: Boolean) {
        val now = graph.offline.albums(prefs).filter { it.key != spec.key }
        val next = if (keep) now + spec else now
        graph.offline.setAlbums(prefs, next)
        offlineAlbums = next
        val ctx = getApplication<Application>()
        OfflineWorker.schedule(ctx, next.isNotEmpty())
        OfflineWorker.syncNow(ctx)
        toast(if (keep) "“${spec.title}” will be downloaded for offline viewing" else "“${spec.title}” removed from offline")
    }

    fun clearOffline() {
        graph.offline.clearAll(prefs)
        offlineAlbums = emptyList()
        offlineNames = emptySet()
        OfflineWorker.schedule(getApplication(), false)
    }

    fun offlineBytes(): Long = graph.offline.totalBytes()
    fun offlineStatus(): String = prefs.getString(Keys.OFFLINE_STATUS, "") ?: ""

    /** Local file if this rendition is kept offline, else its iCloud link (for Coil). */
    fun model(v: Version): Any {
        io.github.drtron1c.cloudphotos.photos.DeviceMedia.modelFor(v.url)?.let { return it }
        if (v.url.startsWith("content://")) return v.url
        val name = graph.offline.nameFor(v)
        return if (name in offlineNames) File(graph.offline.dir, name) else v.url
    }

    fun mediaUri(v: Version): Uri {
        if (v.url.startsWith("content://")) return Uri.parse(v.url)
        val name = graph.offline.nameFor(v)
        return if (name in offlineNames) Uri.fromFile(File(graph.offline.dir, name)) else Uri.parse(v.url)
    }

    // ---------------- navigation ----------------

    fun open(route: Route) {
        // Photo open beside the grid: tapping another photo swaps it rather than stacking up.
        if (route is Route.Viewer && splitActive) {
            val i = stack.indexOfFirst { it is Route.Viewer }
            if (i >= 0) while (stack.size > i) stack.removeAt(stack.lastIndex)
        }
        stack.add(route)
    }

    /** The viewer's "Show in All Photos": the Library's All view, scrolled to [a]. */
    fun showInAllPhotos(a: Asset) {
        val lib = list(AlbumSpec.LIBRARY)
        var pos = lib.indexOf(a.id)
        if (pos < 0) {
            val rank = index.entries.indexOfFirst { it.id == a.id }
            if (rank >= 0) pos = (lib as? AssetList)?.positionOfRank(rank) ?: -1
        }
        if (pos < 0) { toast("Still organising your library…"); return }
        settings.libraryView = "all"
        settings.libraryFilter = "all"
        settings.librarySort = "captured"
        goHome(Tab.Library)
        pendingJump = "all" to pos
    }

    /** Sidebar / shortcut: straight to a tab. */
    fun goHome(t: Tab) {
        stack.clear()
        tab = t
    }

    /** Sidebar / shortcut: straight to a screen. */
    fun goTo(route: Route) {
        stack.clear()
        stack.add(route)
    }

    // ---------------- keyboard ----------------

    val keys = KeyRouter()
    var showShortcuts by mutableStateOf(false)
    /** Bumped by Ctrl+F: the Search tab focuses its field. */
    var focusSearch by mutableIntStateOf(0)
    /** Bumped by Ctrl+U: opens the upload picker. */
    var uploadRequest by mutableIntStateOf(0)
    /** Set by the layout: a photo is open beside the grid. */
    var splitActive = false
    /** The photo open beside the grid (highlighted in it). */
    var viewingId by mutableStateOf<String?>(null)
    // ---------------- picture-in-picture ----------------

    var pipHost: java.lang.ref.WeakReference<PipHost>? = null
    /** The app is shrunk to the floating video window. */
    var inPip by mutableStateOf(false)
    fun pipCandidate(playing: Boolean, w: Int, h: Int) = pipHost?.get()?.setPipCandidate(playing, w, h)
    fun enterPip() = pipHost?.get()?.enterPipNow()

    /** Opened from an app shortcut, the Quick Settings tile or a notification. */
    fun openFromOutside(target: String) {
        pendingOpen = target
        if (phase == Phase.Ready) consumePendingOpen()
    }

    private var pendingOpen: String? = null

    private fun consumePendingOpen() {
        val t = pendingOpen ?: return
        pendingOpen = null
        when (t) {
            "search" -> { goHome(Tab.Search); focusSearch++ }
            "favourites" -> { stack.clear(); openAlbum(AlbumSpec.FAVORITES) }
            "memories" -> goTo(Route.Memories)
            "places" -> goTo(Route.Places)
            "people" -> goTo(Route.People)
            "upload" -> { goHome(Tab.Library); if (canUpload) uploadRequest++ }
            "device" -> goHome(Tab.Device)
            "vpn" -> goTo(Route.Vpn)
            "onthisday" -> {
                stack.clear()
                val l = onThisDayList()
                if (l != null) openList(l) else { pendingOpen = "onthisday"; waitForIndexThenOpen() }
            }
            else -> if (t.startsWith("photo:")) {
                // Open in New Window: just that photo (only ever one in the library — never Hidden).
                val id = t.removePrefix("photo:")
                val l = idsList("window:$id", "Photo", listOf(id))
                when {
                    l != null && l.count > 0 -> { stack.clear(); open(Route.Viewer(l.key, 0)) }
                    !indexMatchesLibrary -> { pendingOpen = t; waitForIndexThenOpen() }
                    else -> toast("That photo isn't in your library")
                }
            }
        }
    }

    private fun waitForIndexThenOpen() {
        viewModelScope.launch {
            snapshotFlow { indexMatchesLibrary }.first { it }
            consumePendingOpen()
        }
    }

    /** Something is being dragged over the app (drop to upload). */
    var dropHover by mutableStateOf(false)

    /** A key from a hardware keyboard. [typing] = a text field has the keyboard. */
    fun handleKey(e: android.view.KeyEvent, typing: Boolean): Boolean {
        val code = e.keyCode
        if (typing && !e.ctrl) return false
        if (keys.dispatch(e)) return true
        if (deviceOnly) {
            // The "Photos" shortcut: only what's on this device — no way into the iCloud library or Settings.
            return when {
                (e.ctrl && code == android.view.KeyEvent.KEYCODE_R) || code == android.view.KeyEvent.KEYCODE_F5 -> { refreshDevice(); true }
                e.ctrl && code == android.view.KeyEvent.KEYCODE_1 -> { stack.clear(); deviceWindowTab = Tab.Library; true }
                e.ctrl && code == android.view.KeyEvent.KEYCODE_2 -> { stack.clear(); deviceWindowTab = Tab.Albums; true }
                code == android.view.KeyEvent.KEYCODE_ESCAPE || (e.isAltPressed && code == android.view.KeyEvent.KEYCODE_DPAD_LEFT) -> back()
                else -> false
            }
        }
        if (phase != Phase.Ready) return false
        return when {
            (e.ctrl && code == android.view.KeyEvent.KEYCODE_F) || (e.plain && code == android.view.KeyEvent.KEYCODE_SLASH) -> {
                goHome(Tab.Search); focusSearch++; true
            }
            e.ctrl && code == android.view.KeyEvent.KEYCODE_1 -> { goHome(Tab.Library); true }
            e.ctrl && code == android.view.KeyEvent.KEYCODE_2 -> { goHome(Tab.Albums); true }
            e.ctrl && code == android.view.KeyEvent.KEYCODE_3 -> { goHome(Tab.Search); true }
            e.ctrl && code == android.view.KeyEvent.KEYCODE_4 -> { goHome(Tab.Device); true }
            e.ctrl && code == android.view.KeyEvent.KEYCODE_M && !offlineMode -> { goTo(Route.Memories); true }
            e.ctrl && code == android.view.KeyEvent.KEYCODE_COMMA -> {
                if (stack.lastOrNull() != Route.Settings) open(Route.Settings); true
            }
            e.ctrl && code == android.view.KeyEvent.KEYCODE_U -> { if (canUpload) uploadRequest++; true }
            (e.ctrl && code == android.view.KeyEvent.KEYCODE_R) || code == android.view.KeyEvent.KEYCODE_F5 -> {
                if (!offlineMode) { refreshAll(); toast("Refreshing…") }; true
            }
            e.ctrl && code == android.view.KeyEvent.KEYCODE_SLASH -> { showShortcuts = true; true }
            code == android.view.KeyEvent.KEYCODE_ESCAPE || (e.isAltPressed && code == android.view.KeyEvent.KEYCODE_DPAD_LEFT) -> back()
            else -> false
        }
    }

    fun back(): Boolean {
        if (stack.isEmpty()) return false
        stack.removeAt(stack.lastIndex)
        return true
    }

    /**
     * Closes the screen [route] at stack position [i] — normally the top one. A screen underneath
     * that closes itself (its album went away while you edit a photo above it) takes only itself,
     * never the screen on top.
     */
    fun closeRoute(i: Int, route: Route) {
        when {
            i in stack.indices && stack[i] == route -> stack.removeAt(i)
            else -> stack.lastIndexOf(route).takeIf { it >= 0 }?.let { stack.removeAt(it) }
        }
    }

    fun selectTab(t: Tab) {
        if (t == tab && (t == Tab.Library || t == Tab.Device)) scrollToNewest++
        tab = t
    }

    // ---------------- edits ----------------

    private fun forEachListContaining(id: String, block: (MediaList) -> Unit) {
        lists.values.toList().forEach { if (it.indexOf(id) >= 0) block(it) }
    }

    private fun listFor(spec: AlbumSpec) = lists[keyFor(spec)]

    fun toggleFavorite(asset: Asset) = setFavorite(listOf(asset), !asset.isFavorite)

    fun setFavorite(assets: List<Asset>, favorite: Boolean, done: () -> Unit = {}) = batch(assets, {
        listFor(AlbumSpec.FAVORITES)?.refresh()
        done()
    }) { a ->
        val updated = graph.photos.setFavorite(a, favorite)
        forEachListContaining(a.id) { it.update(updated) }
        index.update(updated)
    }

    fun setCaption(asset: Asset, caption: String) {
        viewModelScope.launch {
            try {
                val updated = graph.photos.setCaption(asset, caption)
                forEachListContaining(asset.id) { it.update(updated) }
                toast(if (caption.isBlank()) "Caption removed" else "Caption saved")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                handleError(e)
            }
        }
    }

    // ---------------- Adjust Date & Time, Adjust Location ----------------

    /**
     * Adjust Date & Time (as on iPhone): [first] gets [toMs]; with several picked, the others move
     * by the same amount so their spacing stays. The photos move to their new place in the library.
     */
    fun adjustDate(picked: List<Asset>, first: Asset, toMs: Long, done: () -> Unit = {}) {
        val delta = toMs - first.date
        if (delta == 0L) { done(); return }
        batch(picked.filter { !it.isDeleted }, { afterDateChange(); done() }) { a ->
            val updated = graph.photos.setDate(a, a.date + delta)
            forEachListContaining(a.id) { it.update(updated) }
            index.update(updated)
        }
    }

    /** Revert (Adjust Date & Time): back to when it was really taken. */
    fun revertDate(picked: List<Asset>, done: () -> Unit = {}) {
        val todo = picked.filter { it.takenDate > 0 && it.takenDate != it.date && !it.isDeleted }
        if (todo.isEmpty()) { done(); return }
        batch(todo, { afterDateChange(); done() }) { a ->
            val updated = graph.photos.setDate(a, a.takenDate)
            forEachListContaining(a.id) { it.update(updated) }
            index.update(updated)
        }
    }

    private fun afterDateChange() {
        toast("Date and time adjusted")
        // Lists are in date order: load them again so the photos sit in their new place.
        refreshAll()
    }

    /** Adjust Location (as on iPhone): where the picked photos were taken. */
    fun adjustLocation(picked: List<Asset>, lat: Double, lon: Double, done: () -> Unit = {}) {
        batch(picked.filter { !it.isDeleted }, { toast("Location adjusted"); done() }) { a ->
            val updated = graph.photos.setLocation(a, lat, lon)
            forEachListContaining(a.id) { it.update(updated) }
            index.update(updated)
        }
    }

    // ---------------- bursts ----------------

    /** Every shot iCloud lists under Bursts, by burst (loaded the first time a burst photo is opened). */
    private var burstIndex: Map<String, List<Asset>>? = null
    private val burstLock = kotlinx.coroutines.sync.Mutex()

    /**
     * The shots of [a]'s burst, oldest first — empty if it isn't one, or iCloud doesn't list its
     * other shots. Never anything hidden or in Recently Deleted.
     */
    suspend fun burstFrames(a: Asset): List<Asset> {
        val id = a.burstId ?: return emptyList()
        if (offlineMode || a.isHidden || a.isDeleted) return emptyList()
        val idx = burstLock.withLock {
            burstIndex ?: runCatching { withContext(Dispatchers.IO) { loadBurstIndex() } }
                .onFailure { android.util.Log.w("BURST", "couldn't list bursts: ${it.javaClass.simpleName}") }
                .getOrNull()?.also { burstIndex = it }
        } ?: return emptyList()
        return idx[id].orEmpty().filter { !it.isHidden && !it.isDeleted }.distinctBy { it.id }.sortedBy { it.date }
    }

    private suspend fun loadBurstIndex(): Map<String, List<Asset>> {
        val spec = AlbumSpec.BURSTS
        val total = graph.photos.count(spec).coerceAtMost(5000)
        val out = HashMap<String, MutableList<Asset>>()
        var start = 0
        while (start < total) {
            val page = graph.photos.page(spec, start, 100)
            if (page.isEmpty()) break
            for (x in page) x.burstId?.let { out.getOrPut(it) { ArrayList() }.add(x) }
            start += page.size
        }
        android.util.Log.i("BURST", "${out.size} bursts, ${out.values.sumOf { it.size }} shots")
        return out
    }

    /** Burst "Keep Only Favourites": the shots not picked go to Recently Deleted (for 30 days). */
    fun keepOnly(frames: List<Asset>, keep: Set<String>, done: () -> Unit = {}) {
        val drop = frames.filter { it.id !in keep }
        if (drop.isEmpty()) { done(); return }
        burstIndex = null
        delete(drop, done)
    }

    fun delete(assets: List<Asset>, done: () -> Unit = {}) = batch(assets, {
        removeEverywhere(assets, except = AlbumSpec.RECENTLY_DELETED)
        index.remove(assets.map { it.id }.toSet())
        // Smart Search, People and Text never keep or search anything in Recently Deleted.
        viewModelScope.launch { smart.forget(assets.map { it.id }.toSet()); vision.forget(assets.map { it.id }.toSet()); graph.subjects.forget(assets.map { it.id }.toSet()); graph.spatial.forget(assets.map { it.id }.toSet()) }
        listFor(AlbumSpec.RECENTLY_DELETED)?.refresh()
        done()
    }) { a -> graph.photos.setDeleted(a, true) }

    /**
     * Recently Deleted › Delete: gone for good (iCloud keeps nothing to recover). Only for items
     * already in Recently Deleted.
     */
    fun deleteForever(assets: List<Asset>, done: () -> Unit = {}) = batch(assets, {
        listFor(AlbumSpec.RECENTLY_DELETED)?.removeAll(assets.map { it.id }.toSet())
        listFor(AlbumSpec.RECENTLY_DELETED)?.refresh()
        done()
    }) { a -> graph.photos.expunge(a) }

    /** Everything in Recently Deleted (for Delete All / Recover All). */
    suspend fun allRecentlyDeleted(): List<Asset> = withContext(Dispatchers.IO) {
        val spec = AlbumSpec.RECENTLY_DELETED
        val total = graph.photos.count(spec)
        val out = ArrayList<Asset>()
        var start = 0
        while (start < total) {
            val page = graph.photos.page(spec, start, 100)
            if (page.isEmpty()) break
            out += page
            start += page.size
        }
        out.distinctBy { it.id }
    }

    /** Loads everything in Recently Deleted, then hands it to [then] (Delete All / Recover All). */
    fun everythingDeleted(then: (List<Asset>) -> Unit) {
        viewModelScope.launch {
            busy = "Loading Recently Deleted…"
            val all = try {
                allRecentlyDeleted()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                busy = null
                handleError(e)
                return@launch
            }
            busy = null
            if (all.isEmpty()) toast("Recently Deleted is empty") else then(all)
        }
    }

    /**
     * Duplicate: a new copy of each item in iCloud — of what you see (an edited photo's copy has the
     * edit applied). Live Photos are copied as still photos (iCloud's web uploads can't pair one).
     */
    fun duplicate(all: List<Asset>, done: () -> Unit = {}) {
        // Never Hidden ones: the copy would turn up in the library.
        val assets = all.filter { !it.isHidden }
        if (assets.size < all.size) toast(HIDDEN_STAYS)
        if (assets.isEmpty()) return
        viewModelScope.launch {
            val dir = File(getApplication<Application>().cacheDir, "duplicate").apply { mkdirs() }
            var ok = 0
            var same = 0
            assets.forEachIndexed { i, a ->
                busy = if (assets.size == 1) "Duplicating…" else "Duplicating ${i + 1} of ${assets.size}…"
                var file: File? = null
                try {
                    val f = graph.media.downloadCurrent(a, dir, compatible = false).also { file = it }
                    val name = a.currentFilename.replace('/', '_')
                    val marked = withContext(Dispatchers.IO) { Uniquify.apply(f, name, java.util.UUID.randomUUID().toString()) }
                    if (!marked) { toast("${a.filename}: this kind of file can't be duplicated"); return@forEachIndexed }
                    if (graph.photos.upload(f, name, a.date)) ok++ else same++
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Throwable) {
                    toast("${a.filename}: ${friendly(e)}")
                } finally {
                    file?.delete()
                }
            }
            busy = null
            if (ok > 0) {
                toast(if (ok == 1) "Duplicated — the copy will appear in your library shortly" else "$ok items duplicated")
                afterUpload(ok)
            } else if (same > 0) toast("iCloud already has an identical copy")
            done()
        }
    }

    fun recover(assets: List<Asset>, done: () -> Unit = {}) = batch(assets, {
        listFor(AlbumSpec.RECENTLY_DELETED)?.removeAll(assets.map { it.id }.toSet())
        lists.values.filter { it.spec.kind != AlbumKind.Deleted }.forEach { it.refresh() }
        done()
    }) { a -> graph.photos.setDeleted(a, false) }

    fun setHidden(assets: List<Asset>, hidden: Boolean, done: () -> Unit = {}) = batch(assets, {
        if (hidden) {
            removeEverywhere(assets, except = AlbumSpec.HIDDEN)
            index.remove(assets.map { it.id }.toSet())
            // …or in Hidden.
            viewModelScope.launch { smart.forget(assets.map { it.id }.toSet()); vision.forget(assets.map { it.id }.toSet()); graph.subjects.forget(assets.map { it.id }.toSet()); graph.spatial.forget(assets.map { it.id }.toSet()) }
            listFor(AlbumSpec.HIDDEN)?.refresh()
        } else {
            listFor(AlbumSpec.HIDDEN)?.removeAll(assets.map { it.id }.toSet())
            lists.values.filter { it.spec.kind != AlbumKind.Hidden }.forEach { it.refresh() }
        }
        done()
    }) { a -> graph.photos.setHidden(a, hidden) }

    private fun removeEverywhere(assets: List<Asset>, except: AlbumSpec) {
        val ids = assets.map { it.id }.toSet()
        // Filtered views first (they look their items up in the base list), then the base lists.
        lists.values.filter { it is SubsetList }.forEach { it.removeAll(ids) }
        lists.values.filter { it !is SubsetList && it.spec.key != except.key }.forEach { it.removeAll(ids) }
    }

    private fun batch(assets: List<Asset>, after: () -> Unit, action: suspend (Asset) -> Unit) {
        if (assets.isEmpty()) return
        viewModelScope.launch {
            var failed = 0
            if (assets.size > 1) busy = "Updating ${assets.size} items…"
            for (a in assets) {
                try {
                    action(a)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: SessionExpiredException) {
                    handleError(e); break
                } catch (e: Throwable) {
                    failed++
                    if (failed == 1) toast(friendly(e))
                }
            }
            busy = null
            after()
        }
    }

    fun noteViewed(asset: Asset) {
        if (!settings.recentlyViewedEnabled) return
        val next = (recentlyViewed.filter { it != asset.id } + asset.id).takeLast(200)
        recentlyViewed = next
        prefs.edit().putString(Keys.RECENTLY_VIEWED_IDS, JSONArray(next).toString()).apply()
    }

    fun clearRecentlyViewed() {
        recentlyViewed = emptyList()
        recentlyShared = emptyList()
        prefs.edit().remove(Keys.RECENTLY_VIEWED_IDS).remove("recently_shared_ids").apply()
    }

    private fun loadRecentlyViewed(): List<String> = runCatching {
        val arr = JSONArray(prefs.getString(Keys.RECENTLY_VIEWED_IDS, "[]"))
        List(arr.length()) { arr.getString(it) }
    }.getOrDefault(emptyList())

    // ---------------- files ----------------

    fun saveToDevice(all: List<Asset>) {
        // Hidden stays in Hidden: a copy on the device would turn up in every gallery (and On This Device).
        val assets = all.filter { !it.isHidden && !it.isOnDevice }
        if (assets.size < all.size && all.any { it.isHidden }) toast("Hidden items are never saved to the device — unhide them first")
        if (assets.isEmpty()) return
        viewModelScope.launch {
            var saved = 0
            assets.forEachIndexed { i, a ->
                busy = if (assets.size == 1) "Downloading…" else "Downloading ${i + 1} of ${assets.size}…"
                try {
                    graph.media.saveToGallery(a)
                    saved++
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Throwable) {
                    toast("${a.filename}: ${friendly(e)}")
                }
            }
            busy = null
            if (saved > 0) toast(if (saved == 1) "Saved to Gallery › Cloud Photos" else "$saved items saved to Gallery › Cloud Photos")
        }
    }

    fun share(assets: List<Asset>, onReady: (Intent) -> Unit) {
        if (assets.isEmpty()) return
        viewModelScope.launch {
            try {
                busy = "Preparing…"
                val intent = graph.media.shareIntent(assets, shareOptions()) { i, n ->
                    busy = if (n == 1) "Preparing…" else "Preparing ${i + 1} of $n…"
                }
                busy = null
                expectingExternal = true
                noteShared(assets)
                onReady(Intent.createChooser(intent, null))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                busy = null
                toast(friendly(e))
            }
        }
    }

    /** Items waiting on Share Options… (the dialog shows while this is set). */
    var shareOptionsFor by mutableStateOf<List<Asset>?>(null)

    /** Share › Options as they're set now. */
    fun shareOptions() = io.github.drtron1c.cloudphotos.photos.ShareOptions(
        location = settings.shareLocation, captions = settings.shareCaptions, allData = settings.shareAllData, format = settings.shareFormat,
    )

    /** "Use as Wallpaper" — hands the photo to Android's wallpaper (and other "Set as") choices. */
    fun useAsWallpaper(asset: Asset, onReady: (Intent) -> Unit) {
        viewModelScope.launch {
            try {
                busy = "Preparing…"
                val intent = graph.media.useAsIntent(asset)
                busy = null
                expectingExternal = true
                onReady(Intent.createChooser(intent, "Use as"))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                busy = null
                toast(friendly(e))
            }
        }
    }

    /** Use as Wallpaper › Extend: asking whether to fill out a photo that doesn't fit the screen. */
    var extendWallpaperFor by mutableStateOf<Asset?>(null)

    /** Whether a photo's shape is far enough from the screen's that Extend would help. */
    fun wallpaperNeedsExtend(asset: Asset): Boolean {
        if (asset.isVideo || asset.width <= 0 || asset.height <= 0) return false
        val dm = getApplication<Application>().resources.displayMetrics
        val screen = dm.widthPixels.toFloat() / dm.heightPixels
        val photo = asset.width.toFloat() / asset.height
        return kotlin.math.abs(photo / screen - 1f) > 0.12f
    }

    /**
     * Extend Wallpaper: the photo filled out to the screen's shape on this device (Extend's model),
     * then handed to Android's "Set as". Nothing is saved to your library.
     */
    fun useAsWallpaperExtended(asset: Asset, onReady: (Intent) -> Unit) {
        val app = getApplication<Application>()
        viewModelScope.launch {
            try {
                busy = "Extending to fit your screen…"
                val bmp = loadForLift(asset) ?: throw java.io.IOException("Couldn't load the photo")
                val dm = app.resources.displayMetrics
                val out = graph.photoTools.extendTo(bmp, dm.widthPixels.toFloat() / dm.heightPixels)
                    ?: throw java.io.IOException("Extend isn't ready")
                val dir = File(app.cacheDir, "shared").apply { mkdirs() }
                val file = File(dir, asset.filename.substringBeforeLast('.') + "_wallpaper.JPG")
                withContext(Dispatchers.IO) { file.outputStream().use { out.compress(Bitmap.CompressFormat.JPEG, 93, it) } }
                val uri = androidx.core.content.FileProvider.getUriForFile(app, app.packageName + ".files", file)
                busy = null
                expectingExternal = true
                onReady(
                    Intent.createChooser(
                        Intent(Intent.ACTION_ATTACH_DATA).setDataAndType(uri, "image/jpeg").putExtra("mimeType", "image/jpeg")
                            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION),
                        "Use as",
                    ),
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                busy = null
                toast("Couldn't extend it: ${e.message ?: e.javaClass.simpleName}")
            }
        }
    }

    // ---------- Photo Shuffle (live wallpaper) ----------

    /** Photo Shuffle's chooser: null when closed; the selected photos' ids (or none to choose a source). */
    var shuffleAsk by mutableStateOf<List<String>?>(null)

    /** How many photos the set has, for Settings. */
    var shuffleCount by mutableIntStateOf(0)
        private set

    fun refreshShuffleCount() {
        shuffleCount = io.github.drtron1c.cloudphotos.work.ShuffleWallpaper.photos(getApplication()).size
    }

    /** The photos a Photo Shuffle source means: never Hidden or Recently Deleted (they aren't in the index). */
    fun shuffleIds(source: String, personIds: Set<String> = emptySet()): List<String> {
        val e = index.entries.filter { !it.video }
        val ids = when (source) {
            "suggested" -> wallpapers
            "featured" -> featured
            "favourites" -> e.filter { it.favourite }.sortedByDescending { it.date }.map { it.id }
            "people" -> e.filter { it.id in personIds }.sortedByDescending { it.date }.map { it.id }
            else -> emptyList()
        }
        val have = e.mapTo(HashSet()) { it.id }
        return ids.filter { it in have }
    }

    /**
     * Photo Shuffle: up to 50 of [ids] made ready for the wallpaper (screen-sized, in the app's
     * private storage), then Android's wallpaper preview to set it.
     */
    fun setPhotoShuffle(ids: List<String>, source: String, frequency: String, start: (Intent) -> Unit) {
        val app = getApplication<Application>()
        if (ids.isEmpty()) { toast("No photos for Photo Shuffle yet"); return }
        viewModelScope.launch {
            val dir = io.github.drtron1c.cloudphotos.work.ShuffleWallpaper.dir(app)
            try {
                busy = "Getting your photos ready…"
                val picked = if (ids.size <= 50) ids else List(50) { ids[(it * ids.size) / 50] }
                val staged = File(app.cacheDir, "shuffle-new").apply { deleteRecursively(); mkdirs() }
                val dm = app.resources.displayMetrics
                val side = maxOf(dm.widthPixels, dm.heightPixels).coerceIn(1080, 3072)
                var n = 0
                for (id in picked) {
                    val a = assetFor(id) ?: run {
                        var tries = 0
                        var x: Asset? = null
                        while (x == null && tries < 40) { delay(100); tries++; x = assetFor(id) }
                        x
                    } ?: continue
                    if (a.isHidden || a.isVideo) continue
                    val image = a.displayImage ?: continue
                    val result = runCatching {
                        imageLoader.execute(
                            coil3.request.ImageRequest.Builder(app).data(model(image)).diskCacheKey(image.checksum)
                                .size(side).allowHardware(false).build()
                        )
                    }.getOrNull()
                    val bmp = (result as? coil3.request.SuccessResult)?.image?.toBitmap() ?: continue
                    withContext(Dispatchers.IO) {
                        File(staged, io.github.drtron1c.cloudphotos.work.ShuffleWallpaper.fileName(n, a.id)).outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 90, it) }
                    }
                    n++
                    busy = "Getting your photos ready… $n of ${picked.size}"
                }
                if (n == 0) { toast("Couldn't get the photos"); return@launch }
                withContext(Dispatchers.IO) {
                    dir.listFiles()?.forEach { it.delete() }
                    staged.listFiles()?.forEach { it.renameTo(File(dir, it.name)) }
                    staged.deleteRecursively()
                }
                app.getSharedPreferences(io.github.drtron1c.cloudphotos.work.ShuffleWallpaper.PREFS, android.content.Context.MODE_PRIVATE).edit()
                    .putString(io.github.drtron1c.cloudphotos.work.ShuffleWallpaper.FREQUENCY, frequency)
                    .putString(io.github.drtron1c.cloudphotos.work.ShuffleWallpaper.SOURCE, source)
                    .putString(io.github.drtron1c.cloudphotos.work.ShuffleWallpaper.ZONE, zone)
                    .putInt(io.github.drtron1c.cloudphotos.work.ShuffleWallpaper.POSITION, -1).apply()
                refreshShuffleCount()
                val wm = android.app.WallpaperManager.getInstance(app)
                val component = android.content.ComponentName(app, io.github.drtron1c.cloudphotos.work.ShuffleWallpaperService::class.java)
                if (wm.wallpaperInfo?.component == component) {
                    toast("Photo Shuffle updated — $n photos")
                } else {
                    expectingExternal = true
                    start(
                        Intent(android.app.WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER)
                            .putExtra(android.app.WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT, component),
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                toast("Couldn't make Photo Shuffle: ${e.message ?: e.javaClass.simpleName}")
            } finally {
                busy = null
            }
        }
    }

    fun setShuffleFrequency(frequency: String) {
        getApplication<Application>().getSharedPreferences(io.github.drtron1c.cloudphotos.work.ShuffleWallpaper.PREFS, android.content.Context.MODE_PRIVATE)
            .edit().putString(io.github.drtron1c.cloudphotos.work.ShuffleWallpaper.FREQUENCY, frequency).apply()
    }

    fun shuffleFrequency(): String = getApplication<Application>().getSharedPreferences(io.github.drtron1c.cloudphotos.work.ShuffleWallpaper.PREFS, android.content.Context.MODE_PRIVATE)
        .getString(io.github.drtron1c.cloudphotos.work.ShuffleWallpaper.FREQUENCY, "lock") ?: "lock"

    /** Photo Shuffle and the widget never keep a photo that's since been hidden or deleted. */
    private val pruneWatch = viewModelScope.launch(Dispatchers.Main) {
        // Only the index's own state is read here: snapshotFlow's block mustn't start anything
        // (looking at the library list would start loading it inside a read-only snapshot).
        androidx.compose.runtime.snapshotFlow { if (index.ready && !index.building) index.entries else null }
            .collect { entries ->
                if (entries == null || entries.isEmpty() || !indexMatchesLibrary) return@collect
                if (zone != io.github.drtron1c.cloudphotos.work.ShuffleWallpaper.zone(getApplication())) return@collect
                val ids = entries.map { it.id }
                withContext(Dispatchers.IO) {
                    runCatching {
                        val gone = io.github.drtron1c.cloudphotos.work.ShuffleWallpaper.prune(getApplication(), ids)
                        if (gone > 0) withContext(Dispatchers.Main) { refreshShuffleCount() }
                    }
                }
            }
    }

    /** Print — Android's print screen (a printer, or Save as PDF), the photo fitted to the page. */
    fun print(asset: Asset, activity: android.app.Activity) {
        viewModelScope.launch {
            try {
                busy = "Preparing…"
                val file = graph.media.printableFile(asset)
                busy = null
                expectingExternal = true
                androidx.print.PrintHelper(activity).apply { scaleMode = androidx.print.PrintHelper.SCALE_MODE_FIT }
                    .printBitmap(asset.filename.ifBlank { "Photo" }, android.net.Uri.fromFile(file))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                busy = null
                toast(friendly(e))
            }
        }
    }

    // ---------------- collections: memories, people & pets, places, similar ----------------

    val vision get() = graph.vision
    private val geo by lazy { io.github.drtron1c.cloudphotos.places.Geo.get(getApplication()) }

    /** Library rank of each photo id (for covers and thumbnails of computed collections). */
    private var rankCache: Pair<List<IndexEntry>, Map<String, Int>>? = null
    private fun rankOf(id: String): Int? {
        val e = index.entries
        val c = rankCache?.takeIf { it.first === e } ?: (e to e.withIndex().associate { it.value.id to it.index }).also { rankCache = it }
        return c.second[id]
    }

    /** Photos found away from where the index put them, until the index is rebuilt. */
    private var movedCache: Pair<List<IndexEntry>, HashMap<String, Asset>>? = null
    private var lastIndexRebuild = 0L

    /**
     * The library item with this id (loads its page if needed; null until it arrives). Only ever
     * the photo with exactly this id: covers and Similar Photos' clean-up depend on it.
     */
    fun assetFor(id: String): Asset? {
        val lib = library() ?: return null
        val rank = rankOf(id) ?: return null
        val pos = lib.positionOfRank(rank)
        val a = lib[pos]
        if (a != null && a.id == id) return a
        // Photos were added or removed since the index was made, so something else sits in its
        // place. Look among what's loaded, load around it, and rebuild the index.
        val e = index.entries
        val moved = movedCache?.takeIf { it.first === e }?.second ?: HashMap<String, Asset>().also { movedCache = e to it }
        moved[id]?.let { return it }
        val j = lib.indexOf(id)
        if (j >= 0) lib[j]?.takeIf { it.id == id }?.let { moved[id] = it; return it }
        if (a == null) { lib.ensure(pos); return null }
        viewModelScope.launch { indexOutOfStep() }
        val c = lib.count
        for (d in intArrayOf(-150, 150, -300, 300)) { val q = pos + d; if (q in 0 until c) lib.ensure(q) }
        return null
    }

    /** The index no longer matches the library's order: rebuild it (at most every few minutes). */
    private fun indexOutOfStep() {
        val lib = library() ?: return
        val now = System.currentTimeMillis()
        if (index.building || lib.count <= 0 || now - lastIndexRebuild < 3 * 60_000) return
        lastIndexRebuild = now
        index.sync(lib.count, force = true)
    }

    /** A grid of these photos: in this order ([keepOrder]) or the library's. */
    fun idsList(key: String, title: String, ids: List<String>, icon: String = "photo", keepOrder: Boolean = true): MediaList? {
        val order = ids.withIndex().associate { it.value to it.index }
        return virtualList(key, title, icon, order = if (keepOrder) { m -> m.sortedBy { order[it.value.id] ?: Int.MAX_VALUE } } else null) { it.id in order }
    }

    var memories by mutableStateOf<List<io.github.drtron1c.cloudphotos.memories.Memory>>(emptyList())
        private set
    var memoriesLoading by mutableStateOf(false)
        private set
    private var memoriesFor: Any? = null

    /** (Re)builds memories when the library changed. All on the device. */
    fun refreshMemories(force: Boolean = false) {
        if (!indexMatchesLibrary) return
        val entries = index.entries
        val key = entries to people.size
        if (!force && memoriesFor == key) return
        memoriesFor = key
        memoriesLoading = true
        viewModelScope.launch {
            // People you never want featured stay out of Memories; featured less, no memories of their own.
            val never = people.filter { it.person.feature >= 2 }.flatMap { it.assetIds }.toSet()
            val ppl = people.filter { it.person.name.isNotBlank() && it.person.feature == 0 }.map { it.person.name to it.assetIds }
            val petsNow = pets
            val usable = if (never.isEmpty()) entries else entries.filter { it.id !in never }
            val holidays = settings.showHolidays
            suggestedMemories = withContext(Dispatchers.Default) {
                runCatching {
                    io.github.drtron1c.cloudphotos.memories.MemoryMaker.make(usable, LocalDate.now(zoneId), zoneId, geo, ppl, petsNow, holidays)
                }.getOrDefault(emptyList())
            }
            applyMemoryEdits()
            memoriesLoading = false
            refreshFeatured()
        }
    }

    // ---------- Trips, Featured Photos, Wallpaper Suggestions (Collections, iOS 18) ----------

    /** Trips: stretches of photos taken far from home (worked out on this device). */
    val trips: List<io.github.drtron1c.cloudphotos.memories.Memory> get() = memories.filter { it.kind == "trip" }.sortedByDescending { it.date }

    var featured by mutableStateOf<List<String>>(emptyList())
        private set
    var wallpapers by mutableStateOf<List<String>>(emptyList())
        private set

    private fun refreshFeatured() {
        if (!settings.showFeatured) {
            featured = emptyList()
            wallpapers = emptyList()
            return
        }
        val entries = index.entries
        val covers = memories.map { it.cover }
        val skip = HashSet<String>().apply {
            screenshotIds?.let { addAll(it) }
            for ((_, ids) in utilities) addAll(ids)
            // Featured less or never: not in Featured Photos or wallpapers.
            for (pp in people) if (pp.person.feature >= 1) addAll(pp.assetIds)
        }
        viewModelScope.launch {
            val f = withContext(Dispatchers.Default) { io.github.drtron1c.cloudphotos.memories.Curation.featured(entries, covers, skip) }
            featured = f
            withContext(Dispatchers.IO) { runCatching { io.github.drtron1c.cloudphotos.work.WidgetFeed.writeFeatured(getApplication<Application>().filesDir, f) } }
            wallpapers = withContext(Dispatchers.Default) { io.github.drtron1c.cloudphotos.memories.Curation.wallpapers(entries, f) }
        }
    }

    fun featuredList(): MediaList? = idsList("featured", "Featured Photos", featured, "featured")
    fun wallpaperList(): MediaList? = idsList("wallpapers", "Wallpaper Suggestions", wallpapers, "wallpaper")
    fun tripList(m: io.github.drtron1c.cloudphotos.memories.Memory): MediaList? {
        // The whole trip, not just the memory's picks.
        val first = m.ids.firstOrNull() ?: return null
        val inMemory = m.ids.toSet()
        val dates = index.entries.filter { it.id in inMemory }.map { it.date }
        val from = dates.minOrNull() ?: return null
        val to = dates.maxOrNull() ?: return null
        val ids = index.entries.filter { it.date in from..to }.map { it.id }
        return idsList("trip:$first", m.title, ids, "trip", keepOrder = false)
    }

    /**
     * Media types iCloud's website doesn't list, worked out on this device from the library:
     * Portrait, Animated, RAW and Screen Recordings.
     */
    fun localTypeList(kind: String): MediaList? {
        val (title, test) = LOCAL_TYPES[kind] ?: return null
        return virtualList("type:$kind", title, "type:$kind") { test(it) }
    }

    /** Memories made on the spot (a person's photos, a place…). */
    private val extraMemories = HashMap<String, io.github.drtron1c.cloudphotos.memories.Memory>()

    fun memoryById(id: String) = memories.firstOrNull { it.id == id } ?: extraMemories[id]

    fun playAsMemory(title: String, subtitle: String, ids: List<String>) {
        val set = ids.toSet()
        val group = index.entries.filter { it.id in set }
        val picked = io.github.drtron1c.cloudphotos.memories.MemoryMaker.pick(group, 45)
        if (picked.isEmpty()) { toast("No photos to show"); return }
        val m = io.github.drtron1c.cloudphotos.memories.Memory(
            "adhoc:" + title + ":" + ids.size, title, subtitle, "person", picked.map { it.id }, picked[picked.size / 3].id, picked.first().date,
        )
        extraMemories[m.id] = m
        playMemory(m)
    }
    fun memoryList(m: io.github.drtron1c.cloudphotos.memories.Memory): MediaList? = idsList("memory:" + m.id, m.title, m.ids, "onthisday")

    fun playMemory(m: io.github.drtron1c.cloudphotos.memories.Memory) {
        if (memoryList(m) == null) { toast("Still organising your library…"); return }
        open(Route.MemoryPlayer(m.id))
    }

    // ---------- Your changes to Memories (kept on this device) ----------

    /** Memories as made from the library, before your changes. */
    private var suggestedMemories: List<io.github.drtron1c.cloudphotos.memories.Memory> = emptyList()
    var memoryEdits by mutableStateOf(io.github.drtron1c.cloudphotos.memories.MemoryEdits.decode(settings.memoryEdits))
        private set

    private fun applyMemoryEdits() {
        val inLibrary = index.entries.mapTo(HashSet()) { it.id }
        // Never featuring someone keeps them out of the memories you made, too.
        val never = people.filter { it.person.feature >= 2 }.flatMapTo(HashSet()) { it.assetIds }
        memories = memoryEdits.apply(suggestedMemories) { it in inLibrary && it !in never }
        val forWidget = memories.map { it.title to it.cover }
        viewModelScope.launch(Dispatchers.IO) {
            runCatching { io.github.drtron1c.cloudphotos.work.WidgetFeed.writeMemories(getApplication<Application>().filesDir, forWidget) }
        }
    }

    private fun editMemories(change: (io.github.drtron1c.cloudphotos.memories.MemoryEdits) -> io.github.drtron1c.cloudphotos.memories.MemoryEdits) {
        memoryEdits = change(memoryEdits)
        settings.memoryEdits = memoryEdits.encode()
        applyMemoryEdits()
        refreshFeatured()
    }

    fun isFavouriteMemory(id: String) = id in memoryEdits.favourites
    val favouriteMemories: List<io.github.drtron1c.cloudphotos.memories.Memory> get() = memories.filter { it.id in memoryEdits.favourites }

    fun setMemoryFavourite(m: io.github.drtron1c.cloudphotos.memories.Memory, on: Boolean) {
        editMemories { it.favourite(m.id, on) }
        toast(if (on) "Added to Favourite Memories" else "Removed from Favourite Memories")
    }

    /** Delete Memory: the memory goes; its photos stay in your library. */
    fun deleteMemory(m: io.github.drtron1c.cloudphotos.memories.Memory) {
        editMemories { it.delete(m.id) }
        extraMemories.remove(m.id)
        toast("Memory deleted — its photos are still in your library")
    }

    fun renameMemory(m: io.github.drtron1c.cloudphotos.memories.Memory, title: String, subtitle: String) {
        val t = title.trim()
        if (t.isEmpty()) return
        editMemories { it.rename(m.id, t, subtitle.trim()) }
    }

    /** Remove from Memory: the photo stays in your library. */
    fun removeFromMemory(m: io.github.drtron1c.cloudphotos.memories.Memory, photoId: String) {
        editMemories { it.remove(m.id, photoId) }
        toast("Removed from this memory — it's still in your library")
    }

    fun memoryMusicFor(m: io.github.drtron1c.cloudphotos.memories.Memory): String = memoryEdits.music[m.id] ?: settings.memoryMusic
    fun setMemoryMusic(m: io.github.drtron1c.cloudphotos.memories.Memory, choice: String) = editMemories { it.music(m.id, choice) }

    /** Settings › Reset Suggested Memories: the ones you deleted come back. */
    fun resetSuggestedMemories() {
        editMemories { it.resetDeleted() }
        toast("Suggested memories reset")
    }

    /**
     * Create Memory from a description ("trips with Anna in 2024", "beach summer 2025") — found
     * with the same on-device search as Search, so never Hidden or Recently Deleted photos.
     */
    fun createMemory(description: String, done: (io.github.drtron1c.cloudphotos.memories.Memory?) -> Unit = {}) {
        val text = description.trim()
        if (text.isEmpty()) return
        if (!indexMatchesLibrary) { toast("Still organising your library… ${(index.progress * 100).toInt()}%"); done(null); return }
        viewModelScope.launch {
            busy = "Making your memory…"
            try {
                val ids = idsForDescription(text)
                val byId = index.entries.associateBy { it.id }
                val group = ids.mapNotNull { byId[it] }.filter { !it.video }.sortedBy { it.date }
                val picked = io.github.drtron1c.cloudphotos.memories.MemoryMaker.pick(group, 45)
                if (picked.size < 2) {
                    toast("Not enough photos for “$text” — try other words")
                    done(null)
                    return@launch
                }
                val zone = zoneId
                val first = java.time.Instant.ofEpochMilli(picked.first().date).atZone(zone).toLocalDate()
                val last = java.time.Instant.ofEpochMilli(picked.last().date).atZone(zone).toLocalDate()
                val fmt = java.time.format.DateTimeFormatter.ofPattern("d MMM yyyy", Locale.getDefault())
                val sub = if (first == last) first.format(fmt) else first.format(fmt) + " – " + last.format(fmt)
                val title = text.replaceFirstChar { it.titlecase(Locale.getDefault()) }
                val cover = picked.filter { it.favourite }.maxByOrNull { it.date } ?: picked[picked.size / 3]
                val m = io.github.drtron1c.cloudphotos.memories.Memory(
                    io.github.drtron1c.cloudphotos.memories.MemoryEdits.MADE + System.currentTimeMillis(), title, sub, "made",
                    picked.map { it.id }, cover.id, System.currentTimeMillis(),
                )
                editMemories { it.add(m) }
                done(m)
                playMemory(m)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                toast("Couldn't make the memory: ${e.message ?: e.javaClass.simpleName}")
                done(null)
            } finally {
                busy = null
            }
        }
    }

    /** The library photos a description means: its dates, people, words and (with Smart Search) what's in them. */
    private suspend fun idsForDescription(text: String): List<String> {
        val (rest, tagIds) = tagFilter(text)
        var m = SearchQuery.parse(rest.ifBlank { "photos" }) ?: return emptyList()
        var personIds: Set<String>? = tagIds
        if (settings.aiPeople && m.hasPhrase) {
            for (pp in people.filter { it.person.name.isNotBlank() }) {
                val name = pp.person.name.lowercase()
                val firstName = name.substringBefore(' ')
                val words = m.phrase.split(" ")
                val hit = when {
                    m.phrase.contains(name) -> name
                    firstName.length >= 3 && firstName in words -> firstName
                    else -> null
                }
                if (hit != null) {
                    personIds = personIds?.intersect(pp.assetIds.toSet()) ?: pp.assetIds.toSet()
                    SearchQuery.parse(rest.lowercase().replace(hit, " ").ifBlank { "photos" })?.let { m = it }
                    break
                }
            }
        }
        // Words about trips and outings are about when and where, not what's in the picture.
        val candidates = index.entries.filter { m.matchesFilters(it, zoneId) && (personIds == null || it.id in personIds) }.map { it.id }
        if (!m.hasPhrase) return candidates
        val byName = index.entries.filter { m.matches(it, zoneId) && (personIds == null || it.id in personIds) }.map { it.id }
        if (byName.isNotEmpty()) return byName
        val textReady = settings.aiText && vision.textDone.value > 0
        val out = LinkedHashSet<String>()
        if (textReady) out += withContext(Dispatchers.Default) { vision.searchText(m.phrase, candidates) }
        if (smartReady) {
            val (ranked, confident) = smart.rank(m.phrase, candidates)
            out += ranked.take(if (confident) 120 else 40).map { it.first }
        }
        // No AI search: the dates and people alone.
        return if (out.isEmpty() && !smartReady && !textReady) candidates else out.toList()
    }

    fun setMemoriesNotify(on: Boolean) {
        settings.memoriesNotify = on
        io.github.drtron1c.cloudphotos.memories.OnThisDayWorker.schedule(getApplication(), on)
    }

    // People & Pets

    var people by mutableStateOf<List<io.github.drtron1c.cloudphotos.ai.PersonPhotos>>(emptyList())
        private set
    var pets by mutableStateOf<Map<String, List<String>>>(emptyMap())
        private set
    var peopleLoading by mutableStateOf(false)
        private set
    /** People often photographed together (iPhone's Groups). */
    var peopleGroups by mutableStateOf<List<io.github.drtron1c.cloudphotos.memories.PeopleGroup>>(emptyList())
        private set

    /** "Ann & Bob", "Ann, Bob & Cat" (someone unnamed is "Someone"). */
    fun groupTitle(g: io.github.drtron1c.cloudphotos.memories.PeopleGroup): String {
        val names = g.people.map { id -> people.firstOrNull { it.person.id == id }?.person?.name?.ifBlank { null } ?: "Someone" }
        return if (names.size <= 2) names.joinToString(" & ") else names.dropLast(1).joinToString(", ") + " & " + names.last()
    }

    fun groupList(g: io.github.drtron1c.cloudphotos.memories.PeopleGroup): MediaList? =
        idsList("group:" + g.people.joinToString("+"), groupTitle(g), g.photos, "people", keepOrder = false)

    fun setPersonFavorite(id: String, on: Boolean) {
        viewModelScope.launch { vision.setFavorite(id, on); refreshPeople() }
    }

    /** Make Key Photo: this photo's face shows for them. */
    fun setPersonKey(id: String, asset: Asset) {
        viewModelScope.launch { vision.setKey(id, asset.id); refreshPeople(); toast("Key photo set") }
    }

    /** Feature less (1) or never (2) in Memories, Featured Photos and Wallpaper Suggestions; 0 = normally. */
    fun setPersonFeature(id: String, level: Int) {
        viewModelScope.launch {
            vision.setFeature(id, level)
            refreshPeople()
            memoriesFor = null
            refreshMemories(force = true)
            toast(when (level) { 2 -> "They'll never be featured"; 1 -> "They'll be featured less"; else -> "They'll be featured normally" })
        }
    }

    /** "Not this person": these photos leave them. */
    fun notThisPerson(id: String, assets: List<Asset>, done: () -> Unit = {}) {
        viewModelScope.launch {
            vision.exclude(id, assets.map { it.id })
            refreshPeople()
            toast(if (assets.size == 1) "Removed from this person" else "${assets.size} removed from this person")
            done()
        }
    }

    /** Review (Confirm Additional Photos): faces that might be them. */
    suspend fun reviewCandidates(id: String): List<io.github.drtron1c.cloudphotos.ai.FaceCandidate> =
        if (!settings.aiPeople) emptyList() else vision.candidates(id, index.entries.map { it.id }.toSet())

    fun answerReview(id: String, c: io.github.drtron1c.cloudphotos.ai.FaceCandidate, yes: Boolean) {
        viewModelScope.launch { if (yes) vision.confirm(id, c.assetId, c.box) else vision.exclude(id, listOf(c.assetId)) }
    }

    fun refreshPeople() {
        if (!indexMatchesLibrary) return
        val visible = index.entries.map { it.id }.toSet()
        peopleLoading = true
        viewModelScope.launch {
            try {
                if (settings.aiPeople) {
                    people = vision.people(visible)
                    peopleGroups = io.github.drtron1c.cloudphotos.memories.Curation.groups(people.map { it.person.id to it.assetIds })
                }
                if (settings.aiSearch && smartReady) pets = smart.pets(index.entries.filter { !it.video }.map { it.id })
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                toast("Couldn't group faces: ${e.message ?: e.javaClass.simpleName}")
            } finally {
                peopleLoading = false
            }
        }
    }

    fun personList(id: String): MediaList? {
        val p = people.firstOrNull { it.person.id == id } ?: return null
        return idsList("person:$id", p.person.name.ifBlank { "Person" }, p.assetIds, "people", keepOrder = false)
    }

    // ---------- Star ratings and keywords (iOS 27), kept on this device only ----------

    private val tagsFile get() = File(getApplication<Application>().filesDir, "tags.json")

    /** Ratings (0–5) and keywords by photo id. */
    val tags = androidx.compose.runtime.mutableStateMapOf<String, AssetTags>().apply {
        runCatching {
            val f = File(getApplication<Application>().filesDir, "tags.json")
            if (f.exists()) {
                val o = JSONObject(f.readText())
                for (id in o.keys()) {
                    val t = o.getJSONObject(id)
                    val k = t.optJSONArray("k")
                    put(id, AssetTags(t.optInt("r"), if (k == null) emptyList() else List(k.length()) { k.getString(it) }))
                }
            }
        }
    }

    fun tagsOf(id: String): AssetTags = tags[id] ?: AssetTags()

    /** Goes up whenever a rating or keyword changes (so the rating filter redraws). */
    var tagsVersion by mutableIntStateOf(0)
        private set

    fun setTags(id: String, t: AssetTags) {
        if (t.isEmpty) tags.remove(id) else tags[id] = t
        tagsVersion++
        val snapshot = tags.toMap()
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                val o = JSONObject()
                for ((k, v) in snapshot) o.put(k, JSONObject().put("r", v.rating).put("k", JSONArray(v.keywords)))
                val tmp = File(tagsFile.path + ".tmp")
                tmp.writeText(o.toString())
                tmp.renameTo(tagsFile)
            }
        }
    }

    /** Every keyword used, A–Z (for suggestions). */
    val allKeywords: List<String> get() = tags.values.flatMap { it.keywords }.distinctBy { it.lowercase() }.sortedBy { it.lowercase() }

    /** Takes "N stars" and any of your keywords out of [query]: what's left, and the photos they allow (null = no such words). */
    fun tagFilter(query: String): Pair<String, Set<String>?> {
        var q = query
        var ids: Set<String>? = null
        Regex("""\b([1-5])\s*(?:★|stars?)(?=\s|$)""", RegexOption.IGNORE_CASE).find(q)?.let { hit ->
            val n = hit.groupValues[1].toInt()
            ids = tags.filterValues { it.rating >= n }.keys
            q = q.removeRange(hit.range)
        }
        val lower = q.lowercase()
        val kw = allKeywords.map { it.lowercase() }
            .filter { k -> Regex("(^|\\s)" + Regex.escape(k) + "(\\s|$)").containsMatchIn(lower) }
            .maxByOrNull { it.length }
        if (kw != null) {
            val withKw = tags.filterValues { t -> t.keywords.any { it.lowercase() == kw } }.keys
            ids = ids?.intersect(withKw) ?: withKw
            q = lower.replaceFirst(kw, " ")
        }
        return q.trim() to ids
    }

    /** Live Photo effects chosen on this device (missing = Live). */
    val liveEffects = androidx.compose.runtime.mutableStateMapOf<String, LiveEffect>().apply {
        for (line in settings.liveEffects.lines()) {
            val id = line.substringBefore('=', "")
            val e = runCatching { LiveEffect.valueOf(line.substringAfter('=')) }.getOrNull()
            if (id.isNotEmpty() && e != null && e != LiveEffect.Live) put(id, e)
        }
    }

    fun liveEffect(id: String): LiveEffect = liveEffects[id] ?: LiveEffect.Live

    fun setLiveEffect(id: String, effect: LiveEffect) {
        if (effect == LiveEffect.Live) liveEffects.remove(id) else liveEffects[id] = effect
        settings.liveEffects = liveEffects.entries.joinToString("\n") { it.key + "=" + it.value.name }
    }

    /** A Live Photo's motion decoded for Loop, Bounce and Long Exposure (kept in the cache folder). */
    suspend fun liveClip(motion: Version): LiveClip? =
        LiveClips.prepare(getApplication<Application>().cacheDir, mediaCache, mediaUri(motion), motion.checksum, motion.size)

    /** Receipts, Handwriting, Illustrations, QR Codes, Documents, Identity Documents (on-device; see SmartSearch.utilities). */
    var utilities by mutableStateOf<Map<String, List<String>>>(emptyMap())
        private set
    private var utilitiesFor: Any? = null

    fun refreshUtilities() {
        if (!indexMatchesLibrary || !smartReady) return
        val entries = index.entries
        val key = entries to smart.indexed.value
        if (utilitiesFor == key) return
        utilitiesFor = key
        viewModelScope.launch {
            try {
                utilities = smart.utilities(entries.filter { !it.video }.map { it.id })
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                utilitiesFor = null
            }
        }
    }

    fun utilityList(kind: String): MediaList? {
        val ids = utilities[kind] ?: return null
        return idsList("util:$kind", UTILITY_TITLES[kind] ?: kind, ids, UTILITY_ICONS[kind] ?: "photo", keepOrder = false)
    }

    /** Recent Days, as on iPhone: the latest days with photos, newest first, each with its photos. */
    fun recentDays(max: Int = 14): List<Pair<java.time.LocalDate, List<String>>> {
        if (!indexMatchesLibrary) return emptyList()
        val byDay = LinkedHashMap<java.time.LocalDate, MutableList<String>>()
        for (e in index.entries.sortedByDescending { it.date }) {
            if (e.date <= 0) continue
            val d = java.time.Instant.ofEpochMilli(e.date).atZone(zoneId).toLocalDate()
            if (d !in byDay && byDay.size >= max) break
            byDay.getOrPut(d) { ArrayList() } += e.id
        }
        return byDay.entries.map { it.key to it.value }
    }

    /** "Today", "Yesterday", "Wednesday", "2 December", "2 December 2025". */
    fun dayTitle(d: java.time.LocalDate): String {
        val today = java.time.LocalDate.now(zoneId)
        return when {
            d == today -> "Today"
            d == today.minusDays(1) -> "Yesterday"
            d.isAfter(today.minusDays(7)) -> d.dayOfWeek.getDisplayName(java.time.format.TextStyle.FULL, java.util.Locale.getDefault())
            d.year == today.year -> d.format(java.time.format.DateTimeFormatter.ofPattern("d MMMM"))
            else -> d.format(java.time.format.DateTimeFormatter.ofPattern("d MMMM yyyy"))
        }
    }

    fun dayList(d: java.time.LocalDate, ids: List<String>): MediaList? = idsList("day:$d", dayTitle(d), ids, "days", keepOrder = false)

    fun petList(kind: String): MediaList? {
        val ids = pets[kind] ?: return null
        return idsList("pets:$kind", if (kind == "dogs") "Dogs" else "Cats", ids, "people", keepOrder = false)
    }

    fun renamePerson(id: String, name: String) {
        viewModelScope.launch { vision.rename(id, name); refreshPeople(); memoriesFor = null }
    }

    fun mergePeople(into: String, other: String) {
        viewModelScope.launch { vision.merge(into, other); refreshPeople() }
    }

    fun hidePerson(id: String) {
        viewModelScope.launch { vision.hide(id); refreshPeople(); toast("They won't be shown in People") }
    }

    fun namesIn(assetId: String): List<String> = if (settings.aiPeople) vision.namesIn(assetId) else emptyList()
    fun facesIn(assetId: String): List<io.github.drtron1c.cloudphotos.ai.FaceIn> = if (settings.aiPeople) vision.facesIn(assetId) else emptyList()

    private val lookUpper by lazy { io.github.drtron1c.cloudphotos.ai.LookUp(smart) }

    /**
     * Visual Look Up for a photo (Smart Search's model, on this device), or null when there's
     * nothing to name. Never for Hidden or Recently Deleted photos.
     */
    suspend fun lookUp(asset: Asset): io.github.drtron1c.cloudphotos.ai.LookUpResult? {
        if (!smartReady || asset.isHidden || asset.isDeleted || asset.isVideo) return null
        return runCatching { lookUpper.find(asset.id) }.getOrNull()
    }

    fun setAiPeople(on: Boolean) {
        settings.aiPeople = on
        restartAnalysis()
    }

    fun setAiText(on: Boolean) {
        settings.aiText = on
        restartAnalysis()
    }

    private fun restartAnalysis() {
        val app = getApplication<Application>()
        SmartIndexWorker.stop(app)
        if (settings.aiSearch || settings.aiPeople || settings.aiText) SmartIndexWorker.start(app, settings)
    }

    fun deletePeopleData() {
        settings.aiPeople = false
        vision.deleteFaces()
        people = emptyList()
        restartAnalysis()
        toast("Faces and names deleted from this device")
    }

    fun deleteTextData() {
        settings.aiText = false
        vision.deleteText()
        restartAnalysis()
        toast("Text from photos deleted from this device")
    }

    /** Text-with-positions already read this session (Live Text). */
    /** Text read from photos this session (library photos only — never Hidden / Recently Deleted). */
    private val textLayouts = androidx.compose.runtime.mutableStateMapOf<String, io.github.drtron1c.cloudphotos.ai.TextLayout>()
    private val textReading = HashMap<String, MutableList<(io.github.drtron1c.cloudphotos.ai.TextLayout?) -> Unit>>()

    fun textLayoutOf(id: String): io.github.drtron1c.cloudphotos.ai.TextLayout? = textLayouts[id]

    /** Text copied from a photo (Live Text) goes to the clipboard. */
    fun copyText(text: String) {
        val cm = getApplication<Application>().getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
        cm.setPrimaryClip(android.content.ClipData.newPlainText("Text from photo", text))
        lastCopiedText = text
        toast("Copied")
    }

    /** Tests: what was last copied (reading the clipboard back is restricted on Android 10+). */
    @androidx.annotation.VisibleForTesting
    var lastCopiedText: String? = null
        private set

    /** Tests: as if the photo's text had been read. */
    @androidx.annotation.VisibleForTesting
    fun putTextLayoutForTest(id: String, layout: io.github.drtron1c.cloudphotos.ai.TextLayout) { textLayouts[id] = layout }

    /**
     * Reads a photo's text on the device (Live Text). [private] (Hidden / Recently Deleted): read
     * only because you asked, and nothing is kept — not in this session's list, not in search.
     */
    fun readText(asset: Asset, quiet: Boolean = false, privateAsk: Boolean = false, onResult: (io.github.drtron1c.cloudphotos.ai.TextLayout?) -> Unit) {
        // What's on this device is read when you look at it, and nothing read is kept.
        val private = privateAsk || asset.isOnDevice
        if (!private) textLayouts[asset.id]?.let { onResult(it); return }
        val key = (if (private) "private:" else "") + asset.id
        // Already being read (e.g. in the background): wait for that instead of reading twice.
        textReading[key]?.let { waiting ->
            waiting += onResult
            if (!quiet) showReadingLater(key)
            return
        }
        val waiting = mutableListOf(onResult)
        textReading[key] = waiting
        fun finish(layout: io.github.drtron1c.cloudphotos.ai.TextLayout?) {
            textReading.remove(key)
            waiting.forEach { it(layout) }
        }
        viewModelScope.launch {
            vision.load()
            if (!vision.textPack.present()) {
                if (quiet || offlineMode) { if (!quiet) toast("The text reader isn't downloaded yet"); finish(null); return@launch }
                busy = "Getting the text reader (${megabytes(vision.textPack.downloadSize)}, once)…"
                val ok = vision.textPack.download(http)
                busy = null
                if (!ok) { toast("Couldn't download the text reader"); finish(null); return@launch }
            }
            if (!quiet) showReadingLater(key)
            try {
                val v = asset.edited ?: asset.medium ?: asset.thumbnail
                val bytes = withContext(Dispatchers.IO) {
                    if (v != null && v.url.startsWith("content://")) {
                        return@withContext getApplication<Application>().contentResolver.openInputStream(Uri.parse(v.url))?.use { it.readBytes() }
                    }
                    val local = v?.let { model(it) } as? File
                    local?.readBytes() ?: v?.let { ver ->
                        imageLoader.diskCache?.openSnapshot(ver.checksum)?.use { File(it.data.toString()).readBytes() }
                            ?: http.newCall(okhttp3.Request.Builder().url(ver.url).build()).execute().use { r -> if (r.isSuccessful) r.body?.bytes() else null }
                    }
                }
                val layout = bytes?.let { b -> withContext(Dispatchers.Default) { vision.readLayout(asset.id, b, remember = !private) } }
                // Only our own message (reading in the background mustn't clear an upload's, say).
                if (busy == "Reading text…") busy = null
                if (layout == null) { if (!quiet) toast("Couldn't read this photo"); finish(null); return@launch }
                if (!private) {
                    textLayouts[asset.id] = layout
                    if (settings.aiText) vision.save()
                }
                finish(layout)
            } catch (e: CancellationException) {
                textReading.remove(key)
                throw e
            } catch (e: Throwable) {
                if (busy == "Reading text…") busy = null
                if (!quiet) toast("Couldn't read the text: ${e.message ?: e.javaClass.simpleName}")
                finish(null)
            }
        }
    }

    /** "Reading text…" only if it's taking a while (usually it's ready before you ask). */
    private fun showReadingLater(key: String) {
        viewModelScope.launch {
            delay(600)
            if (textReading.containsKey(key) && busy == null) busy = "Reading text…"
        }
    }

    /** Whether the text reader is on the device (long-press can select text straight away). */
    val textReaderReady get() = vision.textPack.present()

    // Places

    class PlaceGroup(val label: String, val ids: List<String>, val lat: Double, val lon: Double)

    var places by mutableStateOf<List<PlaceGroup>>(emptyList())
        private set
    private var placesFor: Any? = null

    /** Photos with a location, grouped by town (offline place names). */
    fun refreshPlaces() {
        if (!indexMatchesLibrary) return
        val entries = index.entries
        if (placesFor === entries) return
        placesFor = entries
        viewModelScope.launch {
            places = withContext(Dispatchers.Default) {
                entries.filter { it.lat != null && it.lon != null && !(it.lat == 0.0 && it.lon == 0.0) }
                    .groupBy { geo.label(it.lat!!, it.lon!!) ?: "Elsewhere" }
                    .map { (label, list) -> PlaceGroup(label, list.map { it.id }, list.map { it.lat!! }.average(), list.map { it.lon!! }.average()) }
                    .sortedByDescending { it.ids.size }
            }
        }
    }

    fun mapPoints(): List<io.github.drtron1c.cloudphotos.places.MapPoint> =
        index.entries.filter { it.lat != null && it.lon != null && !(it.lat == 0.0 && it.lon == 0.0) }
            .map { io.github.drtron1c.cloudphotos.places.MapPoint(it.id, it.lat!!, it.lon!!) }

    fun placeLabel(lat: Double, lon: Double): String? = runCatching { geo.label(lat, lon) }.getOrNull()
    fun geoOrNull(): io.github.drtron1c.cloudphotos.places.Geo? = runCatching { geo }.getOrNull()

    /** Library photos taken within about a kilometre of here. */
    fun photosNear(lat: Double, lon: Double): List<String> =
        index.entries.filter { e ->
            val la = e.lat; val lo = e.lon
            la != null && lo != null && io.github.drtron1c.cloudphotos.memories.MemoryMaker.distanceKm(lat, lon, la, lo) <= 1.0
        }.map { it.id }

    // Similar photos

    var similar by mutableStateOf<List<List<String>>?>(null)
        private set

    fun refreshSimilar() {
        if (!indexMatchesLibrary || !smartReady) return
        viewModelScope.launch {
            val ordered = index.entries.filter { !it.video }.sortedBy { it.date }.map { it.id to it.date }
            similar = smart.similarGroups(ordered)
        }
    }

    /** Best of a group to keep: favourite, then edited, then the biggest file, then the first taken. */
    fun bestOf(ids: List<String>): String {
        val byId = index.entries.associateBy { it.id }
        return ids.maxWith(compareBy<String>({ byId[it]?.favourite == true }, { byId[it]?.edited == true }, { byId[it]?.size ?: 0L }, { -(byId[it]?.date ?: 0L) }))
    }

    /** Delete by id (Similar Photos clean-up): moved to Recently Deleted, like the iPhone. */
    fun deleteIds(ids: Collection<String>, done: () -> Unit = {}) {
        val assets = ids.mapNotNull { assetFor(it) }
        if (assets.size < ids.size) { toast("Still loading those photos — try again in a moment"); return }
        delete(assets) {
            similar = similar?.map { g -> g.filter { it !in ids } }?.filter { it.size >= 2 }
            done()
        }
    }

    // Trim

    /** Saves the part of a video between [startMs] and [endMs] as a new clip (to iCloud, or this device). */
    /**
     * Saves a video's edit — trim, mute, look, crop — as a new clip (the original stays as it is):
     * into the library when uploading is available, otherwise to this device.
     */
    fun saveVideoEdit(asset: Asset, startMs: Long, endMs: Long, edit: VideoEdits.Edit, done: () -> Unit) {
        if (asset.isHidden) { toast(HIDDEN_STAYS); return }
        val app = getApplication<Application>()
        val word = if (edit.redraws || edit.mute) "Saving" else "Trimming"
        viewModelScope.launch {
            busy = "Downloading the video…"
            val dir = File(app.cacheDir, "trim").apply { mkdirs() }
            var input: File? = null
            var output: File? = null
            try {
                input = graph.media.downloadCurrent(asset, dir, compatible = false)
                val suffix = if (edit.redraws || edit.mute) "_edit" else "_trim"
                output = File(dir, asset.filename.substringBeforeLast('.') + suffix + ".MP4")
                VideoEdits.export(app, input, output, startMs, endMs, edit) { p -> busy = "$word… ${(p * 100).toInt()}%" }
                if (canUpload) {
                    busy = "Adding to your library…"
                    graph.photos.upload(output, output.name, asset.date + startMs)
                    busy = null
                    toast("Saved as a new video — it'll appear in your library shortly")
                    afterUpload(1)
                } else {
                    busy = "Saving…"
                    withContext(Dispatchers.IO) { VideoTrimmer.saveToGallery(app, output, asset.date + startMs) }
                    busy = null
                    toast("Saved to Gallery › Cloud Photos")
                }
                done()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                busy = null
                toast("Couldn't save the video: ${e.message ?: e.javaClass.simpleName}")
            } finally {
                busy = null
                input?.delete()
                output?.delete()
            }
        }
    }

    /**
     * Save Video (a slideshow or a memory): its photos as a film with a gentle pan and zoom and
     * its music, made on this device and added to your library like any new video. Never from
     * Hidden or Recently Deleted (the film would put them in the library).
     */
    fun saveSlideshowVideo(list: MediaList, order: List<Int>, music: String, secondsEach: Int, kenBurns: Boolean, title: String) {
        if (list.spec.kind == AlbumKind.Hidden || list.spec.kind == AlbumKind.Deleted) { toast(HIDDEN_STAYS); return }
        if (offlineMode) { toast("Not available offline"); return }
        val app = getApplication<Application>()
        viewModelScope.launch {
            val dir = File(app.cacheDir, "movie").apply { mkdirs(); listFiles()?.forEach { it.delete() } }
            val out = File(dir, title.replace(Regex("[^A-Za-z0-9 _-]"), "").trim().ifEmpty { "Slideshow" }.replace(' ', '_') + ".MP4")
            try {
                busy = "Getting the photos ready…"
                val photos = ArrayList<File>()
                var portrait = 0
                for (idx in order.take(150)) {
                    list.ensure(idx)
                    var a = list[idx]
                    var tries = 0
                    while (a == null && tries < 60) { delay(100); tries++; a = list[idx] }
                    if (a == null || a.isVideo || a.isHidden) continue
                    val image = a.displayImage ?: continue
                    val result = runCatching {
                        imageLoader.execute(
                            coil3.request.ImageRequest.Builder(app).data(model(image)).diskCacheKey(image.checksum)
                                .size(1920).allowHardware(false).build()
                        )
                    }.getOrNull()
                    val bmp = (result as? coil3.request.SuccessResult)?.image?.toBitmap() ?: continue
                    if (bmp.height > bmp.width) portrait++
                    val f = File(dir, "p${photos.size}.jpg")
                    withContext(Dispatchers.IO) { f.outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 92, it) } }
                    photos += f
                    busy = "Getting the photos ready… ${photos.size}"
                }
                if (photos.isEmpty()) { toast("No photos to put in the video"); return@launch }
                val musicUri = if (music == "none") null else io.github.drtron1c.cloudphotos.memories.MemorySoundtrack.uri(app, settings, music)
                busy = "Making the video…"
                Movies.slideshow(app, photos, musicUri, secondsEach, kenBurns, landscape = portrait * 2 <= photos.size, output = out) { p ->
                    busy = "Making the video… ${(p * 100).toInt()}%"
                }
                if (canUpload) {
                    busy = "Adding to your library…"
                    graph.photos.upload(out, out.name, System.currentTimeMillis())
                    toast("Video saved — it'll appear in your library shortly")
                    afterUpload(1)
                } else {
                    busy = "Saving…"
                    withContext(Dispatchers.IO) { VideoTrimmer.saveToGallery(app, out, System.currentTimeMillis()) }
                    toast("Saved to Gallery › Cloud Photos")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                toast("Couldn't make the video: ${e.message ?: e.javaClass.simpleName}")
            } finally {
                busy = null
                dir.listFiles()?.forEach { it.delete() }
            }
        }
    }

    // ---------------- Import from a camera or card ----------------

    /** What's on the picked camera / card (null before one is picked). */
    var importItems by mutableStateOf<List<io.github.drtron1c.cloudphotos.ui.ImportItem>?>(null)
        private set
    var importScanning by mutableStateOf(false)
        private set

    fun scanForImport(tree: Uri) {
        val app = getApplication<Application>()
        viewModelScope.launch {
            importScanning = true
            try {
                val have = index.entries.mapTo(HashSet()) { it.name.lowercase() + "|" + it.size }
                val found = withContext(Dispatchers.IO) { walkTree(app, tree) }
                importItems = found.map { (uri, meta, mime) ->
                    val size = meta[1].toLongOrNull() ?: 0L
                    ImportItem(uri, meta[0], size, meta[2].toLongOrNull() ?: 0L, mime, (meta[0].lowercase() + "|" + size) in have)
                }.sortedByDescending { it.modified }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                toast("Couldn't read it: ${e.message ?: e.javaClass.simpleName}")
                importItems = emptyList()
            } finally {
                importScanning = false
            }
        }
    }

    /** Uploads [items] into your library; [done] gets the ones that made it (to offer deleting them). */
    fun importFromCard(items: List<ImportItem>, done: (List<ImportItem>) -> Unit) {
        if (items.isEmpty()) return
        if (!canUpload) { toast("Uploading isn't available for this account on the web"); return }
        val app = getApplication<Application>()
        viewModelScope.launch {
            val ok = ArrayList<ImportItem>()
            val dir = File(app.cacheDir, "upload").apply { mkdirs() }
            items.forEachIndexed { i, it ->
                uploadStatus = "Importing ${i + 1} of ${items.size}…"
                val f = File(dir, "import_" + System.nanoTime() + "_" + it.name.replace('/', '_'))
                try {
                    withContext(Dispatchers.IO) {
                        app.contentResolver.openInputStream(it.uri)?.use { input -> f.outputStream().use { o -> input.copyTo(o, 256 * 1024) } }
                            ?: throw java.io.IOException("Couldn't read ${it.name}")
                    }
                    graph.photos.upload(f, it.name, if (it.modified > 0) it.modified else System.currentTimeMillis())
                    ok += it
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Throwable) {
                    toast(friendly(e))
                } finally {
                    f.delete()
                }
            }
            // Remembered (by name and size, on this device) for Collections › Imports.
            val stamp = System.currentTimeMillis()
            settings.imports = (ok.map { "$stamp|" + it.name.lowercase() + "|" + it.size } + settings.imports.split('\n').filter { it.isNotBlank() })
                .take(5000).joinToString("\n")
            importItems = importItems?.map { x -> if (ok.any { it.uri == x.uri }) ImportItem(x.uri, x.name, x.size, x.modified, x.mime, true) else x }
            afterUpload(ok.size)
            if (ok.isNotEmpty()) done(ok)
        }
    }

    /** Delete Imported Items: off the camera or card (never your library). */
    fun deleteImported(items: List<ImportItem>) {
        val app = getApplication<Application>()
        viewModelScope.launch {
            val gone = HashSet<Uri>()
            withContext(Dispatchers.IO) {
                for (it in items) {
                    if (runCatching { android.provider.DocumentsContract.deleteDocument(app.contentResolver, it.uri) }.getOrDefault(false)) gone += it.uri
                }
            }
            importItems = importItems?.filter { it.uri !in gone }
            toast(if (gone.size == items.size) "Deleted from the card" else "Deleted ${gone.size} of ${items.size} — the card may be read-only")
        }
    }

    /** Collections › Imports: what you imported here, newest import first. */
    fun importsList(): MediaList? {
        val keys = settings.imports.split('\n').mapNotNull { line ->
            val parts = line.split('|')
            if (parts.size < 3) null else parts[1] + "|" + parts[2]
        }.toSet()
        if (keys.isEmpty()) return null
        return virtualList("imports", "Imports", "import") { (it.name.lowercase() + "|" + it.size) in keys }
    }

    // ---------------- Shared Albums: posting, comments, likes ----------------

    fun sharedAlbumOf(list: MediaList): SharedAlbum? =
        if (list.spec.kind == AlbumKind.Shared) runCatching { SharedAlbum.fromJson(JSONObject(list.spec.filterJson ?: "{}")) }.getOrNull() else null

    /** Photos and videos from this device into a shared album. */
    fun postToShared(album: SharedAlbum, uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            var ok = 0
            uris.forEachIndexed { i, uri ->
                uploadStatus = if (uris.size == 1) "Adding to “${album.name}”…" else "Adding ${i + 1} of ${uris.size} to “${album.name}”…"
                try {
                    val (file, name, _) = graph.media.stageForUpload(uri)
                    try { graph.photos.sharedUpload(album, file, name); ok++ } finally { file.delete() }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Throwable) {
                    toast(friendly(e))
                }
            }
            afterSharedPost(album, ok)
        }
    }

    /** Library photos into a shared album (each original is fetched, then posted). */
    fun addToShared(album: SharedAlbum, assets: List<Asset>, done: () -> Unit = {}) {
        if (assets.isEmpty()) return
        val dir = File(getApplication<Application>().cacheDir, "upload").apply { mkdirs() }
        viewModelScope.launch {
            var ok = 0
            assets.forEachIndexed { i, a ->
                uploadStatus = if (assets.size == 1) "Adding to “${album.name}”…" else "Adding ${i + 1} of ${assets.size} to “${album.name}”…"
                try {
                    val file = graph.media.downloadCurrent(a, dir, compatible = false)
                    try { graph.photos.sharedUpload(album, file, file.name); ok++ } finally { file.delete() }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Throwable) {
                    toast("${a.filename}: ${friendly(e)}")
                }
            }
            done()
            afterSharedPost(album, ok)
        }
    }

    private suspend fun afterSharedPost(album: SharedAlbum, ok: Int) {
        uploadStatus = if (ok > 0) "Added $ok to “${album.name}” — iCloud is processing…" else null
        if (ok > 0) {
            delay(6000)
            lists[keyFor(AlbumSpec.shared(album))]?.refresh()
            delay(1500)
            uploadStatus = null
        }
    }

    fun loadComments(album: SharedAlbum, asset: Asset, onResult: (List<io.github.drtron1c.cloudphotos.photos.SharedComment>) -> Unit) {
        viewModelScope.launch {
            try {
                onResult(graph.photos.sharedComments(album, asset))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                toast("Couldn't load comments: ${friendly(e)}")
                onResult(emptyList())
            }
        }
    }

    fun addComment(album: SharedAlbum, asset: Asset, text: String, done: () -> Unit) {
        val t = text.trim()
        if (t.isEmpty()) return
        viewModelScope.launch {
            try {
                graph.photos.sharedComment(album, asset, t)
                done()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                toast("Couldn't post the comment: ${friendly(e)}")
            }
        }
    }

    /** Like, or take your like back. */
    fun toggleLike(album: SharedAlbum, asset: Asset, comments: List<io.github.drtron1c.cloudphotos.photos.SharedComment>, done: () -> Unit) {
        viewModelScope.launch {
            try {
                val mine = comments.firstOrNull { it.isLike && it.byMe }
                if (mine != null) graph.photos.sharedDeleteComment(album, asset, mine) else graph.photos.sharedComment(album, asset, null)
                done()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                toast("Couldn't update your like: ${friendly(e)}")
            }
        }
    }

    fun deleteComment(album: SharedAlbum, asset: Asset, c: io.github.drtron1c.cloudphotos.photos.SharedComment, done: () -> Unit) {
        viewModelScope.launch {
            try {
                graph.photos.sharedDeleteComment(album, asset, c)
                done()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                toast("Couldn't delete the comment: ${friendly(e)}")
            }
        }
    }

    // ---------------- copy, drag & drop, frames, export ----------------

    /** Ctrl+C / Copy: the photo on the clipboard, ready to paste into another app. */
    fun copyToClipboard(asset: Asset) {
        val app = getApplication<Application>()
        fun put(uri: Uri, name: String) {
            val cm = app.getSystemService(android.content.ClipboardManager::class.java) ?: return
            cm.setPrimaryClip(android.content.ClipData.newUri(app.contentResolver, name, uri))
            toast("Copied")
        }
        val cached = if (!asset.isVideo) LocalCopies.cachedCopy(app, imageLoader, asset) { model(it) } else null
        if (cached != null) {
            put(cached.first, asset.filename); return
        }
        if (offlineMode && !asset.isOnDevice) { toast("Not available offline"); return }
        viewModelScope.launch {
            busy = "Preparing…"
            try {
                val dir = File(app.cacheDir, "drag").apply { mkdirs() }
                val file = graph.media.downloadCurrent(asset, dir, settings.shareFormat != io.github.drtron1c.cloudphotos.photos.ShareOptions.CURRENT)
                put(androidx.core.content.FileProvider.getUriForFile(app, app.packageName + ".files", file), file.name)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                toast(friendly(e))
            } finally {
                busy = null
            }
        }
    }

    /** Long-press drags the photo out when another app is on screen too (split screen, floating window). */
    fun canDragOut(context: android.content.Context): Boolean =
        context.findActivity()?.isInMultiWindowMode == true

    fun startDragOut(view: android.view.View, asset: Asset) {
        val app = getApplication<Application>()
        val copy = LocalCopies.cachedCopy(app, imageLoader, asset) { model(it) }
        if (copy == null) { toast("Still loading — try again in a moment"); return }
        val clip = android.content.ClipData(
            android.content.ClipDescription(asset.filename, arrayOf(copy.second)),
            android.content.ClipData.Item(copy.first),
        )
        val thumb = asset.thumbnail?.let { imageLoader.memoryCache?.get(coil3.memory.MemoryCache.Key(it.checksum))?.image }
        val bmp = (thumb as? coil3.BitmapImage)?.bitmap
        val shadow = if (bmp != null) ThumbShadow(view, bmp) else android.view.View.DragShadowBuilder(view)
        val flags = android.view.View.DRAG_FLAG_GLOBAL or android.view.View.DRAG_FLAG_GLOBAL_URI_READ
        if (!view.startDragAndDrop(clip, shadow, DRAG_FROM_HERE, flags)) toast("Couldn't start dragging")
    }

    /** Photos dropped onto the app from another app go to iCloud. */
    fun onDrop(uris: List<Uri>) {
        if (uris.isEmpty()) return
        if (!canUpload) { toast("Uploading isn't available right now"); return }
        upload(uris)
    }

    /** Save the frame on screen as a photo (to this device, or to your iCloud library). */
    fun saveFrame(asset: Asset, frame: Bitmap, positionMs: Long, toLibrary: Boolean) {
        if (toLibrary && asset.isHidden) { toast(HIDDEN_STAYS); return }
        // Nor onto the device: the frame would turn up in every gallery (and On This Device).
        if (!toLibrary && asset.isHidden) { toast("Frames of hidden videos are never saved to the device"); return }
        val app = getApplication<Application>()
        val base = asset.filename.substringBeforeLast('.')
        val name = "${base}_frame_${positionMs / 1000}s.JPG"
        val taken = if (asset.date > 0) asset.date + positionMs else System.currentTimeMillis()
        viewModelScope.launch {
            busy = "Saving frame…"
            try {
                if (toLibrary) {
                    val dir = File(app.cacheDir, "frames").apply { mkdirs() }
                    val file = File(dir, name)
                    withContext(Dispatchers.IO) { file.outputStream().use { frame.compress(Bitmap.CompressFormat.JPEG, 95, it) } }
                    try {
                        graph.photos.upload(file, name, taken)
                    } finally {
                        file.delete()
                    }
                    busy = null
                    toast("Frame added to your library")
                    afterUpload(1)
                } else {
                    withContext(Dispatchers.IO) { LocalCopies.saveBitmapToGallery(app, frame, name, taken) }
                    toast("Frame saved to Gallery › Cloud Photos")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                handleError(e)
            } finally {
                busy = null
                frame.recycle()
            }
        }
    }

    /** Waiting for the folder picker: what to export and in which format. */
    var exportRequest by mutableStateOf<ExportRequest?>(null)

    fun exportAssets(all: List<Asset>, title: String) {
        // Hidden stays in Hidden (an exported copy would show up in galleries).
        val assets = all.filter { !it.isHidden }
        if (assets.size < all.size) toast("Hidden items are never exported — unhide them first")
        if (assets.isEmpty()) return
        exportRequest = ExportRequest(title, assets, null)
    }

    fun exportAll(list: MediaList) {
        if (list.spec.kind == AlbumKind.Hidden) { toast("Hidden items are never exported — unhide them first"); return }
        exportRequest = ExportRequest(list.spec.title, emptyList(), list)
    }

    /** Folder picked: copy everything there, one at a time (keep the app open for big exports). */
    fun runExport(request: ExportRequest, tree: Uri, compatible: Boolean) {
        exportRequest = null
        viewModelScope.launch {
            try {
                val assets = request.assets.ifEmpty {
                    uploadStatus = "Getting ${request.title} ready…"
                    loadAll(request.list ?: return@launch)
                }.filter { !it.isHidden }
                var done = 0
                var failed = 0
                assets.forEachIndexed { i, a ->
                    uploadStatus = "Exporting ${i + 1} of ${assets.size}…"
                    try {
                        graph.media.exportTo(tree, a, compatible)
                        done++
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Throwable) {
                        failed++
                        if (failed == 1) toast("${a.filename}: ${friendly(e)}")
                    }
                }
                toast(if (failed == 0) "Exported $done items" else "Exported $done items · $failed couldn't be exported")
            } finally {
                uploadStatus = null
            }
        }
    }

    /** Every item of a list (loading the pages it hasn't fetched yet). */
    private suspend fun loadAll(list: MediaList): List<Asset> {
        val out = ArrayList<Asset>()
        var waited = 0
        while (list.count < 0 && waited < 300) { delay(100); waited++ }
        for (i in 0 until list.count.coerceAtLeast(0)) {
            var a = list[i]
            var tries = 0
            while (a == null && tries < 200) {
                list.ensure(i); delay(50); tries++; a = list[i]
            }
            if (a != null) out += a
        }
        return out
    }

    fun upload(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            var ok = 0
            uris.forEachIndexed { i, uri ->
                uploadStatus = if (uris.size == 1) "Uploading…" else "Uploading ${i + 1} of ${uris.size}…"
                try {
                    val (file, name, modified) = graph.media.stageForUpload(uri)
                    try {
                        graph.photos.upload(file, name, modified)
                        ok++
                    } finally {
                        file.delete()
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Throwable) {
                    toast(friendly(e))
                }
            }
            afterUpload(ok)
        }
    }

    private suspend fun afterUpload(ok: Int) {
        uploadStatus = if (ok > 0) "Uploaded $ok — iCloud is processing…" else null
        if (ok > 0) {
            delay(8000)
            listFor(AlbumSpec.LIBRARY)?.refresh()
            listFor(AlbumSpec.RECENTLY_SAVED)?.refresh()
            delay(1500)
            uploadStatus = null
        }
    }

    /** Render an edit and upload it as a new photo next to the original (iPhone "Save as copy"). */
    // ---------- Fetching ahead, so the next photo, video or GIF opens at once ----------

    /** How much of a video to fetch ahead: its start (≈ the first seconds) and its end (where iPhone files keep their index). */
    private val VIDEO_HEAD = 3L * 1024 * 1024
    private val VIDEO_TAIL = 512L * 1024
    private val GIF_MAX = 25L * 1024 * 1024

    /**
     * Fetches the items either side of [index] (next first, then previous, then the one after
     * next): the sharp screen-size picture, and the start of a video, a whole GIF or a Live Photo's
     * motion, into the caches. Cancelled (keeping what it got) as soon as you move on.
     */
    suspend fun prefetchAround(list: MediaList, index: Int) {
        if (offlineMode) return
        for (i in listOf(index + 1, index - 1, index + 2)) {
            if (i < 0 || i >= list.count) continue
            val a = list[i] ?: continue
            prefetch(a)
        }
    }

    /** Android's Data Saver is on and this is a metered connection: fetch only pictures ahead, not videos or GIFs. */
    private fun dataSaverOn(): Boolean {
        val cm = getApplication<Application>().getSystemService(android.net.ConnectivityManager::class.java) ?: return false
        return cm.isActiveNetworkMetered && cm.restrictBackgroundStatus == android.net.ConnectivityManager.RESTRICT_BACKGROUND_STATUS_ENABLED
    }

    suspend fun prefetch(a: Asset) {
        // On this device: it opens straight from the file, nothing to fetch ahead.
        if (a.isOnDevice) return
        val app = getApplication<Application>()
        val media = !dataSaverOn()
        suspend fun image(v: Version?, small: Boolean) {
            if (v == null) return
            val r = coil3.request.ImageRequest.Builder(app)
                .data(model(v))
                .memoryCacheKey(v.checksum)
                .diskCacheKey(v.checksum)
                .let { if (small) it.size(512).memoryCachePolicy(coil3.request.CachePolicy.DISABLED) else it }
                .build()
            runCatching { imageLoader.execute(r) }
        }
        when {
            a.isGif -> {
                image(a.medium ?: a.thumbnail, small = false)
                val v = a.original ?: return
                if (media && v.size in 1..GIF_MAX) mediaCache.prefetch(mediaUri(v), v.checksum)
            }
            a.isVideo -> {
                image(a.stillFor(a.playbackVideo), small = false)
                val v = a.offlineVideo?.takeIf { mediaUri(it).scheme == "file" } ?: a.playbackVideo ?: return
                if (!media) return
                val uri = mediaUri(v)
                mediaCache.prefetch(uri, v.checksum, 0, if (v.size > 0) minOf(VIDEO_HEAD, v.size) else VIDEO_HEAD)
                if (v.size > VIDEO_HEAD + VIDEO_TAIL) mediaCache.prefetch(uri, v.checksum, v.size - VIDEO_TAIL, VIDEO_TAIL)
            }
            else -> {
                // The quick sharp picture first, then the full-size original (to disk; it's decoded when shown).
                val full = a.displayImage
                if (a.medium != null && a.medium.checksum != full?.checksum) image(a.medium, small = false)
                image(full, small = true)
                val motion = a.liveVideo
                if (media && motion != null && settings.livePhotoAutoplay && motion.size in 1..GIF_MAX) mediaCache.prefetch(mediaUri(motion), motion.checksum)
            }
        }
    }

    // ---------------- lifting subjects ----------------

    /** The subject lifted from a photo: the cut-out, and where it sits in the photo (fractions). */
    class Lifted(val assetId: String, val filename: String, val image: Bitmap, val box: android.graphics.RectF) {
        /** The cut-out as a PNG, written once it's lifted (for dragging it into another app). */
        @Volatile var file: File? = null
    }

    val subjects get() = graph.subjects

    // ---------------- Spatial Scene ----------------

    val spatialReady get() = graph.spatial.ready
    val spatialDownloadSize get() = graph.spatial.pack.downloadSize

    /**
     * A photo ready to show as a Spatial Scene: the picture and how near each part is (worked out
     * on this device; kept in memory only, and not even that for Hidden or Recently Deleted photos).
     */
    suspend fun spatialScene(asset: Asset, private: Boolean): SpatialShown? {
        if (!graph.spatial.ready || asset.isVideo || asset.isGif) return null
        return runCatching {
            val bmp = loadForLift(asset) ?: return@runCatching null
            val depth = graph.spatial.depth(asset.id, bmp, remember = !private) ?: return@runCatching null
            SpatialShown(asset.id, bmp, depth)
        }.onFailure { if (it is CancellationException) throw it; android.util.Log.w("SPATIAL", "couldn't: ${it.javaClass.simpleName}") }
            .getOrNull()
    }
    /** Asking (once) whether to download the subject-lifting model. */
    var liftAsk by mutableStateOf(false)
    val subjectLiftReady get() = graph.subjects.ready

    private suspend fun loadForLift(asset: Asset): Bitmap? {
        val image = asset.displayImage ?: return null
        val app = getApplication<Application>()
        val result = runCatching {
            imageLoader.execute(
                coil3.request.ImageRequest.Builder(app).data(model(image)).diskCacheKey(image.checksum)
                    .size(2048).allowHardware(false).build()
            )
        }.getOrNull()
        val bmp = (result as? coil3.request.SuccessResult)?.image?.toBitmap() ?: return null
        return if (bmp.config == Bitmap.Config.HARDWARE) bmp.copy(Bitmap.Config.ARGB_8888, false) else bmp
    }

    /** QR codes found in photos you've looked at ("" = none), in memory only. */
    private val qrCodes = object : LinkedHashMap<String, String>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, String>?) = size > 40
    }

    /** The QR code in [asset], read on this device (null if there isn't one). Never Hidden / Deleted. */
    suspend fun qrIn(asset: Asset): String? {
        if (asset.isVideo || asset.isGif || asset.isHidden || asset.isDeleted) return null
        synchronized(qrCodes) { qrCodes[asset.id] }?.let { return it.ifEmpty { null } }
        val bmp = loadForLift(asset) ?: return null
        val text = withContext(Dispatchers.Default) { runCatching { io.github.drtron1c.cloudphotos.ai.QrReader.read(bmp) }.getOrNull() }
        synchronized(qrCodes) { qrCodes[asset.id] = text.orEmpty() }
        return text
    }

    /** Looks for the subject while you look at the photo, so touch and hold lifts it at once (never Hidden / Deleted). */
    fun prepareSubject(asset: Asset) {
        if (!graph.subjects.ready || asset.isVideo || asset.isGif || asset.isHidden || asset.isDeleted) return
        if (graph.subjects.cached(asset.id) != null) return
        viewModelScope.launch {
            val bmp = loadForLift(asset) ?: return@launch
            runCatching { graph.subjects.find(asset.id, bmp, remember = true) }
        }
    }

    /**
     * Touch and hold at [at] (fractions of the photo): the subject there, lifted — all on this
     * device. [done] gets null if there's no subject there. The first time, asks about the
     * download instead (and [done] isn't called).
     */
    fun liftSubject(asset: Asset, at: androidx.compose.ui.geometry.Offset?, private: Boolean, done: (Lifted?) -> Unit) {
        if (at == null || asset.isVideo || asset.isGif) { done(null); return }
        if (!graph.subjects.ready) {
            if (!settings.subjectLiftAsked && !offlineMode && graph.subjects.pack.state.value !is ModelState.Downloading) {
                settings.subjectLiftAsked = true
                liftAsk = true
                return
            }
            done(null); return
        }
        viewModelScope.launch {
            // Usually it's found ahead of time; if it's still being worked out, say so after a moment.
            val note = "Finding the subject…"
            val slow = launch { delay(450); if (busy == null) busy = note }
            val lifted = runCatching {
                val bmp = loadForLift(asset) ?: return@runCatching null
                val mask = graph.subjects.find(asset.id, bmp, remember = !private) ?: return@runCatching null
                val one = withContext(Dispatchers.Default) { mask.pick(at.x, at.y) } ?: return@runCatching null
                val cut = withContext(Dispatchers.Default) { io.github.drtron1c.cloudphotos.ai.SubjectLift.cutOut(bmp, one) } ?: return@runCatching null
                Lifted(asset.id, asset.filename, cut.first, cut.second).also { l ->
                    // Ready for a drag into another app straight away.
                    launch(Dispatchers.IO) { runCatching { l.file = liftFile(l) } }
                }
            }.onFailure { if (it is CancellationException) throw it; android.util.Log.w("LIFT", "couldn't lift: ${it.javaClass.simpleName}") }
                .getOrNull()
            slow.cancel()
            if (busy == note) busy = null
            done(lifted)
        }
    }

    /** Touch and hold the subject of a paused video's frame: lifted, on this device (nothing kept). */
    fun liftFromFrame(asset: Asset, frame: Bitmap, at: androidx.compose.ui.geometry.Offset, done: (Lifted?) -> Unit) {
        if (!graph.subjects.ready) { done(null); return }
        viewModelScope.launch {
            val lifted = runCatching {
                val mask = graph.subjects.find("frame:" + asset.id + ":" + System.nanoTime(), frame, remember = false) ?: return@runCatching null
                val one = withContext(Dispatchers.Default) { mask.pick(at.x, at.y) } ?: return@runCatching null
                val cut = withContext(Dispatchers.Default) { io.github.drtron1c.cloudphotos.ai.SubjectLift.cutOut(frame, one) } ?: return@runCatching null
                Lifted(asset.id, asset.filename, cut.first, cut.second).also { l -> launch(Dispatchers.IO) { runCatching { l.file = liftFile(l) } } }
            }.onFailure { if (it is CancellationException) throw it }.getOrNull()
            done(lifted)
        }
    }

    /** Live Text in a paused video's frame: read on this device, never kept. */
    fun readFrameText(frame: Bitmap, onResult: (io.github.drtron1c.cloudphotos.ai.TextLayout?) -> Unit) {
        viewModelScope.launch {
            vision.load()
            if (!vision.textPack.present()) {
                if (offlineMode) { onResult(null); return@launch }
                busy = "Getting the text reader (${megabytes(vision.textPack.downloadSize)}, once)…"
                val ok = vision.textPack.download(http)
                busy = null
                if (!ok) { toast("Couldn't download the text reader"); onResult(null); return@launch }
            }
            val layout = runCatching {
                val bytes = withContext(Dispatchers.Default) {
                    java.io.ByteArrayOutputStream().also { frame.compress(Bitmap.CompressFormat.JPEG, 95, it) }.toByteArray()
                }
                withContext(Dispatchers.Default) { vision.readLayout("frame", bytes, remember = false) }
            }.onFailure { if (it is CancellationException) throw it }.getOrNull()
            onResult(layout)
        }
    }

    /** The editor's Clean Up / Extend / Reframe model (on this device). */
    val photoTools get() = graph.photoTools

    /** Where the subject is in [bitmap] (for Portrait, Reframe and tapping in Clean Up); nothing kept. */
    suspend fun subjectMaskFor(bitmap: Bitmap): io.github.drtron1c.cloudphotos.ai.SubjectMask? =
        if (!graph.subjects.ready) null else runCatching { graph.subjects.find("edit:" + System.nanoTime(), bitmap, remember = false) }.getOrNull()

    /** Downloads the editor's [kind] model ("tools" = Clean Up, "subject" = subjects), once. */
    fun downloadEditModel(kind: String, done: (Boolean) -> Unit) {
        viewModelScope.launch {
            val pack = when (kind) {
                "tools" -> graph.photoTools.pack
                "depth" -> graph.spatial.pack
                else -> graph.subjects.pack
            }
            if (kind == "subject") settings.subjectLiftAsked = true
            busy = "Downloading (${megabytes(pack.downloadSize)}, once)…"
            val ok = pack.download(http)
            busy = null
            if (!ok) toast("Couldn't download the model")
            done(ok)
        }
    }

    /** Get (or remove) the subject-lifting model. */
    fun setSubjectLift(on: Boolean) {
        settings.subjectLiftAsked = true
        if (!on) { graph.subjects.delete(); return }
        if (graph.subjects.ready) return
        viewModelScope.launch {
            val ok = graph.subjects.pack.download(http)
            toast(if (ok) "Ready — touch and hold a photo's subject to lift it" else "Couldn't download the model")
        }
    }

    private fun liftFile(l: Lifted): File {
        val app = getApplication<Application>()
        val dir = File(app.cacheDir, "lift").apply { mkdirs(); listFiles()?.forEach { it.delete() } }
        return File(dir, l.filename.substringBeforeLast('.') + "_subject.png").also { f ->
            f.outputStream().use { l.image.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }

    /** Drag the lifted subject into another app (side by side, or a floating window), as on iPad. */
    fun startDragSubject(view: android.view.View, l: Lifted): Boolean {
        val app = getApplication<Application>()
        val f = l.file?.takeIf { it.exists() } ?: runCatching { liftFile(l) }.getOrNull()?.also { l.file = it } ?: return false
        val uri = androidx.core.content.FileProvider.getUriForFile(app, app.packageName + ".files", f)
        val clip = android.content.ClipData(
            android.content.ClipDescription(f.name, arrayOf("image/png")),
            android.content.ClipData.Item(uri),
        )
        val flags = android.view.View.DRAG_FLAG_GLOBAL or android.view.View.DRAG_FLAG_GLOBAL_URI_READ
        return view.startDragAndDrop(clip, ThumbShadow(view, l.image), DRAG_FROM_HERE, flags)
    }

    fun copyLifted(l: Lifted) {
        val app = getApplication<Application>()
        viewModelScope.launch {
            val file = withContext(Dispatchers.IO) { liftFile(l) }
            val uri = androidx.core.content.FileProvider.getUriForFile(app, app.packageName + ".files", file)
            app.getSystemService(android.content.ClipboardManager::class.java)
                ?.setPrimaryClip(android.content.ClipData.newUri(app.contentResolver, "Subject", uri))
            toast("Copied")
        }
    }

    fun shareLifted(l: Lifted, start: (android.content.Intent) -> Unit) {
        val app = getApplication<Application>()
        viewModelScope.launch {
            val file = withContext(Dispatchers.IO) { liftFile(l) }
            val uri = androidx.core.content.FileProvider.getUriForFile(app, app.packageName + ".files", file)
            val send = android.content.Intent(android.content.Intent.ACTION_SEND).setType("image/png")
                .putExtra(android.content.Intent.EXTRA_STREAM, uri)
                .addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
            expectingExternal = true
            start(android.content.Intent.createChooser(send, null))
        }
    }

    /** Stickers: the sheet (null = closed; "" = just looking; a name = that one picked). */
    var stickersOpen by mutableStateOf<String?>(null)

    /** Add Sticker: the lifted subject kept as a sticker on this device (never from Hidden photos). */
    fun addSticker(l: Lifted) {
        viewModelScope.launch {
            val name = withContext(Dispatchers.Default) { runCatching { Stickers.add(l.image) }.getOrNull() }
            if (name == null) { toast("Couldn't make the sticker"); return@launch }
            stickersOpen = name
        }
    }

    fun shareSticker(name: String, start: (Intent) -> Unit) {
        val app = getApplication<Application>()
        viewModelScope.launch {
            val f = withContext(Dispatchers.Default) { Stickers.exportFile(app, name) } ?: return@launch
            val uri = androidx.core.content.FileProvider.getUriForFile(app, app.packageName + ".files", f)
            expectingExternal = true
            start(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("image/png").putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), null))
        }
    }

    fun copySticker(name: String) {
        val app = getApplication<Application>()
        viewModelScope.launch {
            val f = withContext(Dispatchers.Default) { Stickers.exportFile(app, name) } ?: return@launch
            val uri = androidx.core.content.FileProvider.getUriForFile(app, app.packageName + ".files", f)
            app.getSystemService(android.content.ClipboardManager::class.java)?.setPrimaryClip(android.content.ClipData.newUri(app.contentResolver, "Sticker", uri))
            toast("Copied")
        }
    }

    fun saveLifted(l: Lifted) {
        val app = getApplication<Application>()
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    LocalCopies.saveBitmapToGallery(app, l.image, l.filename.substringBeforeLast('.') + "_subject.png", System.currentTimeMillis(), png = true)
                }
                toast("Saved to Gallery › Cloud Photos")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                toast(friendly(e))
            }
        }
    }

    /** The photo at up to 4096 px, as a plain (software) bitmap the editor can work on. */
    suspend fun loadForEdit(asset: Asset): Bitmap? {
        val image = asset.displayImage ?: return null
        val app = getApplication<Application>()
        val result = runCatching {
            imageLoader.execute(
                coil3.request.ImageRequest.Builder(app)
                    .data(model(image))
                    .diskCacheKey(image.checksum)
                    .size(4096)
                    .allowHardware(false)
                    .build()
            )
        }.getOrNull()
        val bmp = (result as? coil3.request.SuccessResult)?.image?.toBitmap() ?: return null
        return if (bmp.config == Bitmap.Config.HARDWARE) bmp.copy(Bitmap.Config.ARGB_8888, false) else bmp
    }

    /** Copy Edits / Paste Edits: the look (filter and Adjust values), kept until something else is copied. */
    var copiedEdits by mutableStateOf(EditRecipe.decode(settings.copiedEdits))
        private set

    fun copyEdits(r: EditRecipe) {
        copiedEdits = r
        settings.copiedEdits = r.encode()
        toast("Edits copied")
    }

    /**
     * The look of each edited copy saved from here, so Copy Edits works on it in the viewer later
     * (iCloud doesn't keep an edit recipe this app could read). Newest 200, on this device only.
     */
    private fun recipeKey(filename: String, date: Long) = filename.lowercase() + "|" + date

    private fun rememberRecipe(filename: String, date: Long, r: EditRecipe) {
        if (r.isOriginal) return
        val o = runCatching { org.json.JSONObject(settings.editRecipes) }.getOrNull() ?: org.json.JSONObject()
        val k = recipeKey(filename, date)
        o.remove(k)
        o.put(k, r.encode())
        while (o.length() > 200) o.remove(o.keys().next())
        settings.editRecipes = o.toString()
    }

    /** The look of [a], if it's an edited copy saved from this app. */
    fun recipeOf(a: Asset): EditRecipe? {
        if (settings.editRecipes.isBlank()) return null
        val o = runCatching { org.json.JSONObject(settings.editRecipes) }.getOrNull() ?: return null
        return EditRecipe.decode(o.optString(recipeKey(a.filename, a.date)))
    }

    /** Paste Edits on photos (each saved as a new photo, like every edit here). */
    fun pasteEdits(assets: List<Asset>) {
        val r = copiedEdits ?: return
        // Never on Hidden ones: the edited copy would turn up in the library.
        if (assets.any { it.isHidden }) toast(HIDDEN_STAYS)
        val photos = assets.filter { !it.isVideo && !it.isHidden && it.displayImage != null }
        if (photos.isEmpty()) { if (assets.none { it.isHidden }) toast("Edits can only be pasted on photos"); return }
        viewModelScope.launch {
            var ok = 0
            try {
                for ((i, a) in photos.withIndex()) {
                    busy = if (photos.size == 1) "Pasting edits…" else "Pasting edits… ${i + 1} of ${photos.size}"
                    val bmp = loadForEdit(a) ?: continue
                    val file = withContext(Dispatchers.Default) {
                        EditRender.render(getApplication<Application>().cacheDir, a, bmp, EditGeometry(), floatArrayOf(0f, 0f, 1f, 1f), r, emptyList())
                    }
                    try {
                        val name = "${a.filename.substringBeforeLast('.')}_edit.JPG"
                        graph.photos.upload(file, name, a.date)
                        rememberRecipe(name, a.date, r)
                        ok++
                    } finally {
                        file.delete()
                    }
                }
                busy = null
                toast(if (ok == 1) "Saved as a new photo — it'll appear in your library shortly" else "Saved $ok new photos — they'll appear in your library shortly")
                if (ok > 0) afterUpload(ok)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                busy = null
                handleError(e)
            }
        }
    }

    private val HIDDEN_STAYS = "Hidden photos stay in Hidden — no copies are made of them"

    fun saveEdit(
        asset: Asset,
        bitmap: Bitmap,
        geometry: EditGeometry,
        crop: FloatArray,
        recipe: EditRecipe,
        strokes: List<MarkStroke>,
        aiNote: String? = null,
        done: () -> Unit,
    ) {
        if (asset.isHidden) { toast(HIDDEN_STAYS); return }
        viewModelScope.launch {
            busy = "Saving copy…"
            try {
                val file = withContext(Dispatchers.Default) {
                    EditRender.render(getApplication<Application>().cacheDir, asset, bitmap, geometry, crop, recipe, strokes, aiNote)
                }
                val base = asset.filename.substringBeforeLast('.')
                try {
                    graph.photos.upload(file, "${base}_edit.JPG", asset.date)
                    rememberRecipe("${base}_edit.JPG", asset.date, recipe)
                } finally {
                    file.delete()
                }
                busy = null
                done()
                toast("Saved as a new photo — it'll appear in your library shortly")
                afterUpload(1)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                busy = null
                handleError(e)
            }
        }
    }

    // ---------------- settings ----------------

    fun changeGridLevel(level: Int) {
        settings.gridLevel = level
    }

    fun changeLockApp(on: Boolean) {
        settings.lockApp = on
    }

    fun changeLockPrivateAlbums(on: Boolean) {
        settings.lockPrivateAlbums = on
    }

    fun forgetPassword() {
        graph.auth.rememberPassword(null)
        rememberPassword = false
    }

    fun setDns(provider: String) {
        settings.dnsProvider = provider
        // Closing pooled TLS connections touches the network: not on the main thread.
        viewModelScope.launch(Dispatchers.IO) { graph.http.connectionPool.evictAll() }
    }

    fun setAutoUpload(on: Boolean, fromNow: Boolean = true) {
        if (on) {
            prefs.edit()
                .putLong(Keys.AUTO_UPLOAD_SINCE, if (fromNow) System.currentTimeMillis() / 1000 else 0L)
                .putLong(Keys.SYNC_TREES_SINCE, if (fromNow) System.currentTimeMillis() else 0L)
                .putString(Keys.AUTO_UPLOAD_STATUS, "Waiting to run…")
                .apply()
        }
        settings.autoUpload = on
        AutoUploadWorker.schedule(getApplication(), on, settings.autoUploadWifiOnly)
    }

    fun setAutoUploadWifiOnly(on: Boolean) {
        settings.autoUploadWifiOnly = on
        AutoUploadWorker.schedule(getApplication(), settings.autoUpload, on)
        if (uploadRightAway) AutoUploadWorker.scheduleInstant(getApplication(), on)
    }

    fun autoUploadStatus(): String = prefs.getString(Keys.AUTO_UPLOAD_STATUS, "") ?: ""

    /** Upload Right Away is on (until the end of today, as iOS 27's Sync Immediately). */
    var uploadRightAway by mutableStateOf(prefs.getLong(Keys.UPLOAD_NOW_UNTIL, 0L) > System.currentTimeMillis())
        private set

    fun changeUploadRightAway(on: Boolean) {
        val app = getApplication<Application>()
        if (on) {
            val midnight = java.time.LocalDate.now(zoneId).plusDays(1).atStartOfDay(zoneId).toInstant().toEpochMilli()
            prefs.edit().putLong(Keys.UPLOAD_NOW_UNTIL, midnight).apply()
            AutoUploadWorker.scheduleInstant(app, settings.autoUploadWifiOnly)
            AutoUploadWorker.schedule(app, settings.autoUpload, settings.autoUploadWifiOnly)
        } else {
            prefs.edit().remove(Keys.UPLOAD_NOW_UNTIL).apply()
            AutoUploadWorker.cancelInstant(app)
        }
        uploadRightAway = on
    }

    fun setWidgetMode(mode: String) {
        settings.widgetMode = mode
        WidgetWorker.refreshNow(getApplication())
    }

    /** The widget shows one of your albums. */
    fun setWidgetAlbum(album: UserAlbum) {
        prefs.edit().putString("widget_album", album.recordName).putString("widget_album_title", album.title).apply()
        widgetTick++
        setWidgetMode("album")
    }

    /** The widget shows a person (their photos are noted, encrypted, for the widget). */
    fun setWidgetPerson(pp: io.github.drtron1c.cloudphotos.ai.PersonPhotos) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                io.github.drtron1c.cloudphotos.work.WidgetFeed.writePerson(getApplication<Application>().filesDir, pp.person.name, pp.assetIds)
            }
            prefs.edit().putString("widget_person_name", pp.person.name).apply()
            widgetTick++
            setWidgetMode("person")
        }
    }

    /** Bumped when the widget's album or person changes (so Settings shows the new one). */
    private var widgetTick by mutableIntStateOf(0)
    val widgetAlbumRecord: String get() = widgetTick.let { prefs.getString("widget_album", "") ?: "" }

    /** The album or person the widget shows. */
    val widgetSourceName: String get() = when (widgetTick.let { settings.widgetMode }) {
        "album" -> prefs.getString("widget_album_title", "") ?: ""
        "person" -> prefs.getString("widget_person_name", "") ?: ""
        else -> ""
    }

    fun setLauncherName(alias: String) {
        settings.launcherName = alias
        val ctx = getApplication<Application>()
        if (settings.hideOriginalIcon && CustomLauncher.isInstalled(ctx)) {
            toast("Saved — the original icon is hidden while your own app is installed")
        } else {
            AppIdentity.showWanted(ctx, settings)
            toast("The new name shows on your home screen after you leave the app")
        }
    }

    // ---------------- your own app name & icon ----------------

    fun refreshCompanion() {
        val ctx = getApplication<Application>()
        companionLabel = if (CustomLauncher.isInstalled(ctx)) CustomLauncher.installedLabel(ctx) ?: "" else null
    }

    fun useAsAppIcon(asset: Asset) {
        val v = asset.medium ?: asset.thumbnail ?: return
        iconSource = model(v)
        open(Route.AppIdentity)
    }

    /** Builds your companion app with this name and picture and asks Android to install it. */
    fun installCompanion(name: String, icon: Bitmap) {
        val ctx = getApplication<Application>()
        val clean = LauncherApk.cleanName(name)
        if (clean.isEmpty()) {
            toast("Type a name first"); return
        }
        if (!CustomLauncher.canInstall(ctx)) {
            pendingCompanion = clean to icon
            needsInstallPermission = true
            return
        }
        pendingCompanion = null
        viewModelScope.launch {
            busy = "Making “$clean”…"
            try {
                val apk = withContext(Dispatchers.IO) {
                    if (!CustomLauncher.canUpdateInstalled(ctx)) null
                    else CustomLauncher.make(ctx, clean, CustomLauncher.saveIcon(ctx, icon))
                }
                if (apk == null) {
                    companionConflict = true
                } else {
                    settings.customName = clean
                    identityVersion++
                    expectingExternal = true
                    withContext(Dispatchers.IO) { CustomLauncher.install(ctx, apk) }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                toast("Couldn't make your app: ${e.message ?: e.javaClass.simpleName}")
            } finally {
                busy = null
            }
        }
    }

    /** Saves the name / picture for inside the app (lock screen, Recents) without installing. */
    fun saveIdentity(name: String, icon: Bitmap?) {
        val ctx = getApplication<Application>()
        settings.customName = LauncherApk.cleanName(name)
        viewModelScope.launch {
            if (icon != null) withContext(Dispatchers.IO) { CustomLauncher.saveIcon(ctx, icon) }
            identityVersion++
        }
    }

    fun allowInstallsIntent(): Intent {
        expectingExternal = true
        return CustomLauncher.allowInstallsIntent(getApplication()).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    /** Uninstall prompt for the companion app; the original icon comes back first. */
    fun removeCompanionIntent(): Intent {
        AppIdentity.showOriginalNow(getApplication(), settings)
        expectingExternal = true
        return CustomLauncher.uninstallIntent().addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    fun setHideOriginal(on: Boolean) {
        settings.hideOriginalIcon = on
        // Showing happens now; hiding when you leave the app.
        AppIdentity.showWanted(getApplication(), settings)
    }

    fun pinIdentityShortcut(name: String, icon: Bitmap) {
        val clean = LauncherApk.cleanName(name).ifEmpty { "Cloud Photos" }
        val ok = AppIdentity.pinShortcut(getApplication(), clean, icon)
        if (!ok) toast("Your home screen doesn't allow adding shortcuts — try “Add as App” instead")
        else toast("If nothing appears, allow “Home screen shortcuts” for Cloud Photos in Android settings")
    }

    fun pinShortcut(name: String, color: Int) {
        val ok = AppIdentity.pinShortcut(getApplication(), name, color)
        if (!ok) toast("Your launcher doesn't allow adding shortcuts")
    }

    /** Space the temporary video cache uses now (read off the main thread). */
    suspend fun mediaCacheBytes(): Long = withContext(Dispatchers.IO) { graph.mediaCache.used() }

    fun clearMediaCache(done: () -> Unit = {}) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { graph.mediaCache.clear() }
            toast("Cached videos cleared from this device")
            done()
        }
    }

    fun clearMediaCacheQuietly() {
        val c = graph.mediaCache
        Thread { runCatching { c.clear() } }.start()
    }

    /** A cache setting changed: apply it now (size limit, how long things are kept, off). */
    fun applyMediaCache() {
        viewModelScope.launch(Dispatchers.IO) { runCatching { graph.mediaCache.trim() } }
    }

    fun clearImageCache() {
        imageLoader.memoryCache?.clear()
        imageLoader.diskCache?.clear()
        toast("Cached photos cleared from this device")
    }

    fun unlock() {
        locked = false
    }

    fun onResumed() {
        expectingExternal = false
        checkDeviceAccess()
        if (deviceOnly) return
        val ctx = getApplication<Application>()
        CustomLauncher.reconcile(ctx, appOpen = true)
        refreshCompanion()
        // Came back from allowing installs: carry on with the companion app.
        val pending = pendingCompanion
        if (pending != null && CustomLauncher.canInstall(ctx)) {
            needsInstallPermission = false
            installCompanion(pending.first, pending.second)
        }
    }

    /** Back in the app after a while: pick up photos taken on the iPhone meanwhile. */
    fun onForeground() {
        if (deviceOnly) return
        vpn.onAppOpened()
        updates.onAppForeground()
        updates.checkOnForeground()
        refreshOffline()
        if (phase != Phase.Ready || offlineMode) return
        val now = System.currentTimeMillis()
        if (now - lastForegroundCheck < 3 * 60 * 1000L) return
        lastForegroundCheck = now
        lists.values.forEach { it.checkForChanges() }
    }

    /** Leaving the app (not just for a picker / installer): apply launcher icon changes now. */
    fun applyLauncherChanges() {
        if (!expectingExternal && !deviceOnly) AppIdentity.applyAll(getApplication(), settings)
    }

    /** Leaving the app: "Disconnect when you leave" (not when just opening a picker, share sheet or installer). */
    fun onLeftApp() {
        if (!expectingExternal && !deviceOnly && !updates.isHandingOff()) vpn.onAppLeft()
    }

    /** Settings › Proton VPN › "Only use the internet through the VPN" made start-up wait: switch it off and go. */
    fun continueWithoutRequiringVpn() {
        settings.vpnRequire = false
        retryStartup()
    }

    // ---------------- updates / what's new ----------------

    private fun loadWhatsNew() {
        val app = getApplication<Application>()
        if (settings.lastSeenChangelog == 0 && graph.authState.appleId.isBlank()) {
            // Fresh install: nothing is "new" yet.
            settings.lastSeenChangelog = BuildConfig.VERSION_CODE
            return
        }
        whatsNew = Changelog.unseen(loadChangelog(app), settings.lastSeenChangelog, BuildConfig.VERSION_CODE)
    }

    fun dismissWhatsNew() {
        settings.lastSeenChangelog = BuildConfig.VERSION_CODE
        whatsNew = emptyList()
    }

    // ---------------- On This Device ----------------

    /** The list On This Device's Library shows (everything in the folders it shows; folders are in its Collections). */
    fun deviceSpec(): AlbumSpec = AlbumSpec.DEVICE

    fun deviceFolderSpec(f: io.github.drtron1c.cloudphotos.photos.DeviceFolder) = AlbumSpec.deviceFolder(f.key, f.name)

    /** One of the device's collections ("all" = Recents, "favourites", a media type or a utility). */
    fun deviceKindSpec(kind: String): AlbumSpec = when (kind) {
        "all" -> AlbumSpec.deviceKind("all", "Recents", "recents")
        "favourites" -> AlbumSpec.deviceKind("favourites", "Favourites", "favorite")
        else -> AlbumSpec.deviceKind(kind, io.github.drtron1c.cloudphotos.photos.DeviceKinds.title(kind), io.github.drtron1c.cloudphotos.photos.DeviceKinds.icon(kind))
    }

    fun deviceDaySpec(day: java.time.LocalDate): AlbumSpec = AlbumSpec.deviceDay(day.toString(), dayTitle(day))

    fun openDeviceCollections() {
        if (deviceOnly) { stack.clear(); deviceWindowTab = Tab.Albums } else open(Route.DeviceCollections)
    }

    fun setDeviceFilter(filter: String) {
        if (settings.deviceFilter == filter) return
        settings.deviceFilter = filter
        refreshDevice(rescan = false)
    }

    /** Sort By: "captured" (Date Captured) or "added" (Recently Added). */
    fun setDeviceSort(sort: String) {
        if (settings.deviceSort == sort) return
        settings.deviceSort = sort
        refreshDevice(rescan = false)
    }

    /** View Options › Screenshots. */
    fun setDeviceScreenshots(on: Boolean) {
        if (settings.deviceScreenshots == on) return
        settings.deviceScreenshots = on
        refreshDevice(rescan = false)
    }

    /** The items for a device list: read from the device (once for all its lists), then picked and ordered. */
    private suspend fun deviceItems(spec: AlbumSpec, newestTop: Boolean): List<Asset> {
        val app = getApplication<Application>()
        val items = if (spec.isDeviceBin) {
            withContext(Dispatchers.IO) { io.github.drtron1c.cloudphotos.photos.DeviceMedia.scanMediaStore(app, trash = true) }.map { it.asset }
        } else {
            val all = scanDevice()
            val folder = spec.filterJson
            val kind = spec.deviceKind
            val day = spec.deviceDay
            // The Library has its own Filter and View Options; collections and folders show everything in them.
            val library = spec.key == AlbumSpec.DEVICE_KEY
            val filter = if (library) settings.deviceFilter else "all"
            val shots = !library || settings.deviceScreenshots || filter == "screenshots"
            val sources = deviceSources
            val inCloud = deviceUploaded
            val now = System.currentTimeMillis()
            val zone = zoneId
            withContext(Dispatchers.Default) {
                val S = io.github.drtron1c.cloudphotos.photos.DeviceSummary
                all.asSequence()
                    .filter { if (folder == null) sources.includes(it.folder) else it.folder == folder }
                    .filter { kind == null || S.matches(kind, it, it.asset.id in inCloud, now) }
                    .filter { day == null || (it.asset.date > 0 && S.dayOf(it.asset.date, zone).toString() == day) }
                    .filter {
                        val a = it.asset
                        val shot = S.isScreenshot(it)
                        (shots || !shot) && io.github.drtron1c.cloudphotos.photos.DeviceFilter.keep(filter, a.isVideo, a.isFavorite, shot, a.id in inCloud)
                    }
                    .map { it.asset }
                    .toList()
            }
        }
        // Newest first (Recently Added: newest to arrive first), then the way the grid wants them
        // (newest at the bottom unless Newest at Top).
        val byAdded = spec.deviceKind == "recent" || (spec.key == AlbumSpec.DEVICE_KEY && settings.deviceSort == "added")
        val sorted = if (byAdded) items.sortedWith(compareByDescending<Asset> { it.addedDate }.thenByDescending { it.date }.thenByDescending { it.id })
        else items.sortedWith(compareByDescending<Asset> { it.date }.thenByDescending { it.id })
        return if (newestTop) sorted else sorted.asReversed().toList()
    }

    /** Everything on the device the sources include (read once, until the device changes). */
    private suspend fun scanDevice(): List<io.github.drtron1c.cloudphotos.photos.DeviceItem> = deviceScanLock.withLock {
        deviceScanCache?.let { return@withLock it }
        val app = getApplication<Application>()
        val sources = deviceSources
        val generation = deviceScanGeneration
        val result = withContext(Dispatchers.IO) {
            val ms = io.github.drtron1c.cloudphotos.photos.DeviceMedia.scanMediaStore(app)
            val names = HashMap<String, String>()
            val fromTrees = sources.trees.flatMap { t ->
                val tree = Uri.parse(t)
                names[t] = io.github.drtron1c.cloudphotos.photos.DeviceMedia.treeName(app, tree)
                if (io.github.drtron1c.cloudphotos.photos.DeviceMedia.canRead(app, tree)) io.github.drtron1c.cloudphotos.photos.DeviceMedia.scanTree(app, tree) else emptyList()
            }
            // A file in an added folder that Android's list already shows appears once.
            val shown = ms.asSequence().filter { sources.includes(it.folder) }.mapNotNull { it.storageKey }.toHashSet()
            val extra = fromTrees.filter { it.storageKey == null || it.storageKey !in shown }.distinctBy { it.asset.id }
            val all = ms + extra
            val fromCloud = ms.filter { io.github.drtron1c.cloudphotos.photos.DeviceFolders.isFromCloud(io.github.drtron1c.cloudphotos.photos.DeviceFolders.pathOf(it.folder)) }
                .map { it.asset.id }
            val uploaded = io.github.drtron1c.cloudphotos.photos.DeviceMedia.uploaded(app)
            val shownItems = all.filter { sources.includes(it.folder) }
            val inCloud = uploaded + fromCloud
            DeviceScan(
                items = all,
                shownFolders = io.github.drtron1c.cloudphotos.photos.DeviceMedia.folders(shownItems, names),
                allFolders = io.github.drtron1c.cloudphotos.photos.DeviceMedia.folders(ms, names),
                names = names,
                inCloud = inCloud,
                summary = io.github.drtron1c.cloudphotos.photos.DeviceSummary.of(shownItems, inCloud, zoneId, System.currentTimeMillis()),
            )
        }
        deviceFolders = result.shownFolders
        deviceAllFolders = result.allFolders
        deviceTreeNames = result.names
        deviceUploaded = result.inCloud
        deviceSummary = result.summary
        // Kept only if nothing changed on the device while it was being read.
        if (generation == deviceScanGeneration) deviceScanCache = result.items
        result.items
    }

    private class DeviceScan(
        val items: List<io.github.drtron1c.cloudphotos.photos.DeviceItem>,
        val shownFolders: List<io.github.drtron1c.cloudphotos.photos.DeviceFolder>,
        val allFolders: List<io.github.drtron1c.cloudphotos.photos.DeviceFolder>,
        val names: Map<String, String>,
        val inCloud: Set<String>,
        val summary: io.github.drtron1c.cloudphotos.photos.DeviceSummary,
    )

    /** Collections: makes sure the device has been read (its counts, covers and days come from that read). */
    fun loadDeviceSummary() {
        if (deviceAccess == io.github.drtron1c.cloudphotos.photos.DeviceMedia.Access.None) return
        viewModelScope.launch { runCatching { scanDevice() } }
    }

    /** Re-reads the device (when [rescan]) and reloads every device list that's open. */
    fun refreshDevice(rescan: Boolean = true) {
        if (rescan) forgetDeviceScan()
        if (stack.any { isDeviceFullScreen(it) }) { deviceStale = true; return }
        deviceStale = false
        lists.values.filter { it.spec.isDevice }.forEach { it.refresh() }
        // Nothing open yet (or only the folder menu): still read, so the folders are known.
        if (lists.values.none { it.spec.isDevice && !it.spec.isDeviceBin }) viewModelScope.launch { runCatching { scanDevice() } }
    }

    private fun isDeviceFullScreen(r: Route): Boolean {
        val key = when (r) {
            is Route.Viewer -> r.key
            is Route.Slideshow -> r.key
            is Route.Editor -> r.key
            is Route.Trim -> r.key
            else -> return false
        }
        return lists[key]?.spec?.isDevice == true
    }

    /** Follows changes on the device (new photos, deletions — from any app) and reloads after a moment. */
    fun watchDevice() {
        if (deviceWatching) return
        deviceWatching = true
        val app = getApplication<Application>()
        val observer = object : android.database.ContentObserver(android.os.Handler(android.os.Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                deviceChangeJob?.cancel()
                deviceChangeJob = viewModelScope.launch {
                    delay(1200)
                    refreshDevice()
                }
            }
        }
        runCatching { app.contentResolver.registerContentObserver(android.provider.MediaStore.AUTHORITY_URI, true, observer) }
        deviceObserver = observer
        // A photo of the device was open while it changed: catch up once it's closed.
        viewModelScope.launch {
            snapshotFlow { stack.any { isDeviceFullScreen(it) } }
                .distinctUntilChanged()
                .collect { open -> if (!open && deviceStale) refreshDevice(rescan = false) }
        }
    }

    override fun onCleared() {
        deviceObserver?.let { o -> runCatching { getApplication<Application>().contentResolver.unregisterContentObserver(o) } }
        deviceObserver = null
        super.onCleared()
    }

    /** Back from Android's permission question or settings: show what's now allowed. */
    fun checkDeviceAccess() {
        val now = io.github.drtron1c.cloudphotos.photos.DeviceMedia.access(getApplication())
        if (now != deviceAccess) {
            deviceAccess = now
            if (deviceWatching) refreshDevice()
        }
    }

    fun changeDeviceSources(next: io.github.drtron1c.cloudphotos.photos.DeviceSources) {
        deviceSources = next
        settings.deviceSources = next.encode()
        refreshDevice()
    }

    /** A folder picked with Android's folder picker: kept (its permission too) and shown. */
    fun addDeviceTree(tree: Uri) {
        val app = getApplication<Application>()
        val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        val ok = runCatching { app.contentResolver.takePersistableUriPermission(tree, flags) }.isSuccess ||
            runCatching { app.contentResolver.takePersistableUriPermission(tree, Intent.FLAG_GRANT_READ_URI_PERMISSION) }.isSuccess
        if (!ok) { toast("Couldn't keep access to that folder"); return }
        val s = deviceSources
        if (tree.toString() in s.trees) { toast("That folder is already added"); return }
        changeDeviceSources(s.copy(trees = s.trees + tree.toString()))
        toast("Folder added")
    }

    fun removeDeviceTree(tree: String) {
        val app = getApplication<Application>()
        runCatching {
            app.contentResolver.releasePersistableUriPermission(
                Uri.parse(tree), Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
            )
        }.onFailure {
            runCatching { app.contentResolver.releasePersistableUriPermission(Uri.parse(tree), Intent.FLAG_GRANT_READ_URI_PERMISSION) }
        }
        val s = deviceSources
        changeDeviceSources(s.copy(trees = s.trees - tree))
    }

    /** Folders: every one (on), or only the ones ticked (off — starting with all of today's ticked). */
    fun setDeviceAllFolders(on: Boolean) {
        val s = deviceSources
        if (on) changeDeviceSources(s.copy(allFolders = true))
        else changeDeviceSources(s.copy(allFolders = false, folders = s.folders.ifEmpty { deviceAllFolders.map { it.key }.toSet() }))
    }

    fun setDeviceFolderShown(key: String, shown: Boolean) {
        val s = deviceSources
        changeDeviceSources(s.copy(folders = if (shown) s.folders + key else s.folders - key))
    }

    /** Whether this device item is already in iCloud (uploaded from here, or saved from iCloud). */
    fun deviceInCloud(a: Asset) = a.id in deviceUploaded

    // ----- changes on the device -----

    private fun removeFromDeviceLists(ids: Set<String>) {
        lists.values.filter { it.spec.isDevice }.forEach { it.removeAll(ids) }
        forgetDeviceScan()
    }

    /** What was read from the device is out of date (a read still going isn't kept either). */
    private fun forgetDeviceScan() {
        deviceScanGeneration++
        deviceScanCache = null
    }

    /**
     * Delete: what's in Android's media list goes to its bin (kept 30 days; Android asks you to
     * confirm unless the app may manage media); files in added folders are deleted for good (ask first).
     */
    fun deviceDelete(assets: List<Asset>, done: () -> Unit = {}) {
        val app = getApplication<Application>()
        val ms = assets.filter { io.github.drtron1c.cloudphotos.photos.DeviceMedia.isMediaStore(it) }
        val docs = assets.filter { it.id.startsWith(io.github.drtron1c.cloudphotos.photos.DeviceMedia.DOC_PREFIX) }
        if (docs.isNotEmpty()) {
            viewModelScope.launch {
                val n = withContext(Dispatchers.IO) { io.github.drtron1c.cloudphotos.photos.DeviceMedia.deleteDocuments(app, docs) }
                removeFromDeviceLists(docs.map { it.id }.toSet())
                if (n < docs.size) toast("${docs.size - n} couldn't be deleted")
                if (ms.isEmpty()) { done(); refreshDevice() }
            }
        }
        if (ms.isNotEmpty()) {
            val sender = runCatching { io.github.drtron1c.cloudphotos.photos.DeviceMedia.trashRequest(app, ms, toBin = true) }.getOrNull()
            if (sender == null) { toast("Couldn't delete"); return }
            deviceRequest = DeviceRequest(sender) { ok ->
                if (ok) {
                    removeFromDeviceLists(ms.map { it.id }.toSet())
                    toast(if (ms.size == 1) "Moved to Recently Deleted" else "${ms.size} items moved to Recently Deleted")
                    done()
                    refreshDevice()
                }
            }
        }
    }

    /** Recently Deleted (this device's bin): put back. */
    fun deviceRecover(assets: List<Asset>, done: () -> Unit = {}) {
        val sender = runCatching { io.github.drtron1c.cloudphotos.photos.DeviceMedia.trashRequest(getApplication(), assets, toBin = false) }.getOrNull() ?: return
        deviceRequest = DeviceRequest(sender) { ok ->
            if (ok) {
                removeFromDeviceLists(assets.map { it.id }.toSet())
                done()
                refreshDevice()
            }
        }
    }

    /** Recently Deleted (this device's bin): gone for good. */
    fun deviceDeleteForever(assets: List<Asset>, done: () -> Unit = {}) {
        val sender = runCatching { io.github.drtron1c.cloudphotos.photos.DeviceMedia.deleteRequest(getApplication(), assets) }.getOrNull() ?: return
        deviceRequest = DeviceRequest(sender) { ok ->
            if (ok) {
                removeFromDeviceLists(assets.map { it.id }.toSet())
                done()
                refreshDevice()
            }
        }
    }

    /** Favourite on the device (Android's own favourites, as other galleries show them). */
    fun deviceSetFavourite(assets: List<Asset>, favourite: Boolean, done: () -> Unit = {}) {
        val ms = assets.filter { io.github.drtron1c.cloudphotos.photos.DeviceMedia.isMediaStore(it) }
        if (ms.isEmpty()) { toast("Only photos in Android's own folders can be favourites"); return }
        val sender = runCatching { io.github.drtron1c.cloudphotos.photos.DeviceMedia.favouriteRequest(getApplication(), ms, favourite) }.getOrNull() ?: return
        deviceRequest = DeviceRequest(sender) { ok ->
            if (ok) {
                for (a in ms) {
                    val changed = a.copy(isFavorite = favourite)
                    lists.values.filter { it.spec.isDevice }.forEach { it.update(changed) }
                }
                done()
                // Favourites (and the Library's Favourites filter) change with it.
                refreshDevice()
            }
        }
    }

    /** Upload to iCloud: the items you picked, in the background (only to your own iCloud Photos). */
    fun uploadToICloud(assets: List<Asset>, done: () -> Unit = {}) {
        val device = assets.filter { it.isOnDevice }
        val app = getApplication<Application>()
        if (device.isEmpty()) return
        if (!graph.auth.isSignedIn) { toast("Sign in to Cloud Photos first, then upload"); return }
        val fromCloud = device.filter { it.id in deviceUploaded }
        val send = device - fromCloud.toSet()
        if (send.isEmpty()) { toast(if (device.size == 1) "It's already in iCloud" else "They're already in iCloud"); done(); return }
        io.github.drtron1c.cloudphotos.work.DeviceUploadWorker.enqueue(app, send.map { it.id to it.assetRecordName })
        toast(
            (if (send.size == 1) "Uploading to iCloud…" else "Uploading ${send.size} items to iCloud…") +
                if (fromCloud.isNotEmpty()) " (${fromCloud.size} already there)" else "",
        )
        done()
    }

    /** Shows uploads from On This Device as they go, and picks up the result. */
    private fun watchDeviceUploads() {
        val app = getApplication<Application>()
        viewModelScope.launch {
            androidx.work.WorkManager.getInstance(app)
                .getWorkInfosForUniqueWorkFlow(io.github.drtron1c.cloudphotos.work.DeviceUploadWorker.WORK)
                .collect { infos ->
                    val running = infos.firstOrNull { it.state == androidx.work.WorkInfo.State.RUNNING }
                    if (running != null) {
                        val done = running.progress.getInt(io.github.drtron1c.cloudphotos.work.DeviceUploadWorker.DONE, 0)
                        val total = running.progress.getInt(io.github.drtron1c.cloudphotos.work.DeviceUploadWorker.TOTAL, 0)
                        uploadStatus = if (total > 1) "Uploading ${(done + 1).coerceAtMost(total)} of $total to iCloud…" else "Uploading to iCloud…"
                        deviceUploadSeen = true
                    } else if (deviceUploadSeen && infos.none { it.state == androidx.work.WorkInfo.State.ENQUEUED || it.state == androidx.work.WorkInfo.State.BLOCKED }) {
                        deviceUploadSeen = false
                        uploadStatus = null
                        val status = io.github.drtron1c.cloudphotos.work.DeviceUploadWorker.status(app)
                        if (status.isNotBlank()) toast(status)
                        deviceUploaded = deviceUploaded + withContext(Dispatchers.IO) { io.github.drtron1c.cloudphotos.photos.DeviceMedia.uploaded(app) }
                        if (phase == Phase.Ready && !offlineMode) {
                            delay(6000)
                            listFor(AlbumSpec.LIBRARY)?.refresh()
                            listFor(AlbumSpec.RECENTLY_SAVED)?.refresh()
                        }
                    }
                }
        }
    }

    /**
     * The "Photos" shortcut, with Cloud Photos locked: anything that reaches iCloud (uploading,
     * syncing) asks for the app's unlock first, once until you leave.
     */
    fun deviceGuard(activity: androidx.fragment.app.FragmentActivity?, action: () -> Unit) {
        if (!deviceOnly || !settings.lockApp || deviceGuardPassed || activity == null) { action(); return }
        expectingExternal = true
        activity.requireUnlock("Unlock ${settings.appName}") {
            deviceGuardPassed = true
            action()
        }
    }

    /** Turn Sync This Device to iCloud on ([fromNow]: only new photos) or off. */
    fun setDeviceSync(on: Boolean, fromNow: Boolean = true) {
        setAutoUpload(on, fromNow)
        if (on) toast(if (fromNow) "New photos and videos will be synced to iCloud" else "Everything here will be synced to iCloud")
    }

    /** Reads a file on this device (camera details for the info panel). */
    fun openDeviceStream(uri: Uri): java.io.InputStream? =
        runCatching { getApplication<Application>().contentResolver.openInputStream(uri) }.getOrNull()

    /** Signed in to iCloud (here, or in the app's other window). */
    val signedIn: Boolean get() = graph.auth.isSignedIn

    /**
     * Ask before deleting these from the device ourselves? Android asks for things in its media list
     * (unless the app may manage media); files in added folders go for good, so always ask.
     */
    fun deviceNeedsOwnConfirm(assets: List<Asset>): Boolean =
        assets.any { !io.github.drtron1c.cloudphotos.photos.DeviceMedia.isMediaStore(it) } ||
            (settings.confirmDelete && io.github.drtron1c.cloudphotos.photos.DeviceMedia.canManageMedia(getApplication()))

    /** Puts the "Photos" shortcut on the home screen (the home screen asks to confirm). */
    fun pinPhotosShortcut() {
        val app = getApplication<Application>()
        val name = settings.photosShortcutName.trim().ifEmpty { "Photos" }
        if (!io.github.drtron1c.cloudphotos.settings.PhotosShortcut.canPin(app)) {
            toast("Your home screen doesn't allow adding shortcuts")
            return
        }
        expectingExternal = true
        val ok = io.github.drtron1c.cloudphotos.settings.PhotosShortcut.pin(app, name)
        toast(
            if (!ok) "Your home screen doesn't allow adding shortcuts"
            else "If nothing appears, allow “Home screen shortcuts” for Cloud Photos in Android settings",
        )
    }

    /** New name or picture for the "Photos" shortcut: the one on the home screen (and its window) follow. */
    fun photosShortcutChanged() {
        io.github.drtron1c.cloudphotos.settings.PhotosShortcut.update(getApplication(), settings.photosShortcutName.trim().ifEmpty { "Photos" })
        identityVersion++
    }

    /** One-off list of the given items (Slideshow of what's selected on this device). */
    fun deviceSelectionList(assets: List<Asset>): MediaList {
        val spec = AlbumSpec("device:selection", "Selected", AlbumKind.Device, "", "", filterJson = null, icon = "device")
        val key = "device:selection#" + System.nanoTime()
        val fixed = assets.sortedBy { it.date }
        val list = io.github.drtron1c.cloudphotos.photos.DeviceList(key, spec, viewModelScope, { }) { fixed }
        list.start()
        lists[key] = list
        return list
    }

    fun onBackgrounded() {
        if (expectingExternal) {
            expectingExternal = false
            return
        }
        if (lockOn) locked = true
        deviceGuardPassed = false
    }
}

/**
 * Plain-language search over the library index: dates ("late 2026", "summer 2025", "last month",
 * "christmas"), file names and types. Words that aren't dates or types are, with on-device AI
 * search on, matched against what's in the pictures ([phrase]).
 */
class SearchQuery private constructor(
    private val dateTests: List<(LocalDate) -> Boolean>,
    private val video: Boolean?,
    private val favourite: Boolean,
    private val edited: Boolean,
    private val png: Boolean,
    private val located: Boolean,
    private val words: List<String>,
    /** Media types worked out on this device: "portrait", "animated", "raw", "screenrec". */
    private val types: Set<String> = emptySet(),
) {
    /** What's left for picture-content search, e.g. "red hat". */
    val phrase: String = words.filter { it !in STOP_WORDS }.joinToString(" ")
    val hasPhrase get() = phrase.isNotBlank()

    /** Dates / types / flags only (no file-name words). */
    fun matchesFilters(e: IndexEntry, zone: ZoneId): Boolean {
        if (video != null && e.video != video) return false
        if (favourite && !e.favourite) return false
        if (edited && !e.edited) return false
        if (png && !e.name.lowercase().endsWith(".png")) return false
        if (located && (e.lat == null || e.lon == null)) return false
        for (t in types) if (LOCAL_TYPES[t]?.second?.invoke(e) == false) return false
        if (dateTests.isNotEmpty()) {
            val d = Instant.ofEpochMilli(e.date).atZone(zone).toLocalDate()
            if (!dateTests.all { it(d) }) return false
        }
        return true
    }

    fun matches(e: IndexEntry, zone: ZoneId): Boolean {
        if (!matchesFilters(e, zone)) return false
        val name = e.name.lowercase()
        return words.filter { it !in STOP_WORDS }.all { name.contains(it) }
    }

    companion object {
        fun parse(query: String, today: LocalDate = LocalDate.now()): SearchQuery? {
            val tokens = query.lowercase().split(Regex("[\\s,./-]+")).filter { it.isNotBlank() }
            if (tokens.isEmpty()) return null
            var year: Int? = null
            var month: Int? = null
            var day: Int? = null
            var exact: LocalDate? = null
            var range: ClosedRange<LocalDate>? = null
            var part: IntRange? = null      // months of the year: early / mid / late
            var season: Set<Int>? = null    // months
            var christmas = false
            var weekend = false
            var video: Boolean? = null
            var fav = false
            var edited = false
            var png = false
            var located = false
            val types = HashSet<String>()
            val words = ArrayList<String>()
            var i = 0
            while (i < tokens.size) {
                val t = tokens[i]
                val next = tokens.getOrNull(i + 1)
                val n = t.toIntOrNull()
                when {
                    n != null && n in 1900..2100 -> year = n
                    n != null && n in 1..31 -> day = n
                    t.matches(Regex("(19|20)\\d\\ds")) -> {
                        val start = t.dropLast(1).toInt()
                        range = LocalDate.of(start, 1, 1)..LocalDate.of(start + 9, 12, 31)
                    }
                    t == "today" -> exact = today
                    t == "yesterday" -> exact = today.minusDays(1)
                    (t == "this" || t == "last" || t == "past") && next in setOf("year", "month", "week") -> {
                        val back = if (t == "this") 0L else 1L
                        range = when (next) {
                            "year" -> today.minusYears(back).withDayOfYear(1).let { it..it.plusYears(1).minusDays(1) }
                            "month" -> today.minusMonths(back).withDayOfMonth(1).let { it..it.plusMonths(1).minusDays(1) }
                            else -> today.minusWeeks(back).with(java.time.DayOfWeek.MONDAY).let { it..it.plusDays(6) }
                        }
                        i++
                    }
                    t in setOf("early", "beginning", "start") -> part = 1..4
                    t in setOf("mid", "middle") -> part = 5..8
                    t in setOf("late", "end") -> part = 9..12
                    t == "spring" -> season = setOf(3, 4, 5)
                    t == "summer" -> season = setOf(6, 7, 8)
                    t == "autumn" || t == "fall" -> season = setOf(9, 10, 11)
                    t == "winter" -> season = setOf(12, 1, 2)
                    t == "christmas" || t == "xmas" -> christmas = true
                    t == "weekend" || t == "weekends" -> weekend = true
                    t in setOf("video", "videos", "movie", "movies", "clip", "clips") -> video = true
                    t in setOf("photo", "photos", "picture", "pictures", "pic", "pics", "image", "images") -> video = false
                    t in setOf("favourite", "favourites", "favorite", "favorites", "fav", "favs", "loved", "liked") -> fav = true
                    t == "edited" || t == "edits" -> edited = true
                    t.startsWith("screenshot") -> png = true
                    t in setOf("location", "located", "places", "place", "map") -> located = true
                    // Media types, as iPhone's search understands them.
                    t == "portrait" || t == "portraits" -> types += "portrait"
                    t in setOf("gif", "gifs", "animated", "animation", "animations") -> types += "animated"
                    t == "raw" || t == "dng" -> types += "raw"
                    t == "screen" && (next == "recording" || next == "recordings") -> { types += "screenrec"; i++ }
                    monthIndex(t) >= 0 -> month = monthIndex(t) + 1
                    else -> words += t
                }
                i++
            }
            val tests = ArrayList<(LocalDate) -> Boolean>()
            exact?.let { e -> tests.add { it == e } }
            range?.let { r -> tests.add { it in r } }
            year?.let { y -> tests.add { it.year == y } }
            month?.let { m -> tests.add { it.monthValue == m } }
            day?.let { dd -> tests.add { it.dayOfMonth == dd } }
            part?.let { p -> tests.add { it.monthValue in p } }
            season?.let { ss -> tests.add { it.monthValue in ss } }
            if (christmas) tests.add { it.monthValue == 12 && it.dayOfMonth in 20..31 }
            if (weekend) tests.add { it.dayOfWeek == java.time.DayOfWeek.SATURDAY || it.dayOfWeek == java.time.DayOfWeek.SUNDAY }
            // "late" with no year means late this year.
            if ((part != null || season != null) && year == null && range == null && exact == null) {
                val y = today.year
                tests.add { it.year == y || (season == setOf(12, 1, 2) && it.year == y - 1 && it.monthValue == 12) }
            }
            return SearchQuery(tests, video, fav, edited, png, located, words, types)
        }

        private val STOP_WORDS = setOf("in", "on", "at", "from", "during", "of", "the", "a", "an", "with", "and", "my", "me", "taken", "around", "time")

        private val FULL = listOf(
            "january", "february", "march", "april", "may", "june", "july", "august", "september", "october", "november", "december",
        )

        /** 0-based month for "jan", "january", "sept"…; -1 if [token] isn't a month. */
        private fun monthIndex(token: String): Int {
            if (token == "sept") return 8
            if (token.length < 3) return -1
            return FULL.indexOfFirst { it.startsWith(token) }
        }
    }
}

/** A photo shown as a Spatial Scene: the picture, and how near each part of it is. */
class SpatialShown(val id: String, val photo: Bitmap, val depth: io.github.drtron1c.cloudphotos.ai.DepthMap)

/** Media types worked out on this device: key → title and test. */
val LOCAL_TYPES: Map<String, Pair<String, (IndexEntry) -> Boolean>> = linkedMapOf(
    "portrait" to ("Portrait" to { e: IndexEntry -> e.portrait }),
    "animated" to ("Animated" to { e: IndexEntry -> e.animated }),
    "raw" to ("RAW" to { e: IndexEntry -> e.raw }),
    "screenrec" to ("Screen Recordings" to { e: IndexEntry -> e.screenRecording }),
)
