package com.flowbench.companion

import android.app.Activity
import android.app.Application
import android.content.res.Configuration
import android.os.Bundle
import com.flowbench.companion.data.AppIconManager
import com.flowbench.companion.data.CompanionStorage

/**
 * Keeps the "Follow System" launcher alias synchronized whenever system dark mode toggles
 * or when the app transitions to the background.
 */
class FlowBenchApplication : Application() {
    private var startedActivities = 0

    override fun onCreate() {
        super.onCreate()
        registerActivityLifecycleCallbacks(
            object : ActivityLifecycleCallbacks {
                override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit

                override fun onActivityStarted(activity: Activity) {
                    startedActivities += 1
                }

                override fun onActivityResumed(activity: Activity) = Unit

                override fun onActivityPaused(activity: Activity) = Unit

                override fun onActivityStopped(activity: Activity) {
                    startedActivities = (startedActivities - 1).coerceAtLeast(0)
                    if (startedActivities == 0 && !activity.isChangingConfigurations) {
                        syncSystemAppIcon(resources.configuration)
                    }
                }

                override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit

                override fun onActivityDestroyed(activity: Activity) = Unit
            }
        )
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        if (startedActivities == 0) {
            syncSystemAppIcon(newConfig)
        }
    }

    private fun syncSystemAppIcon(configuration: Configuration) {
        try {
            AppIconManager.syncSystemIcon(
                context = this,
                storage = CompanionStorage(this),
                configuration = configuration,
            )
        } catch (_: Exception) {
        }
    }
}
