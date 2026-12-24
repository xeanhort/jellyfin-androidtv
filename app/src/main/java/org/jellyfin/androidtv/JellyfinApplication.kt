package org.jellyfin.androidtv

import android.app.Application
import android.content.Context
import org.jellyfin.androidtv.telemetry.TelemetryService
import org.jellyfin.androidtv.util.withAppLanguage

class JellyfinApplication : Application() {
	override fun attachBaseContext(base: Context) {
		super.attachBaseContext(base.withAppLanguage())
		TelemetryService.init(this)
	}
}
