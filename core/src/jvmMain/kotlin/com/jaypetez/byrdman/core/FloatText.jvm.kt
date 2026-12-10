package com.jaypetez.byrdman.core

/** The JVM and Android print with their own `Float.toString`: see [text]. */
internal actual fun floatText(f: Float): String = f.toString()
