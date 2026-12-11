package io.github.drtron1c.cloudphotos.photos

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DeviceSourcesTest {

    @Test
    fun everyFolderUntilYouChoose() {
        val s = DeviceSources.decode(null)
        assertTrue(s.allFolders)
        assertTrue(s.includes(DeviceFolders.key("external_primary", "DCIM/Camera/")))
        assertTrue(s.includes(DeviceFolders.key("1234-abcd", "Pictures/")))
        assertEquals(DeviceSources(), DeviceSources.decode(""))
    }

    @Test
    fun keepsChosenFoldersAndAddedOnes() {
        val camera = DeviceFolders.key("external_primary", "DCIM/Camera/")
        val shots = DeviceFolders.key("external_primary", "Pictures/Screenshots/")
        val tree = "content://com.android.externalstorage.documents/tree/primary%3APictures%2FPrivate"
        val s = DeviceSources(allFolders = false, folders = setOf(camera, "odd|Path=With|Bars/"), trees = listOf(tree, "content://x/tree/y%26z"))
        val back = DeviceSources.decode(s.encode())
        assertEquals(s, back)
        assertTrue(back.includes(camera))
        assertFalse(back.includes(shots))
        // Added folders always show.
        assertTrue(back.includes(DeviceFolders.treeKey(tree)))
        // Nothing doubled up, junk lines ignored.
        val messy = DeviceSources.decode(s.encode() + "\nt=" + java.net.URLEncoder.encode(tree, "UTF-8") + "\nnonsense\n=x\nall=1")
        assertEquals(2, messy.trees.size)
        assertTrue(messy.allFolders)
    }

    @Test
    fun folderNamesAndPlaces() {
        assertEquals("Camera", DeviceFolders.name(DeviceFolders.key("external_primary", "DCIM/Camera/")))
        assertEquals("Device Storage", DeviceFolders.name(DeviceFolders.key("external_primary", "")))
        assertEquals("DCIM › Camera", DeviceFolders.detail(DeviceFolders.key("external_primary", "DCIM/Camera/")))
        assertEquals("SD Card · DCIM", DeviceFolders.detail(DeviceFolders.key("1234-ABCD", "DCIM/")))
        // Volume names are compared lower-case (as Android's media list gives them).
        assertEquals("1234-abcd|DCIM/", DeviceFolders.key("1234-ABCD", "DCIM/"))
        assertEquals("external_primary|x/", DeviceFolders.key(null, "x/"))
        val t = DeviceFolders.treeKey("content://a/tree/b")
        assertTrue(DeviceFolders.isTree(t))
        assertEquals("content://a/tree/b", DeviceFolders.treeOf(t))
        assertNull(DeviceFolders.treeOf("external_primary|DCIM/"))
    }

    @Test
    fun sameFileFromThePickerAndAndroidsList() {
        assertEquals(
            DeviceFolders.storageKey("external_primary", "DCIM/Camera/", "IMG_1.jpg"),
            DeviceFolders.storageKeyOfDocId("primary:DCIM/Camera/IMG_1.jpg"),
        )
        assertEquals(
            DeviceFolders.storageKey("1234-abcd", "DCIM/", "a.mp4"),
            DeviceFolders.storageKeyOfDocId("1234-ABCD:DCIM/a.mp4"),
        )
        assertNull(DeviceFolders.storageKeyOfDocId("primary:"))
        assertNull(DeviceFolders.storageKeyOfDocId("nocolon"))
    }

    @Test
    fun savedFromICloudIsAlreadyThere() {
        assertTrue(DeviceFolders.isFromCloud("Pictures/Cloud Photos/"))
        assertTrue(DeviceFolders.isFromCloud("Movies/Cloud Photos/"))
        assertFalse(DeviceFolders.isFromCloud("DCIM/Camera/"))
        assertFalse(DeviceFolders.isFromCloud(null))
    }

    @Test
    fun filters() {
        assertTrue(DeviceFilter.keep("all", isVideo = true, isFavourite = false))
        assertTrue(DeviceFilter.keep("photos", isVideo = false, isFavourite = false))
        assertFalse(DeviceFilter.keep("photos", isVideo = true, isFavourite = true))
        assertTrue(DeviceFilter.keep("videos", isVideo = true, isFavourite = false))
        assertFalse(DeviceFilter.keep("favourites", isVideo = false, isFavourite = false))
        assertTrue(DeviceFilter.keep("favourites", isVideo = true, isFavourite = true))
        assertTrue(DeviceFilter.keep("screenshots", isVideo = false, isFavourite = false, isScreenshot = true))
        assertFalse(DeviceFilter.keep("screenshots", isVideo = false, isFavourite = false, isScreenshot = false))
        assertTrue(DeviceFilter.keep("notincloud", isVideo = false, isFavourite = false, inCloud = false))
        assertFalse(DeviceFilter.keep("notincloud", isVideo = false, isFavourite = false, inCloud = true))
    }

    @Test
    fun sortsIntoMediaTypes() {
        // Screenshots and screen recordings, wherever the phone's maker keeps them.
        assertTrue(DeviceKinds.isScreenshot("DCIM/Screenshots/Screenshot_2026-01-01.jpg", "Screenshot_2026-01-01.jpg", false))
        assertTrue(DeviceKinds.isScreenshot("Pictures/Screenshots/a.png", "a.png", false))
        assertFalse(DeviceKinds.isScreenshot("DCIM/Camera/IMG_1.jpg", "IMG_1.jpg", false))
        assertFalse(DeviceKinds.isScreenshot("DCIM/Screenshots/clip.mp4", "clip.mp4", true))
        assertTrue(DeviceKinds.isScreenRecording("DCIM/ScreenRecorder/Screenrecorder-1.mp4", "Screenrecorder-1.mp4", true))
        assertTrue(DeviceKinds.isScreenRecording("Movies/Screen recordings/a.mp4", "a.mp4", true))
        assertFalse(DeviceKinds.isScreenRecording("DCIM/Camera/VID_1.mp4", "VID_1.mp4", true))
        assertFalse(DeviceKinds.isScreenRecording("DCIM/ScreenRecorder/still.jpg", "still.jpg", false))
        assertTrue(DeviceKinds.isAnimated("image/gif", "a.gif"))
        assertTrue(DeviceKinds.isRaw("image/x-adobe-dng", "a.dng"))
        assertFalse(DeviceKinds.isRaw("image/jpeg", "a.jpg"))
        assertTrue(DeviceKinds.isPanorama(false, 8000, 2000))
        assertFalse(DeviceKinds.isPanorama(false, 4000, 3000))
        assertFalse(DeviceKinds.isPanorama(true, 8000, 2000))
        assertFalse(DeviceKinds.isPanorama(false, 0, 0))
        assertTrue(DeviceKinds.matches("favourites", "p", "a.jpg", "image/jpeg", false, 1, 1, favourite = true, inCloud = false))
        assertTrue(DeviceKinds.matches("incloud", "p", "a.jpg", "image/jpeg", false, 1, 1, favourite = false, inCloud = true))
        assertFalse(DeviceKinds.matches("notincloud", "p", "a.jpg", "image/jpeg", false, 1, 1, favourite = false, inCloud = true))
        // Every collection has a name and an icon.
        for ((k, t) in DeviceKinds.MEDIA_TYPES + DeviceKinds.UTILITIES) {
            assertEquals(t, DeviceKinds.title(k))
            assertTrue(DeviceKinds.icon(k) != "device")
        }
    }
}
