package com.jaypetez.byrdman.core

/**
 * A content sweep that runs on the JVM only: it plays every stage, chunk pair or arrival with the
 * autopilot, on all the JVM's cores (`parMap`). The level content it checks is the same on every
 * platform, so on iOS (one thread, #28) it is skipped (reported as skipped): there the golden
 * hashes, the saved stamps and the target times check that a run plays the same as on the JVM.
 */
@Target(AnnotationTarget.FUNCTION)
expect annotation class JvmOnly()
