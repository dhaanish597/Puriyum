package app.puriyum

import com.google.common.truth.Truth.assertThat
import org.junit.Test
import org.w3c.dom.Element
import javax.xml.XMLConstants
import javax.xml.parsers.DocumentBuilderFactory

/**
 * Verifies INV-04 manifest scanning catches every forbidden network permission across all
 * permission tags while ignoring clean manifests and explicit `tools:node="remove"` entries.
 */
class NoNetworkPermissionsTest {
    private val androidNs = "http://schemas.android.com/apk/res/android"
    private val toolsNs = "http://schemas.android.com/tools"
    private val permissionTags = listOf("uses-permission", "uses-permission-sdk-23", "uses-permission-sdk-m")
    private val forbidden =
        setOf(
            "android.permission.INTERNET",
            "android.permission.ACCESS_NETWORK_STATE",
            "android.permission.ACCESS_WIFI_STATE",
        )

    @Test
    fun cleanManifestReportsNoForbiddenPermissions() {
        val xml =
            """
            <manifest xmlns:android="http://schemas.android.com/apk/res/android">
                <uses-permission android:name="android.permission.RECORD_AUDIO" />
                <uses-permission android:name="android.permission.VIBRATE" />
                <application android:name=".PuriyumApp" />
            </manifest>
            """.trimIndent()

        assertThat(findForbiddenPermissions(xml)).isEmpty()
    }

    @Test
    fun detectsAllForbiddenNetworkPermissions() {
        val xml =
            """
            <manifest xmlns:android="http://schemas.android.com/apk/res/android">
                <uses-permission android:name="android.permission.RECORD_AUDIO" />
                <uses-permission android:name="android.permission.INTERNET" />
                <uses-permission-sdk-23 android:name="android.permission.ACCESS_NETWORK_STATE" />
                <uses-permission-sdk-m android:name="android.permission.ACCESS_WIFI_STATE" />
                <uses-permission android:name="android.permission.INTERNET" />
            </manifest>
            """.trimIndent()

        assertThat(findForbiddenPermissions(xml))
            .containsExactly(
                "android.permission.ACCESS_NETWORK_STATE",
                "android.permission.ACCESS_WIFI_STATE",
                "android.permission.INTERNET",
            ).inOrder()
    }

    @Test
    fun ignoresExplicitToolsRemoveEntries() {
        val xml =
            """
            <manifest xmlns:android="http://schemas.android.com/apk/res/android"
                xmlns:tools="http://schemas.android.com/tools">
                <uses-permission android:name="android.permission.RECORD_AUDIO" />
                <uses-permission android:name="android.permission.INTERNET" tools:node="remove" />
                <uses-permission android:name="android.permission.ACCESS_NETWORK_STATE" tools:node="remove" />
                <uses-permission android:name="android.permission.ACCESS_WIFI_STATE" tools:node="remove" />
            </manifest>
            """.trimIndent()

        assertThat(findForbiddenPermissions(xml)).isEmpty()
    }

    private fun findForbiddenPermissions(manifestXml: String): List<String> {
        val factory =
            DocumentBuilderFactory.newInstance().apply {
                isNamespaceAware = true
                setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true)
                setFeature("http://apache.org/xml/features/disallow-doctype-decl", true)
            }
        val document = factory.newDocumentBuilder().parse(manifestXml.byteInputStream())
        val found =
            permissionTags.flatMap { tag ->
                val nodes = document.getElementsByTagName(tag)
                (0 until nodes.length)
                    .map { nodes.item(it) as Element }
                    .filter { it.getAttributeNS(toolsNs, "node") != "remove" }
                    .map { it.getAttributeNS(androidNs, "name") }
            }
        return found.filter { it in forbidden }.distinct().sorted()
    }
}
