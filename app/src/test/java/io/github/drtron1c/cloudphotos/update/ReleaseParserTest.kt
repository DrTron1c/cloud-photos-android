package io.github.drtron1c.cloudphotos.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ReleaseParserTest {
    private val body = File("src/main/assets/changelog.md").readText().let { log ->
        "Unofficial iCloud Photos client for Android 11+. Install CloudPhotos.apk.\n\nversionCode: 23\n\n" +
            log.lines().dropWhile { !it.startsWith("## ") }.takeWhile { true }.joinToString("\n").substringBefore("\n## Build 17")
    }

    private fun json(body: String) = org.json.JSONObject()
        .put("name", "Cloud Photos build 23")
        .put("body", body)
        .put(
            "assets",
            org.json.JSONArray().put(
                org.json.JSONObject().put("name", "CloudPhotos.apk").put("state", "uploaded").put("size", 1234)
                    .put("browser_download_url", "https://github.com/x/y/releases/download/latest/CloudPhotos.apk"),
            ),
        ).toString()

    @Test
    fun readsBuildApkAndNotes() {
        val info = ReleaseParser.parse(json(body))!!
        assertEquals(23, info.versionCode)
        assertEquals(1234L, info.sizeBytes)
        assertTrue(info.apkUrl.endsWith("CloudPhotos.apk"))
        // The notes are the newest change-log section's items, whatever that section says.
        val newest = Changelog.parse(File("src/main/assets/changelog.md").readText()).first().items
        assertEquals(newest.map { it.title }, info.notes.map { it.title })
        assertTrue(ReleaseParser.isNewer(23, 17))
    }

    @Test
    fun noApkMeansNoRelease() {
        assertNull(ReleaseParser.parse("""{"name":"Cloud Photos build 5","body":"","assets":[]}"""))
    }

    @Test
    fun bundledChangelogParses() {
        val entries = Changelog.parse(File("src/main/assets/changelog.md").readText())
        assertTrue(entries.size >= 3)
        assertTrue(entries.first().build >= 21)
        assertTrue(entries.first().items.size >= 4)
        // Someone updating from build 17 sees only the newest section.
        assertEquals(1, Changelog.unseen(entries, 0, 99).size)
    }

    @Test
    fun readsTheVersionFile() {
        // What CI publishes as version.json (for when GitHub's API rate-limits a shared VPN address).
        val notes = "Unofficial iCloud Photos client.\n\nversionCode: 64\n\n## Build 24 · Things\n- **Live Text** — read at once.\n- **Frames** — like iPhone.\n"
        val text = org.json.JSONObject()
            .put("versionCode", 64)
            .put("title", "Cloud Photos build 64")
            .put("size", 30_684_626L)
            .put("notes", notes)
            .toString()
        val info = ReleaseParser.parseVersionFile(text, "https://example.invalid/CloudPhotos.apk")!!
        assertEquals(64, info.versionCode)
        assertEquals("Cloud Photos build 64", info.title)
        assertEquals(30_684_626L, info.sizeBytes)
        assertEquals("https://example.invalid/CloudPhotos.apk", info.apkUrl)
        assertEquals(2, info.notes.size)
        assertTrue(ReleaseParser.isNewer(info.versionCode, 62))
        assertNull(ReleaseParser.parseVersionFile("{}", "x"))
        assertNull(ReleaseParser.parseVersionFile("not json", "x"))
    }
}
