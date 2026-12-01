package com.example.myapplication.perfil

import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import java.io.ByteArrayOutputStream

object PrepararFoto {
    private const val TAMANHO = 512

    /** Executar fora da thread da tela. Reduz tamanho, corrige orientação e remove metadados. */
    fun jpeg(resolver: ContentResolver, uri: Uri): ByteArray {
        val bitmap = if (Build.VERSION.SDK_INT >= 28) {
            ImageDecoder.decodeBitmap(ImageDecoder.createSource(resolver, uri)) { decoder, info, _ ->
                val maior = maxOf(info.size.width, info.size.height)
                val ratio = minOf(1.0, TAMANHO.toDouble() / maior)
                decoder.setTargetSize(maxOf(1, (info.size.width * ratio).toInt()), maxOf(1, (info.size.height * ratio).toInt()))
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            }
        } else {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            resolver.openInputStream(uri).use { BitmapFactory.decodeStream(it, null, bounds) }
            require(bounds.outWidth > 0 && bounds.outHeight > 0) { "Imagem inválida" }
            val options = BitmapFactory.Options().apply {
                while (maxOf(bounds.outWidth, bounds.outHeight) / inSampleSize > TAMANHO * 2) inSampleSize *= 2
            }
            val decoded = requireNotNull(resolver.openInputStream(uri).use { BitmapFactory.decodeStream(it, null, options) })
            val orientation = runCatching {
                resolver.openInputStream(uri).use { stream ->
                    requireNotNull(stream)
                    ExifInterface(stream).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
                }
            }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
            val matrix = Matrix().apply {
                when (orientation) {
                    ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> setScale(-1f, 1f)
                    ExifInterface.ORIENTATION_ROTATE_180 -> setRotate(180f)
                    ExifInterface.ORIENTATION_FLIP_VERTICAL -> setScale(1f, -1f)
                    ExifInterface.ORIENTATION_TRANSPOSE -> { setRotate(90f); postScale(-1f, 1f) }
                    ExifInterface.ORIENTATION_ROTATE_90 -> setRotate(90f)
                    ExifInterface.ORIENTATION_TRANSVERSE -> { setRotate(270f); postScale(-1f, 1f) }
                    ExifInterface.ORIENTATION_ROTATE_270 -> setRotate(270f)
                }
                val scale = minOf(1f, TAMANHO.toFloat() / maxOf(decoded.width, decoded.height))
                postScale(scale, scale)
            }
            Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true).also {
                if (it !== decoded) decoded.recycle()
            }
        }
        return try {
            ByteArrayOutputStream().use { stream ->
                var qualidade = 85
                do {
                    stream.reset()
                    check(bitmap.compress(Bitmap.CompressFormat.JPEG, qualidade, stream))
                    qualidade -= 10
                } while (stream.size() > FotoPerfilRepository.MAX_BYTES && qualidade >= 25)
                stream.toByteArray().also { require(it.size <= FotoPerfilRepository.MAX_BYTES) }
            }
        } finally { bitmap.recycle() }
    }
}
