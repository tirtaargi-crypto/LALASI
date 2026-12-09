package com.danrey.lalasi.ui.utils

import androidx.core.splashscreen.SplashScreen
import com.danrey.lalasi.ui.launch.LaunchGate

/**
 * The system splash is only the launch background colour (its icon is transparent on every Android version),
 * held until the Compose overlay has drawn its first frame (LaunchGate.shouldHoldSplash); the overlay starts on
 * the same colour and assembles the logo from nothing, so removing the splash shows no step.
 */
@Suppress("UNUSED_PARAMETER")
fun SplashScreen.handOffToLaunchIntro(introPlays: () -> Boolean) {
    // stay up (plain black) until the Compose overlay, also plain black, has drawn: no gap between the two
    setKeepOnScreenCondition { LaunchGate.shouldHoldSplash() }
    setOnExitAnimationListener { provider ->
        provider.remove()
        LaunchGate.onSplashGone()
    }
}
