package com.ruwano.launcher.data.screen

import android.app.Activity
import android.app.Application
import android.os.Bundle
import java.util.concurrent.atomic.AtomicInteger

/**
 * Knows when one of Ruwano's own screens (the home screen, its settings, the "not available" page) fills
 * the display. They are text only, so the screen cover has nothing to look for there and draws nothing over
 * them. A split screen shows another app beside Ruwano and does not count.
 */
object OwnScreens : Application.ActivityLifecycleCallbacks {
    private val inFront = AtomicInteger()

    /** The app watcher's "not available" screen is up (a window of Ruwano's own, not an activity). */
    @Volatile var watcherOverlay: Boolean = false

    val showing: Boolean get() = inFront.get() > 0 || watcherOverlay

    private fun alone(activity: Activity) = !activity.isInMultiWindowMode

    private val counted = java.util.Collections.newSetFromMap(java.util.WeakHashMap<Activity, Boolean>())

    override fun onActivityResumed(activity: Activity) {
        if (alone(activity) && counted.add(activity)) inFront.incrementAndGet()
        // The cover-on button is for a chosen app: Ruwano's Home in front means the person left it.
        if (alone(activity)) CoverBubble.hide()
    }

    override fun onActivityPaused(activity: Activity) {
        if (counted.remove(activity)) inFront.decrementAndGet()
    }

    override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit
    override fun onActivityStarted(activity: Activity) = Unit
    override fun onActivityStopped(activity: Activity) = Unit
    override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
    override fun onActivityDestroyed(activity: Activity) = Unit
}
