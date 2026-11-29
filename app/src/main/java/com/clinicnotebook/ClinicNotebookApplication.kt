package com.clinicnotebook

import android.app.Application
import com.clinicnotebook.di.AppContainer

class ClinicNotebookApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
