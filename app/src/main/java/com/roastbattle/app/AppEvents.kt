package com.roastbattle.app

import kotlinx.coroutines.flow.MutableStateFlow

/** One-shot navigation requests from outside Compose (links, install referrer). The UI consumes and clears them. */
object AppEvents {
    /** Open this challenge code. */
    val openBattle = MutableStateFlow<String?>(null)

    /** Open this group roast code. */
    val openGroup = MutableStateFlow<String?>(null)
}
