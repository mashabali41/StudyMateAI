package com.example.studymateai.ai

import android.content.Context
import android.net.Uri
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

/**
 * Runs on-device ML Kit Text Recognition on a selected image URI (e.g., exam date sheet).
 */
object OcrDateSheetHelper {

    suspend fun extractText(context: Context, imageUri: Uri): Result<String> {
        val image = runCatching { InputImage.fromFilePath(context, imageUri) }
            .getOrElse { return Result.failure(it) }

        val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        return suspendCancellableCoroutine { continuation ->
            recognizer.process(image)
                .addOnSuccessListener { visionText ->
                    recognizer.close()
                    if (continuation.isActive) {
                        continuation.resume(Result.success(visionText.text))
                    }
                }
                .addOnFailureListener { error ->
                    recognizer.close()
                    if (continuation.isActive) {
                        continuation.resume(Result.failure(error))
                    }
                }
            continuation.invokeOnCancellation {
                recognizer.close()
            }
        }
    }
}
