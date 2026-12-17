package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.prefs.ReaderSettings
import com.example.di.AppContainer
import com.example.ui.navigation.MangaBindApp
import com.example.ui.theme.MangaBindTheme

class MainActivity : ComponentActivity() {

    private lateinit var appContainer: AppContainer

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        appContainer = AppContainer(applicationContext)

        val incomingPdfUri = if (intent?.action == Intent.ACTION_VIEW) intent.data else null

        setContent {
            val settings by appContainer.repository.readerSettings.collectAsStateWithLifecycle(
                initialValue = ReaderSettings()
            )
            var initialDocId by remember { mutableStateOf<Long?>(null) }

            LaunchedEffect(incomingPdfUri) {
                if (incomingPdfUri != null) {
                    val imported = appContainer.repository.importSinglePdf(incomingPdfUri)
                    if (imported != null) {
                        initialDocId = imported.id
                    }
                }
            }

            MangaBindTheme(themeMode = settings.themeMode) {
                MangaBindApp(
                    appContainer = appContainer,
                    initialDocumentId = initialDocId
                )
            }
        }
    }
}
