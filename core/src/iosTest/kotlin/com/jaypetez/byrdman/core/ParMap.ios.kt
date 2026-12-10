package com.jaypetez.byrdman.core

actual fun <T, R> Collection<T>.parMap(f: (T) -> R): List<R> = map(f)
