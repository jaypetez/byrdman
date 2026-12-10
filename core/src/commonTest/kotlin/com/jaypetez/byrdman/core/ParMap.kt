package com.jaypetez.byrdman.core

/**
 * [map] over every element, on several threads where the platform has them: the JVM runs the
 * content checks (every stage, every pair of chunks) in parallel as they always ran, iOS one by one.
 * The results keep the elements' order.
 */
expect fun <T, R> Collection<T>.parMap(f: (T) -> R): List<R>
