package com.jaypetez.byrdman.core

actual fun <T, R> Collection<T>.parMap(f: (T) -> R): List<R> = parallelStream().map { f(it) }.toList()
