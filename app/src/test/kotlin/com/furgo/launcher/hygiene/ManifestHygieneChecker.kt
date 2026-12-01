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
    QUERY_ALL_PACKAGES,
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
    RESOURCE_UNRESOLVED,
    EXTRACTION_SECTION_UNKNOWN,
    XML_FOREIGN_NAMESPACE,
    XML_ROOT_UNEXPECTED,
    ANDROID_NS_ATTRIBUTE,
    OVERLAYABLE_RESOURCE,
    MANIFEST_FOREIGN_NAMESPACE_ATTRIBUTE,
    MANIFEST_ATTRIBUTE_ID_MISMATCH,
}

data class Violation(val rule: Rule, val detail: String)

/**
 * Checks one merged manifest plus the xml resources it references (ADR-0003 points 2a and 4).
 * The referenced xml files come from [resources] (the packaged resources in the real build). When
 * [srcRoot] is given, a second layer flags any other source set or qualifier dir
 * (`src/SET/res/xmlQUALIFIER`, except `src/main/res/xml`) holding a file with a referenced name, and
 * any `src/SET/res/values*` item of type xml with a referenced name. The `test` and `androidTest`
 * source sets are not shipped and are skipped.
 */
class ManifestHygieneChecker(private val resources: XmlResources, private val srcRoot: File? = null) {
    constructor(xmlDirs: List<File>, srcRoot: File? = null) : this(DirResources(xmlDirs), srcRoot)

    /** Checks a merged manifest given as text, then scans the source sets. */
    fun check(manifest: File, release: Boolean): List<Violation> {
        val out = mutableListOf<Violation>()
        val root = parse(manifest, out)?.documentElement ?: return out
        checkRoot(root, release, out, packaged = false)?.let { checkShadows(it, out) }
        return out
    }

    /** Checks the `AndroidManifest.xml` decoded from the packaged `.ap_` (what the APK carries). */
    fun checkPackaged(decode: () -> Element, release: Boolean): List<Violation> {
        val out = mutableListOf<Violation>()
        val root = try {
            decode()
        } catch (e: Exception) {
            out += Violation(Rule.XML_REJECTED, "packaged AndroidManifest.xml: ${e.javaClass.simpleName}: ${e.message}")
            return out
        }
        checkRoot(root, release, out, packaged = true)
        return out
    }

    /** Returns the referenced resource names, or null when there is no `<application>`. */
    private fun checkRoot(root: Element, release: Boolean, out: MutableList<Violation>, packaged: Boolean): Set<String>? {
        checkManifestNamespaces(root, packaged, out)
        if (packaged) checkAttributeIds(root, out)
        checkPermissions(root, out)
        val app = children(root, "application").singleOrNull()
        if (app == null) {
            out += Violation(Rule.ALLOW_BACKUP, "no <application> element")
            return null
        }
        if (flag(app, ANDROID_NS, "allowBackup") != "false") {
            out += Violation(Rule.ALLOW_BACKUP, "android:allowBackup is ${flag(app, ANDROID_NS, "allowBackup")}")
        }
        if (flag(app, ANDROID_NS, "usesCleartextTraffic") != "false") {
            out += Violation(
                Rule.CLEARTEXT_MANIFEST,
                "android:usesCleartextTraffic is ${flag(app, ANDROID_NS, "usesCleartextTraffic")}",
            )
        }
        if (release && app.hasAttributeNS(ANDROID_NS, "debuggable") && flag(app, ANDROID_NS, "debuggable") != "false") {
            out += Violation(Rule.DEBUGGABLE_RELEASE, "release manifest sets android:debuggable=${flag(app, ANDROID_NS, "debuggable")}")
        }
        val names = mutableSetOf<String>()
        resolve(app, "networkSecurityConfig", Rule.NETWORK_CONFIG_MISSING, names, out)
            .forEach { expectRoot(it, "network-security-config", out); checkNetwork(it, out) }
        resolve(app, "dataExtractionRules", Rule.BACKUP_FILE_MISSING, names, out)
            .forEach { expectRoot(it, "data-extraction-rules", out); checkExtraction(it, out) }
        resolve(app, "fullBackupContent", Rule.BACKUP_FILE_MISSING, names, out)
            .forEach { expectRoot(it, "full-backup-content", out); checkFullBackup(it, out) }
        return names
    }

    /**
     * The platform links a manifest attribute by resource id, so an attribute in another namespace
     * (for example `.../apk/prv/res/android`) can stand in for an android one that the checker reads
     * by name. Only the android namespace may be used; `tools` is allowed only in the merged text,
     * where the merger has not yet stripped it.
     */
    private fun checkManifestNamespaces(root: Element, packaged: Boolean, out: MutableList<Violation>) {
        for (el in listOf(root) + descendants(root)) {
            if (el.namespaceURI != null) {
                out += Violation(Rule.MANIFEST_FOREIGN_NAMESPACE_ATTRIBUTE, "manifest element ${el.tagName} in ${el.namespaceURI}")
            }
            for (i in 0 until el.attributes.length) {
                val a = el.attributes.item(i)
                val ns = a.namespaceURI
                val allowed = ns == null || ns == XMLNS_NS || ns == ANDROID_NS || (ns == TOOLS_NS && !packaged)
                if (!allowed) {
                    out += Violation(Rule.MANIFEST_FOREIGN_NAMESPACE_ATTRIBUTE, "manifest attribute ${a.nodeName} in $ns on <${local(el)}>")
                }
            }
        }
    }

    /** Packaged manifest only: no two attributes may share a resource id, and read ones must carry theirs. */
    private fun checkAttributeIds(root: Element, out: MutableList<Violation>) {
        for (el in listOf(root) + descendants(root)) {
            val withIds = (0 until el.attributes.length).map { el.attributes.item(it) }
                .mapNotNull { a -> (a.getUserData(RES_ID) as? Long)?.let { a to it } }
            for ((id, group) in withIds.groupBy { it.second }) {
                if (group.size > 1) {
                    out += Violation(
                        Rule.MANIFEST_ATTRIBUTE_ID_MISMATCH,
                        "attributes ${group.joinToString { it.first.nodeName }} on <${local(el)}> share resource id 0x%08x".format(id),
                    )
                }
            }
            for (i in 0 until el.attributes.length) {
                val a = el.attributes.item(i)
                val expected = EXPECTED_IDS[a.localName ?: continue]
                if (a.namespaceURI == ANDROID_NS && expected != null && a.getUserData(RES_ID) != expected) {
                    out += Violation(
                        Rule.MANIFEST_ATTRIBUTE_ID_MISMATCH,
                        "android:${a.localName} has resource id ${a.getUserData(RES_ID)}, expected $expected",
                    )
                }
            }
        }
    }

    private fun checkPermissions(root: Element, out: MutableList<Violation>) {
        val names = children(root, "uses-permission") + children(root, "uses-permission-sdk-23")
        for (name in names.mapNotNull { attr(it, "name") }) {
            val rule = when {
                name == "android.permission.RECORD_AUDIO" -> Rule.RECORD_AUDIO
                name == "android.permission.SYSTEM_ALERT_WINDOW" -> Rule.SYSTEM_ALERT_WINDOW
                name == "android.permission.RECEIVE_BOOT_COMPLETED" -> Rule.RECEIVE_BOOT_COMPLETED
                name == "android.permission.QUERY_ALL_PACKAGES" -> Rule.QUERY_ALL_PACKAGES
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
    ): List<Element> {
        val ref = attr(app, attrName)
        if (ref == null || !(ref.startsWith("@xml/") || ref.startsWith("@0x"))) {
            out += Violation(missing, "android:$attrName is not an xml resource reference ($ref)")
            return emptyList()
        }
        val resolution = resources.resolve(ref, out)
        if (resolution == null) out += Violation(missing, "android:$attrName -> $ref has no file")
        ref.takeIf { it.startsWith("@xml/") }?.let { names += it.removePrefix("@xml/") }
        resolution?.let { names += it.name }
        val docs = resolution?.docs.orEmpty()
        docs.forEach { checkNamespaces(it, out) }
        return docs
    }

    private fun checkShadows(names: Set<String>, out: MutableList<Violation>) {
        val src = srcRoot?.takeIf { it.isDirectory } ?: return
        val sets = src.listFiles { f -> f.isDirectory && f.name !in NOT_SHIPPED }.orEmpty().sortedBy { it.name }
        for (set in sets) {
            val res = File(set, "res")
            for (dir in res.listFiles { f -> f.isDirectory }.orEmpty().sortedBy { it.name }) {
                if (dir.name.startsWith("xml") && !(set.name == "main" && dir.name == "xml")) {
                    for (name in names) {
                        if (File(dir, "$name.xml").exists()) {
                            out += Violation(Rule.SHADOWED_XML_RESOURCE, "${set.name}/res/${dir.name}/$name.xml")
                        }
                    }
                }
                if (dir.name.startsWith("values")) {
                    for (file in dir.listFiles { f -> f.isFile && f.name.endsWith(".xml") }.orEmpty()) {
                        val root = SafeXml.parse(file, out)?.documentElement ?: continue
                        for (el in descendants(root)) {
                            val named = el.getAttribute("name") in names
                            if (named && (el.getAttribute("type") == "xml" || local(el) == "xml")) {
                                out += Violation(
                                    Rule.SHADOWED_XML_RESOURCE,
                                    "${set.name}/res/${dir.name}/${file.name}: xml ${el.getAttribute("name")}",
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    private fun checkNamespaces(root: Element, out: MutableList<Violation>) {
        for (el in listOf(root) + descendants(root)) {
            if (el.namespaceURI != null) {
                out += Violation(Rule.XML_FOREIGN_NAMESPACE, "element ${el.tagName} in ${el.namespaceURI}")
            }
            for (i in 0 until el.attributes.length) {
                val a = el.attributes.item(i)
                val ns = a.namespaceURI
                if (ns == XMLNS_NS) {
                    if (a.nodeValue != ANDROID_NS && a.nodeValue != TOOLS_NS) {
                        out += Violation(Rule.XML_FOREIGN_NAMESPACE, "declaration ${a.nodeName}=${a.nodeValue}")
                    }
                } else if (ns == ANDROID_NS) {
                    out += Violation(Rule.ANDROID_NS_ATTRIBUTE, "android-namespace attribute ${a.nodeName} on <${local(el)}>")
                } else if (ns != null) {
                    out += Violation(Rule.XML_FOREIGN_NAMESPACE, "attribute ${a.nodeName} in $ns")
                }
            }
        }
    }

    private fun local(el: Node): String = el.localName ?: el.nodeName

    private fun expectRoot(root: Element, name: String, out: MutableList<Violation>) {
        if (local(root) != name || root.namespaceURI != null) {
            out += Violation(Rule.XML_ROOT_UNEXPECTED, "root is <${root.tagName}> in ${root.namespaceURI}, expected <$name>")
        }
    }

    private fun checkNetwork(config: Element, out: MutableList<Violation>) {
        val base = children(config, "base-config").firstOrNull()
        if (base == null || flag(base, null, "cleartextTrafficPermitted") != "false") {
            out += Violation(Rule.CLEARTEXT_CONFIG, "base-config lacks cleartextTrafficPermitted=\"false\"")
        }
        for (el in descendants(config)) {
            if (local(el) in setOf("base-config", "domain-config") &&
                el.hasAttributeNS(null, "cleartextTrafficPermitted") &&
                flag(el, null, "cleartextTrafficPermitted") != "false"
            ) {
                out += Violation(Rule.CLEARTEXT_CONFIG, "<${local(el)}> cleartextTrafficPermitted is not false")
            }
            if (local(el) == "certificates" && !insideDebugOverrides(el)) {
                val src = plain(el, "src")
                if (src != "system") out += Violation(Rule.USER_CA_OUTSIDE_DEBUG, "certificates src=$src")
            }
        }
    }

    private fun checkExtraction(rules: Element, out: MutableList<Violation>) {
        for (child in elements(rules)) {
            if (local(child) !in setOf("cloud-backup", "device-transfer")) {
                out += Violation(Rule.EXTRACTION_SECTION_UNKNOWN, "unexpected <${local(child)}> section")
            }
        }
        if (descendants(rules).any { local(it) == "include" }) {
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
        if (descendants(rules).any { local(it) == "include" }) {
            out += Violation(Rule.FULL_BACKUP_INCLUDE, "<include> in full backup content")
        }
        checkExcludes(rules, "<full-backup-content>", Rule.FULL_BACKUP_EXCLUDE_MISSING, out)
    }

    private fun checkExcludes(section: Element, label: String, rule: Rule, out: MutableList<Violation>) {
        val excluded = descendants(section)
            .filter { local(it) == "exclude" && plain(it, "path") == "." }
            .mapNotNull { plain(it, "domain") }
            .toSet()
        for (domain in DOMAINS - excluded) {
            out += Violation(rule, "$label lacks <exclude domain=\"$domain\" path=\".\"/>")
        }
    }

    private fun insideDebugOverrides(el: Element): Boolean {
        var n: Node? = el.parentNode
        while (n != null) {
            if (n is Element && local(n) == "debug-overrides") return true
            n = n.parentNode
        }
        return false
    }

    private fun parse(file: File, out: MutableList<Violation>): Document? = SafeXml.parse(file, out)

    private fun children(parent: Element, tag: String): List<Element> =
        elements(parent).filter { local(it) == tag }

    private fun elements(parent: Element): List<Element> =
        (0 until parent.childNodes.length).map { parent.childNodes.item(it) }.filterIsInstance<Element>()

    private fun descendants(parent: Element): List<Element> =
        elements(parent).flatMap { listOf(it) + descendants(it) }

    /** An android-namespace attribute. */
    private fun attr(el: Element, name: String): String? =
        el.getAttributeNS(ANDROID_NS, name).takeIf { it.isNotEmpty() }

    /** A no-namespace attribute, the only kind the platform reads from the rule files. */
    private fun plain(el: Element, name: String): String? =
        el.getAttributeNS(null, name).takeIf { it.isNotEmpty() }

    /**
     * A boolean attribute. From the packaged resources, an attribute that is only a string (no
     * compiled boolean) is ignored by the platform, so it reads as `<string:...>` and never as `false`.
     */
    private fun flag(el: Element, ns: String?, name: String): String? {
        val a = el.getAttributeNodeNS(ns, name) ?: return null
        if (a.getUserData(STRING_ONLY) == true) return "<string:${a.value}>"
        return a.value.takeIf { it.isNotEmpty() }
    }

    companion object {
        const val ANDROID_NS = "http://schemas.android.com/apk/res/android"
        const val STRING_ONLY = "hygiene.stringOnly"
        const val RES_ID = "hygiene.resId"

        /** Framework resource ids of the manifest attributes the checker reads; read from real aapt2 output. */
        val EXPECTED_IDS: Map<String, Long> = mapOf(
            "debuggable" to 0x0101000fL,
            "allowBackup" to 0x01010280L,
            "usesCleartextTraffic" to 0x010104ecL,
            "networkSecurityConfig" to 0x01010527L,
            "dataExtractionRules" to 0x0101063eL,
            "fullBackupContent" to 0x010104ebL,
        )
        const val TOOLS_NS = "http://schemas.android.com/tools"
        const val XMLNS_NS = "http://www.w3.org/2000/xmlns/"
        val DOMAINS = listOf(
            "root", "file", "database", "sharedpref", "external",
            "device_root", "device_file", "device_database", "device_sharedpref",
        )
        val NOT_SHIPPED = setOf("test", "androidTest")
    }
}

object SafeXml {
    /** Parses [file] with DOCTYPE, external entities and XInclude off; a failure becomes XML_REJECTED. */
    fun parse(file: File, out: MutableList<Violation>): Document? = try {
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
}
