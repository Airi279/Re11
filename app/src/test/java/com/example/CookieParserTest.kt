package com.example

import com.example.system.CookieParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CookieParserTest {

    @Test
    fun `extracts cookies and usernames while stripping passwords and preserving pipe`() {
        val sampleCookie1 = "_|WARNING:-DO-NOT-SHARE-THIS.--Sharing-this-will-allow-someone.|_ABC123DEF456GHI789JKL012"
        val sampleCookie2 = "_|WARNING:-DO-NOT-SHARE-THIS.--Sharing-this-will-allow-someone.|_XYZ987WVU654TSR321QPO098"

        val input = """
            alice_01:secretPass123:$sampleCookie1
            bob_02:$sampleCookie2
            not_a_valid_line
            $sampleCookie1
        """.trimIndent()

        val report = CookieParser.parseBulkText(input)
        assertEquals(2, report.validCount)
        assertEquals(1, report.invalidLinesCount)
        assertEquals("alice_01", report.entries[0].username)
        assertEquals(sampleCookie1, report.entries[0].cookie)
        assertEquals("bob_02", report.entries[1].username)
        assertEquals(sampleCookie2, report.entries[1].cookie)
        assertTrue(!report.entries[0].cookie.contains("secretPass123"))
    }
}
