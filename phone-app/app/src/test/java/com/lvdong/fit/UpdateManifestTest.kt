package com.lvdong.fit

import com.google.gson.Gson
import com.lvdong.fit.update.UpdateManifest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateManifestTest {

    private fun manifest(json: String = ""): UpdateManifest {
        val text = json.ifBlank {
            """
            {
              "schema": 1,
              "packageName": "com.lvdong.fit",
              "versionCode": 5,
              "versionName": "1.5.0",
              "minSupportedVersionCode": 4,
              "apkUrl": "https://github.com/CarryPOi/lvdong/releases/download/v1.5.0/lvdong-1.5.0.apk",
              "sha256": "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa",
              "sizeBytes": 9900000,
              "changelog": ["应用内在线升级"],
              "mandatory": false
            }
            """.trimIndent()
        }
        return Gson().fromJson(text, UpdateManifest::class.java)
    }

    @Test
    fun parsesAndValidatesManifest() {
        val m = manifest()
        assertEquals(5, m.versionCode)
        assertEquals("1.5.0", m.versionName)
        assertTrue(m.isNewerThan(4))
        assertNull(m.validationError("com.lvdong.fit", 0, allowHttp = false))
    }

    @Test
    fun rejectsWrongPackageOrHash() {
        val wrongPackage = manifest().copy(packageName = "com.other.app")
        assertNotNull(wrongPackage.validationError("com.lvdong.fit", 0, allowHttp = false))

        val wrongHash = manifest().copy(sha256 = "abc")
        assertNotNull(wrongHash.validationError("com.lvdong.fit", 0, allowHttp = false))
    }

    @Test
    fun requiresHttpsOutsideDebug() {
        val http = manifest().copy(
            apkUrl = "http://example.com/lvdong.apk"
        )
        assertNotNull(http.validationError("com.lvdong.fit", 0, allowHttp = false))
        assertNull(http.validationError("com.lvdong.fit", 0, allowHttp = true))
    }

    @Test
    fun detectsDowngradeAndImportantUpdate() {
        val m = manifest()
        assertNotNull(m.validationError("com.lvdong.fit", 5, allowHttp = false))
        assertTrue(m.copy(mandatory = true).isImportantFor(4))
        assertTrue(m.copy(minSupportedVersionCode = 6).isImportantFor(4))
        assertTrue(!m.isImportantFor(4))
    }

    @Test
    fun missingChangelogIsSafe() {
        val m = manifest(
            """
            {"schema":1,"packageName":"com.lvdong.fit","versionCode":5,"versionName":"1.5.0",
             "apkUrl":"https://example.com/lvdong.apk",
             "sha256":"aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa","sizeBytes":1000}
            """.trimIndent()
        )
        assertEquals(emptyList<String>(), m.changelogLines())
    }
}
