package com.asapplock.data.repository

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import java.io.File
import java.util.concurrent.Executors

/**
 * Captures a single front-camera photo using CameraX when the user has explicitly
 * enabled Intruder Selfie and granted CAMERA permission.
 * Photos are saved strictly inside app-private storage (filesDir/intruders).
 */
object IntruderCameraHelper {
    private val cameraExecutor = Executors.newSingleThreadExecutor()

    fun captureIntruderPhoto(
        context: Context,
        lifecycleOwner: LifecycleOwner,
        onCaptured: (String?) -> Unit
    ) {
        val hasPermission = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasPermission) {
            onCaptured(null)
            return
        }

        val cameraProviderFuture = ProcessCameraProvider.getInstance(context)
        cameraProviderFuture.addListener({
            try {
                val cameraProvider = cameraProviderFuture.get()
                val selector = if (cameraProvider.hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA)) {
                    CameraSelector.DEFAULT_FRONT_CAMERA
                } else {
                    onCaptured(null)
                    return@addListener
                }

                val imageCapture = ImageCapture.Builder()
                    .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                    .build()

                cameraProvider.unbindAll()
                cameraProvider.bindToLifecycle(lifecycleOwner, selector, imageCapture)

                val dir = File(context.filesDir, "intruders").apply { mkdirs() }
                val photoFile = File(dir, "intruder_${System.currentTimeMillis()}.jpg")
                val outputOptions = ImageCapture.OutputFileOptions.Builder(photoFile).build()

                imageCapture.takePicture(
                    outputOptions,
                    cameraExecutor,
                    object : ImageCapture.OnImageSavedCallback {
                        override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                            ContextCompat.getMainExecutor(context).execute {
                                runCatching { cameraProvider.unbindAll() }
                                onCaptured(photoFile.absolutePath)
                            }
                        }

                        override fun onError(exception: ImageCaptureException) {
                            ContextCompat.getMainExecutor(context).execute {
                                runCatching { cameraProvider.unbindAll() }
                                runCatching { photoFile.delete() }
                                onCaptured(null)
                            }
                        }
                    }
                )
            } catch (_: Exception) {
                onCaptured(null)
            }
        }, ContextCompat.getMainExecutor(context))
    }
}
