@file:OptIn(ExperimentalMultiplatform::class)

package com.jaypetez.byrdman

/**
 * `@Synchronized` on the JVM (Android), where [TouchInput] and the audio focus are called from the UI
 * thread, the game thread and listeners at once; nothing on other platforms (#29). Kotlin keeps
 * `kotlin.jvm.Synchronized` out of common code, because a method lock has no meaning on Kotlin/Native,
 * so this is the optional expectation its deprecation message asks for. On iOS a class that carries it
 * is not thread-safe: call it from one thread (the iOS input batch, #37, decides how).
 */
@OptionalExpectation
@Target(AnnotationTarget.FUNCTION, AnnotationTarget.PROPERTY_GETTER, AnnotationTarget.PROPERTY_SETTER)
expect annotation class JvmSynchronized()
