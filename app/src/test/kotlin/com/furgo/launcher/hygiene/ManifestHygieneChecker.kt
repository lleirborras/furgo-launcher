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
    PERMISSION_NOT_ALLOWED,
    PERMISSION_NAME_NOT_LITERAL,
    EXPORTED_COMPONENT_NOT_ALLOWED,
    ACCESSIBILITY_OR_DEVICE_ADMIN,
    NETWORK_CONFIG_DEBUG_RESOURCE,
    CERTIFICATE_TRANSPARENCY_DISABLED,
    BINDING_NOT_LITERAL,
    SYSTEM_BOUND_COMPONENT_NOT_ALLOWED,
    SHARED_USER_ID,
    PROVIDER_URI_GRANT,
    HOME_FILTER_NOT_PINNED,
}

/**
 * A reviewed component: `tag:android:name` plus the effective permission that guards reads and the
 * one that guards writes, each null for none. For every tag but `provider`, and for a provider with
 * only `android:permission`, read and write are the same permission: use the two-argument form. A
 * provider's effective read is `readPermission`, else `permission`, else the `<application>`
 * permission, and its effective write is `writePermission`, else `permission`, else the
 * `<application>` one (as the platform resolves them). The key is the ordered pair, so
 * `permission=P` (read and write guarded) is not `readPermission=P` alone (write unguarded), a
 * read/write swap is a different entry, and a ',' in a name cannot merge two permissions.
 */
data class AllowedComponent(val id: String, val read: String?, val write: String?) {
    constructor(id: String, permission: String?) : this(id, permission, permission)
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
class ManifestHygieneChecker(
    private val resources: XmlResources,
    private val srcRoot: File? = null,
    private val allowedComponents: Set<AllowedComponent> = ALLOWED_COMPONENTS,
) {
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
        for (name in listOf("sharedUserId", "sharedUserMaxSdkVersion")) {
            if (root.hasAttributeNS(ANDROID_NS, name)) out += Violation(Rule.SHARED_USER_ID, "<manifest> android:$name")
        }
        checkPermissions(root, packaged, out)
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
        checkComponents(app, packaged, out)
        val names = mutableSetOf<String>()
        resolve(app, "networkSecurityConfig", Rule.NETWORK_CONFIG_MISSING, names, out)
            .forEach { expectRoot(it, "network-security-config", out); checkNetwork(it, out) }
        for (name in names.toList()) checkDebugCompanion(name, out)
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
                val carried = a.getUserData(RES_ID) as? Long
                val owner = EXPECTED_IDS.entries.firstOrNull { it.value == carried }?.key
                if (owner != null && !(a.namespaceURI == ANDROID_NS && a.localName == owner)) {
                    out += Violation(
                        Rule.MANIFEST_ATTRIBUTE_ID_MISMATCH,
                        "attribute ${a.nodeName} on <${local(el)}> carries resource id 0x%08x reserved for android:$owner".format(carried),
                    )
                }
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

    /**
     * Every permission must be in [ALLOWED_PERMISSIONS] (architecture section 13), whichever library
     * merged it in. The named denylist rules stay for a precise message. In the packaged layer the
     * name must be a literal string: the platform drops a reference value, so the checked and the
     * shipped permission would differ.
     */
    private fun checkPermissions(root: Element, packaged: Boolean, out: MutableList<Violation>) {
        for (el in PERMISSION_TAGS.flatMap { children(root, it) }) {
            val node = el.getAttributeNodeNS(ANDROID_NS, "name")
            val name = node?.value?.takeIf { it.isNotEmpty() }
            if (node == null || name == null) {
                out += Violation(Rule.PERMISSION_NOT_ALLOWED, "<${local(el)}> has no android:name")
                continue
            }
            if (packaged && node.getUserData(STRING_ONLY) != true) {
                out += Violation(Rule.PERMISSION_NAME_NOT_LITERAL, "<${local(el)}> android:name is not a literal string ($name)")
                continue
            }
            val rule = when {
                name == "android.permission.RECORD_AUDIO" -> Rule.RECORD_AUDIO
                name == "android.permission.SYSTEM_ALERT_WINDOW" -> Rule.SYSTEM_ALERT_WINDOW
                name == "android.permission.RECEIVE_BOOT_COMPLETED" -> Rule.RECEIVE_BOOT_COMPLETED
                name == "android.permission.QUERY_ALL_PACKAGES" -> Rule.QUERY_ALL_PACKAGES
                name.startsWith("android.permission.FOREGROUND_SERVICE") -> Rule.FOREGROUND_SERVICE
                name !in ALLOWED_PERMISSIONS -> Rule.PERMISSION_NOT_ALLOWED
                else -> null
            }
            if (rule != null) out += Violation(rule, name)
        }
    }

    /** The home activity has exactly one intent filter (MAIN with HOME, DEFAULT and LAUNCHER, no data) and an empty task affinity. */
    private fun checkHomeFilters(el: Element, out: MutableList<Violation>) {
        val filters = children(el, "intent-filter")
        val actions = filters.flatMap { children(it, "action") }.map { attr(it, "name") }
        val categories = filters.flatMap { children(it, "category") }.map { attr(it, "name") }
        val data = filters.any { children(it, "data").isNotEmpty() }
        // attr() maps an empty value to null, so the attribute node tells "" apart from a missing attribute.
        val affinityNode = el.getAttributeNodeNS(ANDROID_NS, "taskAffinity")
        val affinity = affinityNode?.value
        val pinned = filters.size == 1 && actions == listOf("android.intent.action.MAIN") &&
            categories.toSet() == HOME_CATEGORIES && categories.size == HOME_CATEGORIES.size && !data && affinity == ""
        if (!pinned) {
            out += Violation(Rule.HOME_FILTER_NOT_PINNED, "$HOME_ID actions=$actions categories=$categories data=$data taskAffinity=$affinity")
        }
    }

    /**
     * A component is exported when `android:exported` is true, when it is absent on a component
     * with an intent filter, or when its value cannot be read as a boolean (fail closed). Each
     * exported component, and each one that carries a permission or a known system-binding action,
     * must match an entry of [allowedComponents] (architecture section 13). The permission is the
     * component's own, else the one on `<application>`, as the platform resolves it; an
     * `activity-alias` never inherits it. A provider has an effective read and an effective
     * write permission (see [AllowedComponent]); its entry carries both, as an ordered pair.
     * A provider with `grantUriPermissions` other than false, `<path-permission>` or
     * `<grant-uri-permission>` is rejected (PROVIDER_URI_GRANT) until those are modelled.
     * Accessibility and device admin are rejected even when not exported. A permission, action or
     * meta-data name that is a reference (or, packaged, not a literal string) fails closed.
     */
    private fun checkComponents(app: Element, packaged: Boolean, out: MutableList<Violation>) {
        var appPermission: String? = null
        app.getAttributeNodeNS(ANDROID_NS, "permission")?.let { node ->
            if (isLiteral(node, packaged)) appPermission = node.value.takeIf { it.isNotEmpty() }
            else out += Violation(Rule.BINDING_NOT_LITERAL, "application android:permission is not a literal (${node.value})")
        }
        for (tag in COMPONENT_TAGS) {
            for (el in children(app, tag)) {
                val name = attr(el, "name")
                val id = "$tag:${name ?: "(no android:name)"}"
                // A permission attribute that is present replaces the inherited value, even when empty (unguarded).
                fun effective(attrName: String): Pair<String?, String>? {
                    val node = el.getAttributeNodeNS(ANDROID_NS, attrName) ?: return null
                    if (isLiteral(node, packaged)) return node.value.takeIf { it.isNotEmpty() } to "own"
                    out += Violation(Rule.BINDING_NOT_LITERAL, "$id android:$attrName is not a literal (${node.value})")
                    return null to "own"
                }
                val inherited = (if (tag == "activity-alias") null else appPermission) to "inherited from <application>"
                val own = effective("permission")
                val read = (if (tag == "provider") effective("readPermission") else null) ?: own ?: inherited
                val write = (if (tag == "provider") effective("writePermission") else null) ?: own ?: inherited
                val perms = listOfNotNull(read.first, write.first).distinct()
                val key = perms.takeIf { it.isNotEmpty() }
                val actions = mutableSetOf<String>()
                for (action in descendants(el).filter { local(it) == "action" }) {
                    val node = action.getAttributeNodeNS(ANDROID_NS, "name") ?: continue
                    if (isLiteral(node, packaged)) actions += node.value
                    else out += Violation(Rule.BINDING_NOT_LITERAL, "$id action name is not a literal (${node.value})")
                }
                val privileged = perms.any { it in PRIVILEGED_BINDINGS } || actions.any { it in PRIVILEGED_ACTIONS }
                val allowed = name != null && AllowedComponent(id, read.first, write.first) in allowedComponents
                val boundAction = actions.firstOrNull { it in BOUND_ACTIONS }
                if (privileged) {
                    out += Violation(Rule.ACCESSIBILITY_OR_DEVICE_ADMIN, id)
                } else if ((key != null || boundAction != null) && !allowed) {
                    val entry = if (read.first == write.first) "AllowedComponent(id, permission)"
                    else "AllowedComponent($id, ${quoted(read.first)}, ${quoted(write.first)})"
                    val what = if (key != null) describe(read, write) else "permission=none (system-binding action $boundAction)"
                    out += Violation(
                        Rule.SYSTEM_BOUND_COMPONENT_NOT_ALLOWED,
                        "$id $what; add a reviewed $entry to ALLOWED_COMPONENTS",
                    )
                }
                if (tag == "provider") {
                    val grant = el.getAttributeNodeNS(ANDROID_NS, "grantUriPermissions")
                    if (grant != null && flag(el, ANDROID_NS, "grantUriPermissions")?.trim()?.lowercase() != "false") {
                        out += Violation(Rule.PROVIDER_URI_GRANT, "$id android:grantUriPermissions (${grant.value})$URI_GRANT_NEXT_STEP")
                    }
                    for (child in listOf("path-permission", "grant-uri-permission")) {
                        if (descendants(el).any { local(it) == child }) {
                            out += Violation(Rule.PROVIDER_URI_GRANT, "$id <$child>$URI_GRANT_NEXT_STEP")
                        }
                    }
                }
                if (isExported(el, tag) && !allowed) {
                    out += Violation(Rule.EXPORTED_COMPONENT_NOT_ALLOWED, id)
                }
                if (id == HOME_ID) checkHomeFilters(el, out)
            }
        }
        for (meta in descendants(app).filter { local(it) == "meta-data" }) {
            val node = meta.getAttributeNodeNS(ANDROID_NS, "name") ?: continue
            if (!isLiteral(node, packaged)) {
                out += Violation(Rule.BINDING_NOT_LITERAL, "meta-data android:name is not a literal (${node.value})")
            } else if (node.value in PRIVILEGED_META) {
                out += Violation(Rule.ACCESSIBILITY_OR_DEVICE_ADMIN, "meta-data:${node.value}")
            }
        }
    }

    private fun quoted(permission: String?) = permission?.let { "\"$it\"" } ?: "null"

    private fun describe(read: Pair<String?, String>, write: Pair<String?, String>): String {
        fun part(p: Pair<String?, String>) = p.first?.let { "$it (${p.second})" } ?: "none"
        return if (read == write) "permission=${part(read)}" else "read=${part(read)}, write=${part(write)}"
    }

    /** A leading '@', '?' or whitespace may be a reference the platform trims and resolves: fail closed. */
    private fun isLiteral(node: Node, packaged: Boolean): Boolean =
        node.nodeValue.firstOrNull()?.let { it == '@' || it == '?' || it.isWhitespace() } != true && (!packaged || node.getUserData(STRING_ONLY) == true)

    private fun isExported(el: Element, tag: String): Boolean {
        val raw = flag(el, ANDROID_NS, "exported")
        return when (raw?.trim()?.lowercase()) {
            "true" -> true
            "false" -> false
            null -> el.hasAttributeNS(ANDROID_NS, "exported") ||
                (tag != "provider" && children(el, "intent-filter").isNotEmpty())
            else -> true
        }
    }

    /** The platform loads `<config>_debug.xml` for a debuggable app when the main config has no debug-overrides. */
    private fun checkDebugCompanion(configName: String, out: MutableList<Violation>) {
        val companion = "${configName}_debug"
        if (resources.resolve("@xml/$companion", mutableListOf()) != null) {
            out += Violation(Rule.NETWORK_CONFIG_DEBUG_RESOURCE, "@xml/$companion exists next to @xml/$configName")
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
            if (local(el) == "certificateTransparency" && !insideDebugOverrides(el) && flag(el, null, "enabled") != "true") {
                out += Violation(Rule.CERTIFICATE_TRANSPARENCY_DISABLED, "certificateTransparency enabled is ${flag(el, null, "enabled")}")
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
        const val URI_GRANT_NEXT_STEP =
            "; URI grants are not modelled yet (see docs/dev-setup.md): extend the checker and allowlist before adding this provider"
        const val STRING_ONLY = "hygiene.stringOnly"
        const val RES_ID = "hygiene.resId"

        /** Framework resource ids of the manifest attributes the checker reads; read from real aapt2 output. */
        val EXPECTED_IDS: Map<String, Long> = mapOf(
            "name" to 0x01010003L,
            "permission" to 0x01010006L,
            "readPermission" to 0x01010007L,
            "grantUriPermissions" to 0x0101001bL,
            "writePermission" to 0x01010008L,
            "exported" to 0x01010010L,
            "sharedUserId" to 0x0101000bL,
            "sharedUserMaxSdkVersion" to 0x0101064dL,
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
        val PERMISSION_TAGS = listOf("uses-permission", "uses-permission-sdk-23", "uses-permission-sdk-m")

        /**
         * Architecture section 13. The location and WRITE_SETTINGS entries are justified by that
         * section only; an ADR or tracking task is needed before any of them lands in
         * `src/main/AndroidManifest.xml`. INTERNET and REQUEST_INSTALL_PACKAGES wait for ADR-0014.
         */
        val ALLOWED_PERMISSIONS = setOf(
            "android.permission.ACCESS_FINE_LOCATION",
            "android.permission.ACCESS_COARSE_LOCATION",
            "android.permission.BIND_APPWIDGET",
            "android.permission.WRITE_SETTINGS",
        )
        val COMPONENT_TAGS = listOf("activity", "activity-alias", "service", "receiver", "provider")

        /**
         * Components architecture section 13 lets be exported or system-bound: the home activity.
         * Add, when ADR-0006 lands, the notification listener, each with the
         * permission it must carry.
         */
        const val HOME_ID = "activity:com.furgo.launcher.ui.home.HomeActivity"
        val HOME_CATEGORIES = setOf(
            "android.intent.category.HOME",
            "android.intent.category.DEFAULT",
            "android.intent.category.LAUNCHER",
        )
        val ALLOWED_COMPONENTS: Set<AllowedComponent> = setOf(AllowedComponent(HOME_ID, null))
        val PRIVILEGED_BINDINGS = setOf("android.permission.BIND_ACCESSIBILITY_SERVICE", "android.permission.BIND_DEVICE_ADMIN")
        val PRIVILEGED_ACTIONS = setOf("android.accessibilityservice.AccessibilityService", "android.app.action.DEVICE_ADMIN_ENABLED")
        val PRIVILEGED_META = setOf("android.accessibilityservice", "android.app.device_admin")
        val BOUND_ACTIONS = setOf(
            "android.service.notification.NotificationListenerService",
            "android.view.InputMethod",
            "android.service.dreams.DreamService",
            "android.service.wallpaper.WallpaperService",
            "android.service.quicksettings.action.QS_TILE",
            "android.telecom.InCallService",
            "android.telecom.ConnectionService",
            "android.service.autofill.AutofillService",
            "android.service.voice.VoiceInteractionService",
            "android.speech.RecognitionService",
            "android.media.browse.MediaBrowserService",
            "android.printservice.PrintService",
            "android.service.carrier.CarrierService",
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
