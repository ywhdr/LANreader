package com.ywhdr.lanreader

import android.os.Bundle
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import com.ywhdr.lanreader.core.model.AppPreferences
import com.ywhdr.lanreader.feature.reader.ReaderVolumeKeyBridge
import com.ywhdr.lanreader.ui.theme.LANreaderTheme

class MainActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()

    val container = (application as LANreaderApp).container

    setContent {
      val prefs by container.preferencesRepository.appPreferences.collectAsState(initial = AppPreferences())
      LANreaderTheme(
        themeMode = prefs.themeMode,
        dynamicColor = prefs.dynamicColor,
      ) {
        Surface(
          modifier = Modifier.fillMaxSize(),
          color = MaterialTheme.colorScheme.background,
        ) {
          MainNavigation(container = container)
        }
      }
    }
  }

  override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
    when (keyCode) {
      KeyEvent.KEYCODE_VOLUME_UP -> {
        if (ReaderVolumeKeyBridge.onVolumeUp?.invoke() == true) return true
      }
      KeyEvent.KEYCODE_VOLUME_DOWN -> {
        if (ReaderVolumeKeyBridge.onVolumeDown?.invoke() == true) return true
      }
    }
    return super.onKeyDown(keyCode, event)
  }
}
