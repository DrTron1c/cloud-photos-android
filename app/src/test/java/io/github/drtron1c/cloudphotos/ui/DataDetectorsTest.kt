package io.github.drtron1c.cloudphotos.ui

import io.github.drtron1c.cloudphotos.ui.DataDetectors.Kind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DataDetectorsTest {
    @Test
    fun findsLinksEmailsAndPhoneNumbers() {
        val f = DataDetectors.find("Visit www.example.co.uk/menu or call +44 20 7946 0018. Bookings: hello@cafe-rosa.com")
        assertEquals(listOf(Kind.Link, Kind.Phone, Kind.Email), f.map { it.kind })
        assertEquals("https://www.example.co.uk/menu", f[0].value)
        assertEquals("Open example.co.uk/menu", f[0].label)
        assertEquals("+442079460018", f[1].value)
        assertEquals("+44 20 7946 0018", f[1].text)
        assertEquals("hello@cafe-rosa.com", f[2].value)
    }

    @Test
    fun bareDomainsAndFullUrls() {
        val f = DataDetectors.find("apple.com and https://github.com/DrTron1c, then shop.example.store.")
        assertEquals(listOf("https://apple.com", "https://github.com/DrTron1c", "https://shop.example.store"), f.map { it.value })
    }

    @Test
    fun leavesOrdinaryTextAlone() {
        assertTrue(DataDetectors.find("Open 9:30 to 17:00, version 2.5, 12/05/2026, total 3.50").isEmpty())
        assertTrue(DataDetectors.find("Table for 4 people").isEmpty())
    }

    @Test
    fun emailIsntAlsoALink() {
        val f = DataDetectors.find("write to anna@example.com")
        assertEquals(1, f.size)
        assertEquals(Kind.Email, f[0].kind)
    }
}
