package com.hallow.nas

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Document
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

// The Hallow Hub contract (version 1, section 1) in the manifest - the permission, Hallow Hub's certificate and the read-only provider
class HubStatusManifestTest {
    private val pkg = "com.hallow.nas"
    private val ns = "http://schemas.android.com/apk/res/android"
    /** Hallow Hub's signing certificate, SHA-256 (the contract gives it in both forms) */
    private val hubCert = "400D71F574403E0C4EA48D0373A4EBFBA2BA622A20F1737C999D48DBE35C0D00"
    private val hubCertColons = "40:0D:71:F5:74:40:3E:0C:4E:A4:8D:03:73:A4:EB:FB:A2:BA:62:2A:20:F1:73:7C:99:9D:48:DB:E3:5C:0D:00"

    private fun xml(path: String): Document = DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }.newDocumentBuilder().parse(File(path))
    private fun Document.all(tag: String) = getElementsByTagName(tag).let { l -> (0 until l.length).map { l.item(it) as Element } }
    private fun Element.all(tag: String) = getElementsByTagName(tag).let { l -> (0 until l.length).map { l.item(it) as Element } }
    private fun Element.a(name: String): String = getAttributeNS(ns, name)
    private val manifest by lazy { xml("src/main/AndroidManifest.xml") }

    @Test fun permissionIsSignatureOrKnownSignerWithHubsCertificate() {
        val p = manifest.all("permission").single { it.a("name") == "$pkg.permission.HUB_STATUS" }
        assertEquals(setOf("signature", "knownSigner"), p.a("protectionLevel").split('|').map { it.trim() }.toSet())
        assertEquals("@array/hallow_hub_certs", p.a("knownCerts"))
        val arrays = xml("src/main/res/values/hub.xml").all("string-array").filter { it.getAttribute("name") == "hallow_hub_certs" }
        val items = arrays.single().all("item").map { it.textContent.trim() }
        // Android reads knownCerts as hex SHA-256 digests of the signing certificate - no colons; it upper-cases them before comparing
        for (i in items) assertTrue(i, Regex("^[0-9A-Fa-f]{64}$").matches(i))
        assertEquals(listOf(hubCert), items.map { it.uppercase() })
        assertEquals(hubCert, hubCertColons.replace(":", ""))
    }

    @Test fun providerIsExportedReadOnlyAndGuarded() {
        val p = manifest.all("provider").single { it.a("authorities") == "$pkg.hubstatus" }
        assertEquals(".HubStatusProvider", p.a("name"))
        assertEquals("true", p.a("exported"))
        assertEquals("$pkg.permission.HUB_STATUS", p.a("readPermission"))
        assertEquals("$pkg.permission.HUB_STATUS", p.a("writePermission"))
        assertEquals("false", p.a("grantUriPermissions"))
        assertEquals("", p.a("permission"))   // nothing that would widen it
        Class.forName("$pkg.HubStatusProvider")
    }

    @Test fun everyWriteIsRefused() {
        val p = HubStatusProvider(); val u = android.net.Uri.EMPTY
        assertThrows(UnsupportedOperationException::class.java) { p.insert(u, null) }
        assertThrows(UnsupportedOperationException::class.java) { p.update(u, null, null, null) }
        assertThrows(UnsupportedOperationException::class.java) { p.delete(u, null, null) }
        assertTrue(p.onCreate())   // nothing starts when Android creates it
    }
}
