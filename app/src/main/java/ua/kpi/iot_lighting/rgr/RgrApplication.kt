package ua.kpi.iot_lighting.rgr

import android.app.Application
import ua.kpi.iot_lighting.rgr.di.AppContainer

class RgrApplication : Application() {
    val container: AppContainer by lazy { AppContainer(this) }
}
