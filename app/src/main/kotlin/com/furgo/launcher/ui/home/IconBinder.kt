package com.furgo.launcher.ui.home

/** Something an icon is shown on; [key] is the icon it currently wants, so a recycled target is not overwritten. */
interface IconTarget<B : Any> {
    var key: String?
    fun showPlaceholder()
    fun show(icon: B)
}

/**
 * Binds icons to targets: cache hit shows at once, a miss shows the placeholder and decodes in the background.
 * Every target bound to a key that is already being decoded waits for that one decode. Call [bind] on the main
 * thread only; [execute] runs work off it and [postMain] returns to it. A failed decode leaves the placeholders
 * and clears the entry so a later bind retries.
 */
class IconBinder<B : Any>(
    private val lookup: (String) -> B?,
    private val store: (String, B) -> Unit,
    private val decode: (String) -> B?,
    private val execute: (() -> Unit) -> Unit,
    private val postMain: (() -> Unit) -> Unit,
) {
    private val waiting = HashMap<String, MutableList<IconTarget<B>>>()

    fun bind(target: IconTarget<B>, key: String) {
        target.key = key
        val hit = lookup(key)
        if (hit != null) {
            target.show(hit)
            return
        }
        target.showPlaceholder()
        val queue = waiting[key]
        if (queue != null) {
            queue += target
            return
        }
        waiting[key] = mutableListOf(target)
        execute {
            // A malformed vendor icon must never crash the launcher: keep the placeholder on any failure.
            val icon = runCatching { decode(key) }.getOrNull()
            postMain {
                val targets = waiting.remove(key).orEmpty()
                if (icon != null) {
                    store(key, icon)
                    targets.forEach { if (it.key == key) it.show(icon) }
                }
            }
        }
    }
}
