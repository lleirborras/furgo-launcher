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

/** Ids of caches cleared and of caches whose [TrimmableCache.clear] threw. */
data class TrimResult(val cleared: List<String>, val failed: List<String>)

/**
 * Registry of rebuildable caches and the policy mapping a trim level to what is cleared (REQ-SYS-040).
 * Registration is fail closed: persisted or non-rebuildable items, malformed or duplicate ids, and
 * registration past [MAX_CACHES] throw [IllegalArgumentException] or [IllegalStateException].
 * Any level that is not a known mild level (including unknown or negative values) clears every cache.
 */
class TrimPolicy {
    private val lock = Any()
    private class Entry(val id: String, val priority: TrimPriority, val cache: TrimmableCache)

    private val caches = LinkedHashMap<String, Entry>()

    fun register(cache: TrimmableCache) {
        val id = cache.id
        val priority = cache.priority
        require(ID.matches(id)) { "invalid cache id" }
        require(cache.rebuildable) { "only rebuildable items can be registered" }
        require(!cache.persisted) { "persisted state cannot be registered" }
        synchronized(lock) {
            require(id !in caches) { "cache id already registered" }
            check(caches.size < MAX_CACHES) { "too many caches registered" }
            caches[id] = Entry(id, priority, cache)
        }
    }

    fun unregister(id: String): Boolean = synchronized(lock) { caches.remove(id) != null }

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
                failed.add(entry.id)
            }
        }
        return TrimResult(cleared, failed)
    }

    companion object {
        const val MAX_CACHES: Int = 64
        const val MAX_ID_LENGTH: Int = 64
        private val ID = Regex("[a-z0-9][a-z0-9._-]{0,${MAX_ID_LENGTH - 1}}")
        private val MILD_LEVELS = setOf(TrimLevel.RUNNING_MODERATE, TrimLevel.RUNNING_LOW)
    }
}
