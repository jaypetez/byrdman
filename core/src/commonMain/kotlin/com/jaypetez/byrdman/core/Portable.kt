package com.jaypetez.byrdman.core

// Common-Kotlin stand-ins for the JVM-only calls :core used before it was multiplatform (#28),
// each giving exactly what the JVM call gave.

/** `Math.floorMod`: the remainder takes the divisor's sign, so it is in 0 until [y] for a positive [y]. */
internal fun floorMod(x: Int, y: Int): Int = x.mod(y)

internal fun floorMod(x: Long, y: Long): Long = x.mod(y)

/**
 * This map as `toSortedMap().toString()` printed it on the JVM: `{1=a, 5=b}`, keys ascending.
 * [Game.fingerprint] prints maps this way, so the text (and every ghost stamp) is unchanged.
 */
internal fun <V> Map<Int, V>.sortedText(): String =
    entries.sortedBy { it.key }.joinToString(", ", "{", "}") { "${it.key}=${it.value}" }
