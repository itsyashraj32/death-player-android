package dev.death.audio

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.util.LruCache
import android.util.Size
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val covers = object : LruCache<String, Bitmap>(12 * 1024 * 1024) {
    override fun sizeOf(key: String, value: Bitmap) = value.allocationByteCount
}
private val artworkIO = Dispatchers.IO.limitedParallelism(2)

// Share the illustration across list rows without decoding a full-size bitmap for every track.
@Synchronized
private fun catArt(ctx: Context, pixels: Int): Bitmap {
    val sample = when {
        pixels >= 1000 -> 1
        pixels >= 500 -> 2
        else -> 4
    }
    val key = "fallback/cats/$sample"
    return covers.get(key) ?: BitmapFactory.decodeResource(ctx.resources, R.drawable.cats,
        BitmapFactory.Options().apply { inSampleSize = sample }).also { covers.put(key, it) }
}

private data class CoverResult(val bitmap: Bitmap?, val cats: Boolean = false)

private fun decodeCover(bytes: ByteArray, pixels: Int): Bitmap? {
    val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
    if (opts.outWidth <= 0 || opts.outHeight <= 0) return null
    opts.inJustDecodeBounds = false
    opts.inSampleSize = 1
    val edge = maxOf(opts.outWidth, opts.outHeight)
    while (edge / opts.inSampleSize > pixels * 1.4f) opts.inSampleSize *= 2
    return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
}

private fun localCover(ctx: Context, song: Song, pixels: Int): Bitmap? {
    val uri = Uri.parse(song.id)
    // Don't open remote documents or download songs just to populate a grid.
    if (uri.scheme != "content" || uri.authority !in setOf(
            "media", "com.android.externalstorage.documents",
            "com.android.providers.media.documents", "com.android.providers.downloads.documents"
        )) return null
    val embedded = runCatching {
        val reader = MediaMetadataRetriever()
        val data = try {
            reader.setDataSource(ctx, uri)
            reader.embeddedPicture
        } finally { reader.release() }
        data?.let { decodeCover(it, pixels) }
    }.getOrNull()
    if (embedded != null || Build.VERSION.SDK_INT < 29) return embedded
    return runCatching { ctx.contentResolver.loadThumbnail(uri, Size(pixels, pixels), null) }.getOrNull()
}

@Composable
fun Cover(track: Song, mod: Modifier, maxPixels: Int = 220, playingArt: ByteArray? = null) {
    val context = LocalContext.current.applicationContext
    val cacheKey = "${track.id}#${track.stamp}#"
    val slot = cacheKey + maxPixels
    // Discard the previous track's state immediately, even on rapid skips.
    val scribble = sketch
    val result = key(slot, scribble) {
        val cover by produceState<CoverResult?>(covers.get(slot)?.let { CoverResult(it) }, playingArt) {
            val original = withContext(artworkIO) {
                val playerKey = slot + "/player"
                val cached = covers.get(playerKey)
                if (cached != null) return@withContext cached
                val art = playingArt?.let { runCatching { decodeCover(it, maxPixels) }.getOrNull() }
                if (art != null) {
                    covers.put(playerKey, art)
                    return@withContext art
                }
                covers.get(slot) ?: covers.get(cacheKey + "1200/player")
                    ?: localCover(context, track, maxPixels)?.also { covers.put(slot, it) }
            }
            value = if (original == null && scribble) {
                CoverResult(withContext(artworkIO) { catArt(context, maxPixels) }, cats = true)
            } else CoverResult(original)
        }
        cover
    }
    // Reserve space during lookup so the cats never flash over a local cover.
    if (result == null) {
        Spacer(mod.aspectRatio(1f))
        return
    }
    val bitmap = result.bitmap
    if (bitmap == null) {
        Disc(mod, track.id.hashCode(), true)
        return
    }
    val image = remember(bitmap) { bitmap.asImageBitmap() }
    if (result.cats) {
        Image(image, "Two kittens sharing music", mod.aspectRatio(1f),
            alignment = Alignment.Center, contentScale = ContentScale.Fit)
        return
    }
    val description = "Album art for ${track.name}"
    if (!scribble) {
        Image(image, description, mod.aspectRatio(1f).clip(RoundedCornerShape(6.dp)),
            contentScale = ContentScale.Crop)
        return
    }
    val padding = when {
        maxPixels >= 1000 -> 10.dp
        maxPixels >= 500 -> 7.dp
        else -> 3.dp
    }
    val ratio = image.width.toFloat() / image.height
    Box(mod.aspectRatio(1f).padding(padding), contentAlignment = Alignment.Center) {
        Image(image, description,
            Modifier.aspectRatio(ratio, matchHeightConstraintsFirst = ratio < 1f)
                .sketchFrame(paper, maxPixels),
            alignment = Alignment.Center, contentScale = ContentScale.Fit)
    }
}

// The ink sits in the margin. The image itself stays level and uncropped.
private fun Modifier.sketchFrame(color: Color, pixels: Int) = drawWithCache {
    val unit = when {
        pixels >= 1000 -> 1.dp
        pixels >= 500 -> .74.dp
        else -> .34.dp
    }.toPx()
    val w = size.width
    val h = size.height
    val line = Path().apply {
        moveTo(-4*unit, -3*unit)
        cubicTo(.21f*w, -6*unit, .36f*w, -2*unit, .57f*w, -3.6f*unit)
        cubicTo(.75f*w, -5*unit, .91f*w, -2*unit, w+4*unit, -4*unit)
        cubicTo(w+2*unit, .23f*h, w+6*unit, .37f*h, w+3.5f*unit, .57f*h)
        cubicTo(w+2*unit, .72f*h, w+5*unit, .91f*h, w+3*unit, h+4*unit)
        cubicTo(.76f*w, h+2*unit, .61f*w, h+6*unit, .42f*w, h+3.5f*unit)
        cubicTo(.28f*w, h+2*unit, .16f*w, h+5*unit, -4*unit, h+3*unit)
        cubicTo(-2*unit, .82f*h, -6*unit, .61f*h, -3.6f*unit, .4f*h)
        cubicTo(-2*unit, .22f*h, -5*unit, .15f*h, -3*unit, -6*unit)
    }
    val retrace = Path().apply {
        moveTo(-6*unit, .20f*h)
        cubicTo(-5*unit, .09f*h, -7*unit, .04f*h, -5*unit, -5*unit)
        cubicTo(.11f*w, -8*unit, .19f*w, -4*unit, .33f*w, -4*unit)
        moveTo(.54f*w, h+4*unit)
        cubicTo(.75f*w, h+7*unit, .9f*w, h+4*unit, w+6*unit, h+6*unit)
        cubicTo(w+7*unit, .93f*h, w+4*unit, .86f*h, w+5*unit, .72f*h)
    }
    val stroke = Stroke(width = 1.65f * unit, cap = StrokeCap.Round, join = StrokeJoin.Round)
    val pencil = Stroke(width = 1.05f * unit, cap = StrokeCap.Round, join = StrokeJoin.Round)
    onDrawBehind {
        drawPath(line, color, alpha = .89f, style = stroke)
        if (pixels >= 500) drawPath(retrace, color, alpha = .55f, style = pencil)
    }
}
