package com.wusper.floatpet

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.wusper.floatpet.service.PetOverlayService
import com.wusper.floatpet.ui.WusperFloatRoot

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val app = WusperFloatApp.instance
        setContent {
            WusperFloatRoot(
                repository = app.repository,
                logicEngine = app.logicEngine,
            )
        }
    }

    override fun onResume() {
        super.onResume()
        PetOverlayService.sync(this)
    }
}
