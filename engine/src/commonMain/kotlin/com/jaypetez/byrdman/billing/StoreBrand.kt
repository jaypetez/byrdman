package com.jaypetez.byrdman.billing

/**
 * The store the app sells through, as the player reads it (#35): Google Play on Android, the App
 * Store on iOS. Every line that names the store or its account is built from [current], so an iPhone
 * never says "Google Play" (App Review 2.3.10: no other platform named in the app).
 *
 * [current] is set once by the shell, before any product or menu is made: the iOS app sets
 * [APP_STORE]; Android keeps the default, [PLAY], so its lines are the ones it always had.
 */
class StoreBrand(
    /** Mid-sentence: "through Google Play", "through the App Store". */
    val store: String,
    /** At the start of a sentence: "Google Play isn't available", "The App Store isn't available". */
    val storeStart: String,
    /** On a button, in capitals: "GOOGLE PLAY UNAVAILABLE", "APP STORE UNAVAILABLE". */
    val storeCaps: String,
    /** The player's account there: "this Google account", "this Apple Account". */
    val account: String,
) {
    companion object {
        val PLAY = StoreBrand("Google Play", "Google Play", "GOOGLE PLAY", "Google account")
        val APP_STORE = StoreBrand("the App Store", "The App Store", "APP STORE", "Apple Account")

        /** The store this app sells through. Set by the shell at launch (iOS: [APP_STORE]). */
        var current: StoreBrand = PLAY
    }
}
