package com.jaypetez.byrdman

actual fun <K : Any, V : Any> sharedMap(): MutableMap<K, V> = java.util.concurrent.ConcurrentHashMap()
