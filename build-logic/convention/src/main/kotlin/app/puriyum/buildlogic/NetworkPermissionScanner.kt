package app.puriyum.buildlogic

import org.w3c.dom.Element
import javax.xml.XMLConstants
import javax.xml.parsers.DocumentBuilderFactory

/** Finds network permissions in a merged Android manifest (source of truth 22.1, INV-04). */
object NetworkPermissionScanner {
    private const val ANDROID_NS = "http://schemas.android.com/apk/res/android"
    private val permissionTags = listOf("uses-permission", "uses-permission-sdk-23", "uses-permission-sdk-m")

    /** Permissions that must never appear in any merged manifest. */
    val forbiddenPermissions: Set<String> =
        setOf(
            "android.permission.INTERNET",
            "android.permission.ACCESS_NETWORK_STATE",
            "android.permission.ACCESS_WIFI_STATE",
        )

    /** Returns the forbidden permissions declared in [manifestXml], sorted, without duplicates. */
    fun findForbidden(manifestXml: String): List<String> {
        val factory =
            DocumentBuilderFactory.newInstance().apply {
                isNamespaceAware = true
                setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true)
                setFeature("http://apache.org/xml/features/disallow-doctype-decl", true)
            }
        val document = factory.newDocumentBuilder().parse(manifestXml.byteInputStream())
        val declared =
            permissionTags.flatMap { tag ->
                val nodes = document.getElementsByTagName(tag)
                (0 until nodes.length).map { (nodes.item(it) as Element).getAttributeNS(ANDROID_NS, "name") }
            }
        return declared.filter { it in forbiddenPermissions }.distinct().sorted()
    }
}
