package com.example.smartsmsfilter.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import com.example.smartsmsfilter.filter.OnDeviceMlModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.io.FileOutputStream

object MlRepository {
    private const val MODEL_FILE = "ml_model.dat"
    private lateinit var appContext: Context

    @Volatile
    var model: OnDeviceMlModel = OnDeviceMlModel()
        private set

    private val _version = MutableStateFlow(0)
    val version: StateFlow<Int> = _version.asStateFlow()

    @Synchronized
    fun init(context: Context) {
        if (::appContext.isInitialized) return
        appContext = context.applicationContext
        val file = File(appContext.filesDir, MODEL_FILE)
        if (file.exists()) {
            model = runCatching {
                OnDeviceMlModel.deserialize(file.readText(Charsets.UTF_8))
            }.getOrDefault(OnDeviceMlModel())
        }
    }

    @Synchronized
    fun train(sender: String, body: String, isPromo: Boolean): List<String> {
        val learned = model.train(sender, body, isPromo)
        persist()
        _version.value++
        return learned
    }

    @Synchronized
    fun reset() {
        model.reset()
        persist()
        _version.value++
    }

    private fun persist() {
        if (!::appContext.isInitialized) return
        runCatching {
            val file = File(appContext.filesDir, MODEL_FILE)
            file.writeText(model.serialize(), Charsets.UTF_8)
        }
    }

    fun saveCustomBackground(context: Context, uri: Uri): String? {
        val app = context.applicationContext
        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            app.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, bounds)
            }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

            var sampleSize = 1
            val maxDim = 1920
            while ((bounds.outWidth / sampleSize) > maxDim || (bounds.outHeight / sampleSize) > maxDim) {
                sampleSize *= 2
            }

            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            val bitmap = app.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, decodeOpts)
            } ?: return null

            app.filesDir.listFiles { f -> f.name.startsWith("chat_bg_") && f.name.endsWith(".jpg") }
                ?.forEach { it.delete() }

            val outFile = File(app.filesDir, "chat_bg_${System.currentTimeMillis()}.jpg")
            FileOutputStream(outFile).use { fos ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, 88, fos)
            }
            bitmap.recycle()

            FilterPreferences.setCustomBgPath(outFile.absolutePath)
            FilterPreferences.setChatBgStyle(ChatBgStyle.CUSTOM_IMAGE)
            outFile.absolutePath
        }.getOrNull()
    }

    fun clearCustomBackground(context: Context) {
        val app = context.applicationContext
        runCatching {
            app.filesDir.listFiles { f -> f.name.startsWith("chat_bg_") && f.name.endsWith(".jpg") }
                ?.forEach { it.delete() }
        }
        FilterPreferences.setCustomBgPath(null)
        if (FilterPreferences.chatBgStyle.value == ChatBgStyle.CUSTOM_IMAGE) {
            FilterPreferences.setChatBgStyle(ChatBgStyle.NONE)
        }
    }
}
