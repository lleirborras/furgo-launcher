package com.furgo.launcher.core.common

/** Builds a string from code points, so test sources hold no literal invisible or look-alike characters. */
fun u(vararg codePoints: Int): String = buildString { codePoints.forEach { appendCodePoint(it) } }
