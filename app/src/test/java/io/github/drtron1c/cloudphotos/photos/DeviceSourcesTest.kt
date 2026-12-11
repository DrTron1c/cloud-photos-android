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
    }
}
