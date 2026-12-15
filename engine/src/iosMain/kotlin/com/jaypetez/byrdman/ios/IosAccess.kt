package com.jaypetez.byrdman.ios

import com.jaypetez.byrdman.ui.PhoneAccess
import platform.UIKit.UIAccessibilityIsReduceMotionEnabled
import platform.UIKit.UIApplication
import platform.UIKit.UIContentSizeCategoryAccessibilityExtraExtraExtraLarge
import platform.UIKit.UIContentSizeCategoryAccessibilityExtraExtraLarge
import platform.UIKit.UIContentSizeCategoryAccessibilityExtraLarge
import platform.UIKit.UIContentSizeCategoryAccessibilityLarge
import platform.UIKit.UIContentSizeCategoryAccessibilityMedium
import platform.UIKit.UIContentSizeCategoryExtraExtraExtraLarge
import platform.UIKit.UIContentSizeCategoryExtraExtraLarge
import platform.UIKit.UIContentSizeCategoryExtraLarge

/** The iPhone's or iPad's own accessibility settings, as the shared settings take them (#99). Main thread only. */
object IosAccess {
    /** Reduce Motion and the text size now. */
    fun phone() = PhoneAccess(
        noAnimations = UIAccessibilityIsReduceMotionEnabled(),
        fontScale = fontScale(UIApplication.sharedApplication.preferredContentSizeCategory),
    )

    /**
     * Android's font scale for iOS's text size [category] (a UIContentSizeCategory's raw value): one step over
     * the default is the game's LARGE, two or more (the accessibility sizes too) its LARGEST.
     */
    fun fontScale(category: String?): Float = when (category) {
        UIContentSizeCategoryExtraLarge -> 1.15f
        UIContentSizeCategoryExtraExtraLarge,
        UIContentSizeCategoryExtraExtraExtraLarge,
        UIContentSizeCategoryAccessibilityMedium,
        UIContentSizeCategoryAccessibilityLarge,
        UIContentSizeCategoryAccessibilityExtraLarge,
        UIContentSizeCategoryAccessibilityExtraExtraLarge,
        UIContentSizeCategoryAccessibilityExtraExtraExtraLarge,
        -> 1.3f
        else -> 1f
    }
}
