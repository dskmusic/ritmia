package com.dskmusic.ritmia

import android.app.Application
import com.dskmusic.ritmia.data.SongStore
import com.dskmusic.ritmia.settings.Prefs

class RitmiaApp : Application() {
    companion object {
        lateinit var prefs: Prefs
        lateinit var store: SongStore
        /** La actividad está en pantalla (para avisar solo si el usuario está en otra app). */
        @Volatile var visible = false
    }

    override fun onCreate() {
        super.onCreate()
        prefs = Prefs(this)
        store = SongStore(this)
    }
}
