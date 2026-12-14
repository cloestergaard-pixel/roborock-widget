package dk.roborockwidget

import android.app.Application

class App : Application() {
    override fun onCreate() {
        super.onCreate()
        Lang.init(this)
        Theme.init(this)
    }
}
