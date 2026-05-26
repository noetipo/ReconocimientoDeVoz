package com.tuempresa.reconocimientodevoz

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.tuempresa.reconocimientodevoz.ui.AppScreen
import com.tuempresa.reconocimientodevoz.ui.theme.ReconocimientoDeVozTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            ReconocimientoDeVozTheme {
                AppScreen()
            }
        }
    }
}
