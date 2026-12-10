package com.jaypetez.byrdman

/**
 * A map that one thread writes while another reads: what the renderer draws, for the device tests to
 * read from their own thread (#30). The JVM's `ConcurrentHashMap` on Android; a plain map on iOS,
 * where nothing reads it from another thread.
 */
expect fun <K : Any, V : Any> sharedMap(): MutableMap<K, V>
