package dk.roborockwidget

import android.app.Application

class App : Application() {
    override fun onCreate() {
        super.onCreate()
        CrashLog.install(this)
        Lang.init(this)
        Theme.init(this)
    }
}
