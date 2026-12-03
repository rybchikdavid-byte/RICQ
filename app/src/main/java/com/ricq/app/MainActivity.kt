package com.ricq.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.ricq.app.ui.RicqRoot
import com.ricq.app.ui.RicqTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val controller = (application as RicqApp).controller
        setContent {
            RicqTheme {
                RicqRoot(controller)
            }
        }
    }
}
