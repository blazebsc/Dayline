package org.eu.blake7.dayline

import android.app.Application
import org.eu.blake7.dayline.core.storage.initDayline

/**
 * Background work (WorkManager) can start the process without any Activity, and the
 * storage layer needs a context before anything else touches it.
 */
class DaylineApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        initDayline(this)
        initAndroidPlatform(this)
    }
}
