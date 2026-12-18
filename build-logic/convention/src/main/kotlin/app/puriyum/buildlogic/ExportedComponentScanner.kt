package app.puriyum.buildlogic

import org.w3c.dom.Element
import javax.xml.XMLConstants
import javax.xml.parsers.DocumentBuilderFactory

/**
 * Finds exported components in a merged Android manifest (source of truth 22.3: no exported component
 * except the launcher activity; a FileProvider must be `exported="false"` with `grantUriPermissions`).
 *
 * A component counts as exported when `android:exported="true"`, or when the attribute is missing and the
 * component declares an intent filter (the pre API 31 default). Launcher activities and launcher
 * activity aliases (an intent filter with action MAIN and category LAUNCHER) are allowed.
 */
object ExportedComponentScanner {
    private const val ANDROID_NS = "http://schemas.android.com/apk/res/android"
    private val componentTags = listOf("activity", "activity-alias", "service", "receiver", "provider")

    /** Returns `tag name` for each exported component that is not the launcher, sorted and distinct. */
    fun findDisallowed(manifestXml: String): List<String> {
        val factory =
            DocumentBuilderFactory.newInstance().apply {
                isNamespaceAware = true
                setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true)
                setFeature("http://apache.org/xml/features/disallow-doctype-decl", true)
            }
        val document = factory.newDocumentBuilder().parse(manifestXml.byteInputStream())
        val found =
            componentTags.flatMap { tag ->
                val nodes = document.getElementsByTagName(tag)
                (0 until nodes.length)
                    .map { nodes.item(it) as Element }
                    .filter { isExported(it) && !isLauncher(tag, it) }
                    .map { "$tag ${it.getAttributeNS(ANDROID_NS, "name")}" }
            }
        return found.distinct().sorted()
    }

    private fun isExported(component: Element): Boolean {
        val exported = component.getAttributeNS(ANDROID_NS, "exported")
        return if (exported.isEmpty()) {
            component.getElementsByTagName("intent-filter").length > 0
        } else {
            exported == "true"
        }
    }

    private fun isLauncher(tag: String, component: Element): Boolean {
        if (tag != "activity" && tag != "activity-alias") return false
        val filters = component.getElementsByTagName("intent-filter")
        return (0 until filters.length).any { index ->
            val filter = filters.item(index) as Element
            hasChildNamed(filter, "action", "android.intent.action.MAIN") &&
                hasChildNamed(filter, "category", "android.intent.category.LAUNCHER")
        }
    }

    private fun hasChildNamed(filter: Element, tag: String, name: String): Boolean {
        val nodes = filter.getElementsByTagName(tag)
        return (0 until nodes.length).any { (nodes.item(it) as Element).getAttributeNS(ANDROID_NS, "name") == name }
    }
}
