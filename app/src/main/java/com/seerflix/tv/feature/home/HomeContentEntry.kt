package com.seerflix.tv.feature.home

/** Set by the page under the nav: moves focus into it (D-pad Down from a floating nav bar). */
internal class HomeContentEntry {
    var focusContent: () -> Boolean = { false }
}
