package dk.roborockwidget

import android.app.Application

class App : Application() {
    override fun onCreate() {
        super.onCreate()
        try { CrashLog.install(this) } catch (_: Throwable) {}
        try {
            registerActivityLifecycleCallbacks(object : ActivityLifecycleCallbacks {
                override fun onActivityCreated(a: android.app.Activity, b: android.os.Bundle?) { Orient.apply(a) }
                override fun onActivityStarted(a: android.app.Activity) {}
                override fun onActivityResumed(a: android.app.Activity) {}
                override fun onActivityPaused(a: android.app.Activity) {}
                override fun onActivityStopped(a: android.app.Activity) {}
                override fun onActivitySaveInstanceState(a: android.app.Activity, b: android.os.Bundle) {}
                override fun onActivityDestroyed(a: android.app.Activity) {}
            })
        } catch (t: Throwable) { CrashLog.save(this, t) }
        try { Lang.init(this) } catch (t: Throwable) { CrashLog.save(this, t) }
        try { Theme.init(this) } catch (t: Throwable) { CrashLog.save(this, t) }
        try { Backup.applyPreset(this) } catch (t: Throwable) { CrashLog.save(this, t) }
    }
}
