package com.furgo.launcher.core.system.memory

/** Trim levels as integers, equal to the platform `ComponentCallbacks2` values so one forwarding line suffices. */
object TrimLevel {
    const val RUNNING_MODERATE: Int = 5
    const val RUNNING_LOW: Int = 10
    const val RUNNING_CRITICAL: Int = 15
    const val UI_HIDDEN: Int = 20
    const val BACKGROUND: Int = 40
    const val MODERATE: Int = 60
    const val COMPLETE: Int = 80
}

/** Which caches go first. Under mild pressure only [EVICT_FIRST] caches are cleared. */
enum class TrimPriority { EVICT_FIRST, EVICT_LATE }

/**
 * Something the launcher can rebuild from persisted state. Both flags have no default: an item must
 * state them, and registration rejects anything not [rebuildable] or that is [persisted].
 * [id] and [priority] are read once at registration; later changes are ignored.
 *
 * [clear] may only drop in-memory references. It must never touch disk, DataStore, a database or
 * SharedPreferences. It must be quick, non-blocking and thread-safe: [TrimPolicy.onTrim] may run
 * concurrently with other trims and with registration.
 */
interface TrimmableCache {
    val id: String
    val rebuildable: Boolean
    val persisted: Boolean
    val priority: TrimPriority
    fun clear()
}

/** Returned by registration. Unregisters exactly the registration that issued it. */
interface TrimRegistration {
    /** True when this registration was still in place. A later registration under the same id is untouched. */
    fun unregister(): Boolean
}

/** Ids of caches cleared and of caches whose [TrimmableCache.clear] threw. */
data class TrimResult(val cleared: List<String>, val failed: List<String>)

/**
 * Registry of rebuildable caches and the policy mapping a trim level to what is cleared (REQ-SYS-040).
 * Registration is fail closed: persisted or non-rebuildable items, malformed or duplicate ids, and
 * registration past [MAX_CACHES] throw [IllegalArgumentException] or [IllegalStateException].
 * Any level that is not a known mild level (including unknown or negative values) clears every cache.
 *
 * Ids starting with [CORE_PREFIX] are reserved: only [registerCore] accepts them, and [register] rejects them.
 *
 * A [VirtualMachineError] from a cache aborts the trim and is rethrown: caches after it are not cleared
 * and the result is lost. The policy stays usable and the next trim runs normally.
 */
class TrimPolicy {
    private val lock = Any()
    private class Entry(val id: String, val priority: TrimPriority, val cache: TrimmableCache)

    private val caches = LinkedHashMap<String, Entry>()

    /** Registers a cache whose id is outside the reserved [CORE_PREFIX] namespace. */
    fun register(cache: TrimmableCache): TrimRegistration = add(cache, core = false)

    /**
     * Registers a launcher-core cache; the id must start with [CORE_PREFIX]. Only the composition root
     * calls this; plugin code reaches the policy only through the plugin host. Kotlin `internal` is
     * module-wide and would not restrict it here, so the rule is by convention. [register] rejects the
     * prefix, so a core id cannot be squatted, and a duplicate id fails visibly with
     * [IllegalArgumentException].
     */
    fun registerCore(cache: TrimmableCache): TrimRegistration = add(cache, core = true)

    private fun add(cache: TrimmableCache, core: Boolean): TrimRegistration {
        val id = cache.id
        val priority = cache.priority
        require(ID.matches(id)) { "invalid cache id" }
        require(id.startsWith(CORE_PREFIX) == core) {
            if (core) "core caches use the reserved id prefix" else "id prefix is reserved for core caches"
        }
        require(cache.rebuildable) { "only rebuildable items can be registered" }
        require(!cache.persisted) { "persisted state cannot be registered" }
        val entry = Entry(id, priority, cache)
        synchronized(lock) {
            require(id !in caches) { "cache id already registered" }
            check(caches.size < MAX_CACHES) { "too many caches registered" }
            caches[id] = entry
        }
        return object : TrimRegistration {
            override fun unregister(): Boolean = synchronized(lock) {
                if (caches[id] === entry) {
                    caches.remove(id)
                    true
                } else {
                    false
                }
            }
        }
    }

    fun registeredIds(): List<String> = synchronized(lock) { caches.keys.toList() }

    /** Clears the caches the policy selects for [level]. One failing cache does not stop the others. */
    fun onTrim(level: Int): TrimResult {
        val all = level !in MILD_LEVELS
        val targets = synchronized(lock) {
            caches.values.filter { all || it.priority == TrimPriority.EVICT_FIRST }
        }
        val cleared = ArrayList<String>()
        val failed = ArrayList<String>()
        for (entry in targets) {
            try {
                entry.cache.clear()
                cleared.add(entry.id)
            } catch (e: VirtualMachineError) {
                throw e
            } catch (e: Throwable) {
                if (e is InterruptedException) Thread.currentThread().interrupt()
                failed.add(entry.id)
            }
        }
        return TrimResult(cleared, failed)
    }

    companion object {
        const val MAX_CACHES: Int = 64
        const val CORE_PREFIX: String = "core."
        const val MAX_ID_LENGTH: Int = 64
        private val ID = Regex("[a-z0-9][a-z0-9._-]{0,${MAX_ID_LENGTH - 1}}")
        private val MILD_LEVELS = setOf(TrimLevel.RUNNING_MODERATE, TrimLevel.RUNNING_LOW)
    }
}
