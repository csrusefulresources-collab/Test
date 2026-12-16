package com.mirnasir.mediaplayer

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import com.mirnasir.mediaplayer.ui.MirPlayerTheme
import com.mirnasir.mediaplayer.ui.PlayerScreen

class MainActivity : ComponentActivity() {

    private val vm: PlayerViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MirPlayerTheme {
                PlayerScreen(vm)
            }
        }
    }
}
