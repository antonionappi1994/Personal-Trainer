package app.lampo

import android.app.Application
import app.lampo.data.BookRepository
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader

class LampoApplication : Application() {
    val repository: BookRepository by lazy { BookRepository(this) }

    override fun onCreate() {
        super.onCreate()
        PDFBoxResourceLoader.init(applicationContext)
    }
}
