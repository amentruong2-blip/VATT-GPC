package com.vatt.gpc.video

import android.graphics.Bitmap
import android.net.Uri
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import java.io.File
import java.io.FileOutputStream

@UnstableApi
object CrossfadeExportCompositionBuilder {

    fun build(
        cacheDir: File,
        timeline: CrossfadeTimelinePlan,
        editedItems: List<EditedMediaItem>,
        audioSequences: List<EditedMediaItemSequence> = emptyList()
    ): Composition {
        require(editedItems.size == timeline.clips.size) {
            "Edited item count must match timeline clip count."
        }

        val transparentFile = createTransparentImage(cacheDir)

        val videoSequences = timeline.clips.mapIndexed { index, clip ->
            val sequence = EditedMediaItemSequence.Builder()

            if (clip.timelineStartMs > 0L) {
                val image = MediaItem.Builder()
                    .setUri(Uri.fromFile(transparentFile))
                    .setImageDurationMs(clip.timelineStartMs)
                    .build()

                sequence.addItem(
                    EditedMediaItem.Builder(image)
                        .setRemoveAudio(true)
                        .build()
                )
            }

            sequence.addItem(editedItems[index])
            sequence.build()
        }

        return CrossfadeCompositionFactory.create(
            timeline = timeline,
            videoSequences = videoSequences,
            audioSequences = audioSequences
        )
    }

    private fun createTransparentImage(cacheDir: File): File {
        require(cacheDir.exists() || cacheDir.mkdirs()) {
            "Cannot create crossfade cache directory."
        }

        val file = File(cacheDir, "vatt_crossfade_transparent.png")
        if (file.isFile && file.length() > 0L) return file

        val bitmap = Bitmap.createBitmap(2, 2, Bitmap.Config.ARGB_8888)
        try {
            FileOutputStream(file).use { output ->
                check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, output)) {
                    "Cannot write transparent crossfade image."
                }
            }
        } finally {
            bitmap.recycle()
        }

        require(file.isFile && file.length() > 0L)
        return file
    }
}
