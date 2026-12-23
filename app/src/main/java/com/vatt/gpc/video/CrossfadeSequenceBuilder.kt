package com.vatt.gpc.video

import android.graphics.Bitmap
import android.graphics.Color
import androidx.core.net.toUri
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import java.io.File
import java.io.FileOutputStream

/**
 * Builds one independently timed video sequence per timeline clip.
 *
 * A transparent image before each clip aligns it with its global timeline
 * start while keeping a real video input present. Clip audio is removed;
 * background music and other audio are attached separately.
 */
@UnstableApi
object CrossfadeSequenceBuilder {

    fun build(
        cacheDir: File,
        timeline: CrossfadeTimelinePlan
    ): List<EditedMediaItemSequence> {
        require(timeline.clips.isNotEmpty()) {
            "Crossfade timeline must contain at least one clip."
        }

        val transparentImage = createTransparentImage(cacheDir)

        return timeline.clips.map { clip ->
            buildClipSequence(
                clip = clip,
                transparentImage = transparentImage
            )
        }
    }

    private fun buildClipSequence(
        clip: CrossfadeClipTiming,
        transparentImage: File
    ): EditedMediaItemSequence {
        require(clip.sourceEndMs > clip.sourceStartMs) {
            "Invalid source range for clip ${clip.clipId}."
        }
        require(clip.speed.isFinite() && clip.speed > 0f) {
            "Invalid speed for clip ${clip.clipId}."
        }

        val builder = EditedMediaItemSequence.Builder()

        if (clip.timelineStartMs > 0L) {
            val transparentMediaItem = MediaItem.Builder()
                .setUri(transparentImage.toUri())
                .setImageDurationMs(clip.timelineStartMs)
                .build()

            val transparentEditedItem =
                EditedMediaItem.Builder(transparentMediaItem)
                    .setRemoveAudio(true)
                    .build()

            builder.addItem(transparentEditedItem)
        }

        val clipping = MediaItem.ClippingConfiguration.Builder()
            .setStartPositionMs(clip.sourceStartMs)
            .setEndPositionMs(clip.sourceEndMs)
            .build()

        val mediaItem = MediaItem.Builder()
            .setUri(clip.sourceUri.toUri())
            .setClippingConfiguration(clipping)
            .build()

        val editedItem = EditedMediaItem.Builder(mediaItem)
            .setRemoveAudio(true)
            .build()

        builder.addItem(editedItem)

        return builder.build()
    }

    private fun createTransparentImage(cacheDir: File): File {
        require(cacheDir.exists() || cacheDir.mkdirs()) {
            "Cannot create crossfade cache directory."
        }

        val imageFile = File(
            cacheDir,
            "vatt_crossfade_transparent.png"
        )

        if (imageFile.isFile && imageFile.length() > 0L) {
            return imageFile
        }

        val bitmap = Bitmap.createBitmap(
            2,
            2,
            Bitmap.Config.ARGB_8888
        )

        try {
            bitmap.eraseColor(Color.TRANSPARENT)

            FileOutputStream(imageFile).use { output ->
                check(
                    bitmap.compress(
                        Bitmap.CompressFormat.PNG,
                        100,
                        output
                    )
                ) {
                    "Cannot write transparent crossfade image."
                }
            }
        } finally {
            bitmap.recycle()
        }

        return imageFile
    }
}
