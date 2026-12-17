package com.example.di

import android.content.Context
import com.example.data.db.AppDatabase
import com.example.data.pdf.PdfEngine
import com.example.data.prefs.ReaderPreferences
import com.example.data.repository.MangaRepository

class AppContainer(context: Context) {
    private val appContext = context.applicationContext
    private val database = AppDatabase.getInstance(appContext)
    private val pdfEngine = PdfEngine(appContext)
    private val preferences = ReaderPreferences(appContext)

    val repository = MangaRepository(
        dao = database.mangaDao(),
        pdfEngine = pdfEngine,
        preferences = preferences
    )
}
