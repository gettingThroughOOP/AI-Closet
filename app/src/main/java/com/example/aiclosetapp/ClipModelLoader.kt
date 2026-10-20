package com.example.aiclosetapp

import android.content.Context
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import java.io.File

class ClipModelLoader(context: Context) : AutoCloseable {

    private val environment = OrtEnvironment.getEnvironment()

    private val modelFile = File(
        context.cacheDir,
        "clip_image_encoder_int8.onnx"
    )

    private val session: OrtSession

    init {
        // Copy ONNX model from assets to internal storage
        if (!modelFile.exists() || modelFile.length() == 0L) {
            context.assets.open("clip_image_encoder_int8.onnx").use { input ->
                modelFile.outputStream().use { output ->
                    input.copyTo(output)
                }
            }
        }

        // Create ONNX Runtime session
        session = environment.createSession(
            modelFile.absolutePath,
            OrtSession.SessionOptions()
        )
    }

    fun getSession(): OrtSession {
        return session
    }

    override fun close() {
        session.close()
    }
}