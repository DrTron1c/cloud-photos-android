package io.github.drtron1c.cloudphotos.settings

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import io.github.drtron1c.cloudphotos.identity.IconArt
import io.github.drtron1c.cloudphotos.ui.DevicePhotosActivity
import java.io.ByteArrayOutputStream
import java.io.File

/**
 * The "Photos" home-screen shortcut: opens straight into the photos and videos on this device
 * (its own window, its own entry in recent apps), with the name and picture you choose.
 */
object PhotosShortcut {
    const val ID = "photos-on-device"

    fun iconFile(context: Context) = File(context.filesDir, "identity/photos-icon.png")

    /** The picture you chose (432×432, as IconArt), or null for the built-in one. */
    fun savedIcon(context: Context): Bitmap? =
        iconFile(context).takeIf { it.exists() }?.let { runCatching { BitmapFactory.decodeFile(it.path) }.getOrNull() }

    fun saveIcon(context: Context, icon: Bitmap) {
        val png = ByteArrayOutputStream().also { icon.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
        val f = iconFile(context)
        f.parentFile?.mkdirs()
        f.writeBytes(png)
    }

    fun clearIcon(context: Context) {
        iconFile(context).delete()
    }

    fun icon(context: Context): Bitmap = savedIcon(context) ?: defaultIcon()

    /** The built-in picture: a little landscape photo on a sunset gradient (adaptive-icon layout). */
    fun defaultIcon(): Bitmap {
        val size = IconArt.SIZE
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, size.toFloat(), size.toFloat(),
                intArrayOf(0xFFFFB74D.toInt(), 0xFFFF6F91.toInt(), 0xFF7E57C2.toInt()), null, Shader.TileMode.CLAMP,
            )
        }
        c.drawRect(0f, 0f, size.toFloat(), size.toFloat(), bg)
        // The visible middle (288 of 432): a white photo card with mountains and a sun.
        val inset = (IconArt.SIZE - IconArt.VISIBLE) / 2f
        val card = RectF(inset + 52f, inset + 70f, size - inset - 52f, size - inset - 70f)
        val white = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFFFFFFF.toInt() }
        c.drawRoundRect(card, 22f, 22f, white)
        val inner = RectF(card.left + 14f, card.top + 14f, card.right - 14f, card.bottom - 14f)
        val sky = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(0f, inner.top, 0f, inner.bottom, 0xFF81D4FA.toInt(), 0xFFB3E5FC.toInt(), Shader.TileMode.CLAMP)
        }
        c.save()
        c.clipRect(inner)
        c.drawRoundRect(inner, 10f, 10f, sky)
        val sun = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFFFCA28.toInt() }
        c.drawCircle(inner.right - inner.width() * 0.24f, inner.top + inner.height() * 0.3f, inner.height() * 0.13f, sun)
        val far = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF66BB6A.toInt() }
        val near = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF2E7D32.toInt() }
        val w = inner.width()
        val h = inner.height()
        c.drawPath(Path().apply {
            moveTo(inner.left, inner.bottom)
            lineTo(inner.left + w * 0.38f, inner.top + h * 0.42f)
            lineTo(inner.left + w * 0.62f, inner.top + h * 0.7f)
            lineTo(inner.left + w * 0.78f, inner.top + h * 0.55f)
            lineTo(inner.right, inner.top + h * 0.75f)
            lineTo(inner.right, inner.bottom)
            close()
        }, far)
        c.drawPath(Path().apply {
            moveTo(inner.left, inner.bottom)
            lineTo(inner.left, inner.top + h * 0.78f)
            lineTo(inner.left + w * 0.3f, inner.top + h * 0.6f)
            lineTo(inner.left + w * 0.6f, inner.bottom)
            close()
        }, near)
        c.restore()
        return bmp
    }

    private fun info(context: Context, name: String): ShortcutInfoCompat {
        val label = name.trim().ifEmpty { "Photos" }.take(30)
        return ShortcutInfoCompat.Builder(context, ID)
            .setShortLabel(label)
            .setLongLabel(label)
            .setIcon(IconCompat.createWithAdaptiveBitmap(icon(context)))
            .setIntent(
                Intent(context, DevicePhotosActivity::class.java)
                    .setAction(Intent.ACTION_MAIN)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
            .build()
    }

    fun canPin(context: Context) = ShortcutManagerCompat.isRequestPinShortcutSupported(context)

    /** Asks the home screen to add the shortcut (it shows its own "Add to home screen?" question). */
    fun pin(context: Context, name: String): Boolean = runCatching {
        ShortcutManagerCompat.requestPinShortcut(context, info(context, name), null)
    }.getOrDefault(false)

    /** Already on the home screen (as far as the home screen says). */
    fun isPinned(context: Context): Boolean = runCatching {
        ShortcutManagerCompat.getShortcuts(context, ShortcutManagerCompat.FLAG_MATCH_PINNED).any { it.id == ID }
    }.getOrDefault(false)

    /** New name or picture: the shortcut already on the home screen changes too. */
    fun update(context: Context, name: String) {
        runCatching { ShortcutManagerCompat.updateShortcuts(context, listOf(info(context, name))) }
    }
}
