package com.furgo.launcher.hygiene

import java.io.File
import javax.xml.XMLConstants
import javax.xml.parsers.DocumentBuilderFactory
import org.w3c.dom.Document
import org.w3c.dom.Element
import org.w3c.dom.Node

enum class Rule {
    RECORD_AUDIO,
    SYSTEM_ALERT_WINDOW,
    RECEIVE_BOOT_COMPLETED,
    FOREGROUND_SERVICE,
    ALLOW_BACKUP,
    CLEARTEXT_MANIFEST,
    CLEARTEXT_CONFIG,
    USER_CA_OUTSIDE_DEBUG,
    NETWORK_CONFIG_MISSING,
    BACKUP_FILE_MISSING,
    EXTRACTION_SECTION_MISSING,
    EXTRACTION_SECTION_DUPLICATE,
    EXTRACTION_INCLUDE,
    EXTRACTION_EXCLUDE_MISSING,
    FULL_BACKUP_INCLUDE,
    FULL_BACKUP_EXCLUDE_MISSING,
    DEBUGGABLE_RELEASE,
    SHADOWED_XML_RESOURCE,
    XML_REJECTED,
}

data class Violation(val rule: Rule, val detail: String)

/**
 * Checks one merged manifest plus the xml resources it references (ADR-0003 points 2a and 4).
 * Resources are looked up in each of [xmlDirs] in order. When [srcRoot] is given, any other source
 * set or qualifier dir (`src/SET/res/xmlQUALIFIER`, except `src/main/res/xml`) that holds a file with a
 * referenced name is a violation, because the packaged resource could differ from the one checked.
 */
class ManifestHygieneChecker(private val xmlDirs: List<File>, private val srcRoot: File? = null) {

    fun check(manifest: File, release: Boolean): List<Violation> {
        val out = mutableListOf<Violation>()
        val root = parse(manifest, out)?.documentElement ?: return out
        checkPermissions(root, out)
        val app = children(root, "application").singleOrNull()
        if (app == null) {
            out += Violation(Rule.ALLOW_BACKUP, "no <application> element")
            return out
        }
        if (attr(app, "allowBackup") != "false") {
            out += Violation(Rule.ALLOW_BACKUP, "android:allowBackup is ${attr(app, "allowBackup")}")
        }
        if (attr(app, "usesCleartextTraffic") != "false") {
            out += Violation(
                Rule.CLEARTEXT_MANIFEST,
                "android:usesCleartextTraffic is ${attr(app, "usesCleartextTraffic")}",
            )
        }
        if (release && attr(app, "debuggable") == "true") {
            out += Violation(Rule.DEBUGGABLE_RELEASE, "release manifest sets android:debuggable=true")
        }
        val names = mutableSetOf<String>()
        resolve(app, "networkSecurityConfig", Rule.NETWORK_CONFIG_MISSING, names, out)
            ?.let { checkNetwork(it, out) }
        resolve(app, "dataExtractionRules", Rule.BACKUP_FILE_MISSING, names, out)
            ?.let { checkExtraction(it, out) }
        resolve(app, "fullBackupContent", Rule.BACKUP_FILE_MISSING, names, out)
            ?.let { checkFullBackup(it, out) }
        checkShadows(names, out)
        return out
    }

    private fun checkPermissions(root: Element, out: MutableList<Violation>) {
        val names = children(root, "uses-permission") + children(root, "uses-permission-sdk-23")
        for (name in names.mapNotNull { attr(it, "name") }) {
            val rule = when {
                name == "android.permission.RECORD_AUDIO" -> Rule.RECORD_AUDIO
                name == "android.permission.SYSTEM_ALERT_WINDOW" -> Rule.SYSTEM_ALERT_WINDOW
                name == "android.permission.RECEIVE_BOOT_COMPLETED" -> Rule.RECEIVE_BOOT_COMPLETED
                name.startsWith("android.permission.FOREGROUND_SERVICE") -> Rule.FOREGROUND_SERVICE
                else -> null
            }
            if (rule != null) out += Violation(rule, name)
        }
    }

    private fun resolve(
        app: Element,
        attrName: String,
        missing: Rule,
        names: MutableSet<String>,
        out: MutableList<Violation>,
    ): Element? {
        val ref = attr(app, attrName)
        val name = ref?.takeIf { it.startsWith("@xml/") }?.removePrefix("@xml/")
        if (name == null) {
            out += Violation(missing, "android:$attrName is not an @xml reference ($ref)")
            return null
        }
        names += name
        val file = xmlDirs.map { File(it, "$name.xml") }.firstOrNull { it.isFile }
        if (file == null) {
            out += Violation(missing, "android:$attrName -> $ref has no file")
            return null
        }
        return parse(file, out)?.documentElement
    }

    private fun checkShadows(names: Set<String>, out: MutableList<Violation>) {
        val src = srcRoot?.takeIf { it.isDirectory } ?: return
        for (set in src.listFiles { f -> f.isDirectory }.orEmpty().sortedBy { it.name }) {
            val res = File(set, "res")
            for (dir in res.listFiles { f -> f.isDirectory && f.name.startsWith("xml") }.orEmpty()) {
                if (set.name == "main" && dir.name == "xml") continue
                for (name in names) {
                    if (File(dir, "$name.xml").exists()) {
                        out += Violation(Rule.SHADOWED_XML_RESOURCE, "${set.name}/res/${dir.name}/$name.xml")
                    }
                }
            }
        }
    }

    private fun checkNetwork(config: Element, out: MutableList<Violation>) {
        val base = children(config, "base-config").firstOrNull()
        if (base == null || attr(base, "cleartextTrafficPermitted", namespaced = false) != "false") {
            out += Violation(Rule.CLEARTEXT_CONFIG, "base-config lacks cleartextTrafficPermitted=\"false\"")
        }
        for (el in descendants(config)) {
            if (el.tagName in setOf("base-config", "domain-config") &&
                attr(el, "cleartextTrafficPermitted", namespaced = false) == "true"
            ) {
                out += Violation(Rule.CLEARTEXT_CONFIG, "<${el.tagName}> permits cleartext")
            }
            if (el.tagName == "certificates" && !insideDebugOverrides(el)) {
                val src = attr(el, "src", namespaced = false)
                if (src != "system") out += Violation(Rule.USER_CA_OUTSIDE_DEBUG, "certificates src=$src")
            }
        }
    }

    private fun checkExtraction(rules: Element, out: MutableList<Violation>) {
        if (descendants(rules).any { it.tagName == "include" }) {
            out += Violation(Rule.EXTRACTION_INCLUDE, "<include> in data extraction rules")
        }
        for (section in listOf("cloud-backup", "device-transfer")) {
            val matches = children(rules, section)
            if (matches.isEmpty()) out += Violation(Rule.EXTRACTION_SECTION_MISSING, "<$section> missing")
            if (matches.size > 1) {
                out += Violation(Rule.EXTRACTION_SECTION_DUPLICATE, "<$section> appears ${matches.size} times")
            }
            for (el in matches) checkExcludes(el, "<$section>", Rule.EXTRACTION_EXCLUDE_MISSING, out)
        }
    }

    private fun checkFullBackup(rules: Element, out: MutableList<Violation>) {
        if (descendants(rules).any { it.tagName == "include" }) {
            out += Violation(Rule.FULL_BACKUP_INCLUDE, "<include> in full backup content")
        }
        checkExcludes(rules, "<full-backup-content>", Rule.FULL_BACKUP_EXCLUDE_MISSING, out)
    }

    private fun checkExcludes(section: Element, label: String, rule: Rule, out: MutableList<Violation>) {
        val excluded = descendants(section)
            .filter { it.tagName == "exclude" && attr(it, "path", namespaced = false) == "." }
            .mapNotNull { attr(it, "domain", namespaced = false) }
            .toSet()
        for (domain in DOMAINS - excluded) {
            out += Violation(rule, "$label lacks <exclude domain=\"$domain\" path=\".\"/>")
        }
    }

    private fun insideDebugOverrides(el: Element): Boolean {
        var n: Node? = el.parentNode
        while (n != null) {
            if (n is Element && n.tagName == "debug-overrides") return true
            n = n.parentNode
        }
        return false
    }

    private fun parse(file: File, out: MutableList<Violation>): Document? = try {
        val factory = DocumentBuilderFactory.newInstance().apply {
            isNamespaceAware = true
            isXIncludeAware = false
            isExpandEntityReferences = false
            setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true)
            setFeature("http://apache.org/xml/features/disallow-doctype-decl", true)
            setFeature("http://xml.org/sax/features/external-general-entities", false)
            setFeature("http://xml.org/sax/features/external-parameter-entities", false)
            setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false)
        }
        factory.newDocumentBuilder().parse(file)
    } catch (e: Exception) {
        out += Violation(Rule.XML_REJECTED, "${file.name}: ${e.javaClass.simpleName}")
        null
    }

    private fun children(parent: Element, tag: String): List<Element> =
        elements(parent).filter { it.tagName == tag }

    private fun elements(parent: Element): List<Element> =
        (0 until parent.childNodes.length).map { parent.childNodes.item(it) }.filterIsInstance<Element>()

    private fun descendants(parent: Element): List<Element> =
        elements(parent).flatMap { listOf(it) + descendants(it) }

    private fun attr(el: Element, name: String, namespaced: Boolean = true): String? {
        val v = if (namespaced) el.getAttributeNS(ANDROID_NS, name) else el.getAttribute(name)
        return v.takeIf { it.isNotEmpty() }
    }

    companion object {
        const val ANDROID_NS = "http://schemas.android.com/apk/res/android"
        val DOMAINS = listOf(
            "root", "file", "database", "sharedpref", "external",
            "device_root", "device_file", "device_database", "device_sharedpref",
        )

        /** Every `<variant>/process<Variant>Manifest/AndroidManifest.xml` under [mergedManifests]. */
        fun variants(mergedManifests: File): Map<String, File> =
            mergedManifests.listFiles { f -> f.isDirectory }.orEmpty().sortedBy { it.name }
                .associate { dir ->
                    dir.name to File(dir, "process${dir.name.replaceFirstChar { it.uppercase() }}Manifest/AndroidManifest.xml")
                }.filterValues { it.isFile }

        /** Every variant except debug is treated as a release build. */
        fun isRelease(variant: String) = variant != "debug"
    }
}
