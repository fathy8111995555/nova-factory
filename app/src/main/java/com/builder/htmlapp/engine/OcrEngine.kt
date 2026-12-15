package com.builder.htmlapp.engine

import android.graphics.Bitmap
import com.googlecode.tesseract.android.TessBaseAPI
import java.io.File

/**
 * integrator: offline OCR fallback for when the accessibility tree has no text.
 * Uses Tesseract4Android (Apache-2.0, https://github.com/adaptech-cz/Tesseract4Android).
 * Needs <dataDir>/tessdata/<lang>.traineddata (e.g. ara.traineddata from tessdata_fast, Apache-2.0).
 * Runs fully on device, no network.
 */
class OcrEngine(private val dataDir: File, private val lang: String = "ara+eng") {

    /** true only if every language file exists. */
    fun isReady(): Boolean =
        lang.split("+").all { File(dataDir, "tessdata/$it.traineddata").isFile }

    /** Returns recognised text, or null if the model files are missing or init fails. */
    fun read(bitmap: Bitmap): String? {
        if (!isReady()) return null
        val api = TessBaseAPI()
        try {
            if (!api.init(dataDir.absolutePath, lang)) return null
            api.setImage(bitmap)
            return api.getUTF8Text()?.trim()
        } finally {
            api.recycle()
        }
    }
}
