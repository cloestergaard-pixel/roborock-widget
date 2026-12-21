package dk.roborockwidget

import android.app.Application

class App : Application() {
    override fun onCreate() {
        super.onCreate()
        CrashLog.install(this)
        Lang.init(this)
        Theme.init(this)
        try { Backup.applyPreset(this) } catch (t: Throwable) { CrashLog.save(this, t) }
    }
}
