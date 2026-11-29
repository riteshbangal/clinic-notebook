package com.clinicnotebook

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.clinicnotebook.ui.ClinicNotebookRoot
import com.clinicnotebook.ui.theme.ClinicNotebookTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (!BuildConfig.DEBUG) {
            // Release builds: keep patient data out of screenshots, screen recordings and the recents preview.
            window.setFlags(WindowManager.LayoutParams.FLAG_SECURE, WindowManager.LayoutParams.FLAG_SECURE)
        }
        enableEdgeToEdge()
        setContent {
            ClinicNotebookTheme {
                ClinicNotebookRoot()
            }
        }
    }
}
