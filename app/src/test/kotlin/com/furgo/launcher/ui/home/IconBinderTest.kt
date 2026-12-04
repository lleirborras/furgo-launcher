package com.furgo.launcher.ui.home

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class IconBinderTest {
    private class Target : IconTarget<String> {
        override var key: String? = null
        var shown: String? = null
        val history = mutableListOf<String>()
        var placeholders = 0
        override fun showPlaceholder() { placeholders++ }
        override fun show(icon: String) { shown = icon; history += icon }
    }

    private val cache = HashMap<String, String>()
    private val background = ArrayDeque<() -> Unit>()
    private val mainQueue = ArrayDeque<() -> Unit>()
    private var decodes = 0
    private var fail = false

    private val binder = IconBinder<String>(
        lookup = { cache[it] },
        store = { k, v -> cache[k] = v },
        decode = { k -> decodes++; if (fail) error("bad icon") else "icon:$k" },
        execute = { background += it },
        postMain = { mainQueue += it },
    )

    private fun run() {
        while (background.isNotEmpty()) background.removeFirst()()
        while (mainQueue.isNotEmpty()) mainQueue.removeFirst()()
    }

    @Test fun twoTargetsOnOneKeyShareOneDecodeAndBothReceiveTheIcon() {
        val a = Target()
        val b = Target()
        binder.bind(a, "k")
        binder.bind(b, "k")
        assertEquals(1, a.placeholders)
        assertEquals(1, b.placeholders)
        run()
        assertEquals(1, decodes)
        assertEquals("icon:k", a.shown)
        assertEquals("icon:k", b.shown)
    }

    @Test fun failedDecodeKeepsPlaceholdersAndALaterBindRetries() {
        val a = Target()
        fail = true
        binder.bind(a, "k")
        run()
        assertNull(a.shown)
        fail = false
        val b = Target()
        binder.bind(b, "k")
        run()
        assertEquals(2, decodes)
        assertEquals("icon:k", b.shown)
    }

    @Test fun targetReboundToAnotherKeyIsNotUpdated() {
        val a = Target()
        binder.bind(a, "k")
        binder.bind(a, "other")
        run()
        assertEquals(listOf("icon:other"), a.history)
    }

    @Test fun cachedIconShowsAtOnceWithoutDecoding() {
        cache["k"] = "cached"
        val a = Target()
        binder.bind(a, "k")
        assertEquals("cached", a.shown)
        assertEquals(0, decodes)
    }
}
