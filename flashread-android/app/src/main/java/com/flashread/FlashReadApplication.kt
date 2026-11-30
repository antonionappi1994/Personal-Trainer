package com.flashread

import android.app.Application
import com.flashread.data.BookRepository
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader

class FlashReadApplication : Application() {
    val repository: BookRepository by lazy { BookRepository(this) }

    override fun onCreate() {
        super.onCreate()
        PDFBoxResourceLoader.init(applicationContext)
    }
}
