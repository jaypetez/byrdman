package com.jaypetez.byrdman.core

/** iOS prints with [FloatText], the JVM's `Float.toString` rules: see [text]. */
internal actual fun floatText(f: Float): String = FloatText.of(f)
