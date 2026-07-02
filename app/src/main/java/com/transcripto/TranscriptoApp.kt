package com.transcripto

import android.app.Application
import dagger.hilt.android.HiltAndroidApp

/**
 * Application entry point for Hilt's component graph.
 * Annotating with @HiltAndroidApp triggers Hilt code generation and
 * creates the application-level Hilt component (SingletonComponent).
 */
import android.app.Activity
import android.os.Bundle

@HiltAndroidApp
class TranscriptoApp : Application() {

    companion object {
        var isAppInForeground: Boolean = false
            private set
    }

    private var startedActivities = 0

    override fun onCreate() {
        super.onCreate()
        registerActivityLifecycleCallbacks(object : ActivityLifecycleCallbacks {
            override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {}
            override fun onActivityStarted(activity: Activity) {
                startedActivities++
                isAppInForeground = startedActivities > 0
            }
            override fun onActivityResumed(activity: Activity) {}
            override fun onActivityPaused(activity: Activity) {}
            override fun onActivityStopped(activity: Activity) {
                startedActivities--
                isAppInForeground = startedActivities > 0
            }
            override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) {}
            override fun onActivityDestroyed(activity: Activity) {}
        })
    }
}
