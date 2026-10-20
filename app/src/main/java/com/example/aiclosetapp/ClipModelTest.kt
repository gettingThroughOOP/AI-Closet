package com.example.aiclosetapp

import android.content.Context
import android.util.Log

object ClipModelTest {

    private const val TAG = "CLIP_TEST"

    fun run(context: Context) {

        Log.d(TAG, "Starting CLIP model loading test...")

        try {
            ClipModelLoader(context).use { loader ->

                val session = loader.getSession()

                Log.d(TAG, "CLIP model loaded successfully!")

                Log.d(
                    TAG,
                    "Model inputs: ${session.inputNames}"
                )

                Log.d(
                    TAG,
                    "Model outputs: ${session.outputNames}"
                )
            }

        } catch (e: Exception) {

            Log.e(TAG, "Failed to load CLIP model", e)
        }
    }
}