package com.jaypetez.byrdman.text

/**
 * A count's plural category (#17 stage 4): CLDR's six, the names Android's `<plurals>` and iOS's
 * `.stringsdict` use. A table says which one a number takes in its language ([Strings.plural]), and
 * a counted entry is keyed `<key>_<category>` ("count_stars_one", "count_stars_few").
 */
enum class Plural {
    ZERO, ONE, TWO, FEW, MANY, OTHER;

    /** The key suffix and the `quantity` Android names it by: "one", "few". */
    val suffix: String get() = name.lowercase()

    companion object {
        /** English: one for exactly 1, other for every other number (zero is plural: "0 stars"). */
        fun english(n: Int): Plural = if (n == 1) ONE else OTHER
    }
}
