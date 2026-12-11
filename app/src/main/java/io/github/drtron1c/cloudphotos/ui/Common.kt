package io.github.drtron1c.cloudphotos.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Person
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.draw.shadow
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import io.github.drtron1c.cloudphotos.R
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

fun Context.findActivity(): Activity? {
    var c: Context? = this
    while (c is ContextWrapper) {
        if (c is Activity) return c
        c = c.baseContext
    }
    return null
}

/** Fingerprint / face / PIN check. Lets the user through if the device has no screen lock at all. */
fun FragmentActivity.requireUnlock(title: String, onSuccess: () -> Unit) {
    val auths = BiometricManager.Authenticators.BIOMETRIC_WEAK or BiometricManager.Authenticators.DEVICE_CREDENTIAL
    if (BiometricManager.from(this).canAuthenticate(auths) != BiometricManager.BIOMETRIC_SUCCESS) {
        onSuccess(); return
    }
    val prompt = BiometricPrompt(
        this,
        ContextCompat.getMainExecutor(this),
        object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                onSuccess()
            }
        },
    )
    prompt.authenticate(
        BiometricPrompt.PromptInfo.Builder()
            .setTitle(title)
            .setAllowedAuthenticators(auths)
            .build()
    )
}

@Composable
fun AppIcon(size: Dp) {
    Box(
        Modifier
            .size(size)
            .clip(RoundedCornerShape(size * 0.23f))
            .background(Brush.verticalGradient(listOf(Color(0xFF5AC8FA), Color(0xFF0A6CFF))))
    ) {
        Image(painterResource(R.drawable.ic_launcher_foreground), null, Modifier.fillMaxSize())
    }
}

/** Translucent capsule button that sits on top of photos, like iOS 17's Photos header. */
@Composable
fun Pill(
    text: String? = null,
    icon: ImageVector? = null,
    onDark: Boolean = true,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val p = LocalPalette.current
    val fg = if (onDark) Color.White else p.accent
    if (LocalGlassEnabled.current) {
        // Liquid Glass capsule.
        GlassSurface(modifier, cornerRadius = null, dark = if (onDark) true else null, interactive = true) {
            Row(
                Modifier
                    .clickable(interactionSource = null, indication = null, onClick = onClick)
                    .padding(if (text != null) PaddingValues(horizontal = 15.dp, vertical = 8.dp) else PaddingValues(8.dp)),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (icon != null) Icon(icon, text, tint = fg, modifier = Modifier.size(20.dp))
                if (icon != null && text != null) Spacer(Modifier.width(5.dp))
                if (text != null) Text(text, color = fg, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            }
        }
        return
    }
    val bg = if (onDark) Color.Black.copy(alpha = 0.38f) else p.card.copy(alpha = 0.9f)
    Row(
        modifier
            .pressScale(0.92f)
            .clip(CircleShape)
            .background(bg)
            .clickable(interactionSource = null, indication = null, onClick = onClick)
            .padding(if (text != null) PaddingValues(horizontal = 14.dp, vertical = 7.dp) else PaddingValues(7.dp)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) Icon(icon, text, tint = fg, modifier = Modifier.size(20.dp))
        if (icon != null && text != null) Spacer(Modifier.width(5.dp))
        if (text != null) Text(text, color = fg, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
    }
}

/**
 * Your account, as iPhone's Photos shows it at the top right: a round button with your initials
 * (from your Apple Account name), opening Settings.
 */
@Composable
fun AccountButton(vm: MainViewModel, modifier: Modifier = Modifier) {
    val name = vm.fullName.orEmpty().trim()
    val initials = name.split(Regex("\\s+")).filter { it.isNotEmpty() }.let { parts ->
        when {
            parts.size >= 2 -> "${parts.first().first()}${parts.last().first()}"
            parts.size == 1 -> parts.first().take(1)
            else -> vm.appleId.orEmpty().take(1)
        }
    }.uppercase()
    Box(
        modifier
            .size(36.dp)
            .pressScale(0.9f)
            .shadow(3.dp, CircleShape)
            .clip(CircleShape)
            .background(Brush.verticalGradient(listOf(Color(0xFFA5A9B3), Color(0xFF858A94))))
            .clickable(interactionSource = null, indication = null) { vm.open(Route.Settings) }
            .semantics { contentDescription = "Account and Settings" },
        contentAlignment = Alignment.Center,
    ) {
        if (initials.isNotBlank()) Text(initials, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        else Icon(Icons.Filled.Person, null, tint = Color.White, modifier = Modifier.size(22.dp))
    }
}

private val zone: ZoneId get() = ZoneId.systemDefault()

fun formatDay(millis: Long, withYear: Boolean = true): String {
    if (millis <= 0) return ""
    val d = Instant.ofEpochMilli(millis).atZone(zone).toLocalDate()
    val today = LocalDate.now(zone)
    return when {
        d == today -> "Today"
        d == today.minusDays(1) -> "Yesterday"
        !withYear || d.year == today.year -> d.format(DateTimeFormatter.ofPattern("d MMMM", Locale.getDefault()))
        else -> d.format(DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.getDefault()))
    }
}

fun formatMonth(millis: Long): String {
    if (millis <= 0) return ""
    return Instant.ofEpochMilli(millis).atZone(zone).format(DateTimeFormatter.ofPattern("MMMM yyyy", Locale.getDefault()))
}

fun formatShortDay(millis: Long): String {
    if (millis <= 0) return ""
    return Instant.ofEpochMilli(millis).atZone(zone).format(DateTimeFormatter.ofPattern("d MMM yyyy", Locale.getDefault()))
}

fun formatTime(millis: Long): String {
    if (millis <= 0) return ""
    return Instant.ofEpochMilli(millis).atZone(zone).format(DateTimeFormatter.ofPattern("HH:mm", Locale.getDefault()))
}

fun formatFullDate(millis: Long): String {
    if (millis <= 0) return "Unknown date"
    return Instant.ofEpochMilli(millis).atZone(zone)
        .format(DateTimeFormatter.ofPattern("EEEE d MMMM yyyy • HH:mm", Locale.getDefault()))
}

fun formatDuration(seconds: Double?): String {
    if (seconds == null || seconds <= 0) return ""
    val s = Math.round(seconds).coerceAtLeast(1L)
    return if (s >= 3600) "%d:%02d:%02d".format(s / 3600, (s % 3600) / 60, s % 60) else "%d:%02d".format(s / 60, s % 60)
}

fun formatBytes(bytes: Long): String = when {
    bytes <= 0 -> "—"
    bytes < 1024 * 1024 -> "%.0f KB".format(bytes / 1024.0)
    bytes < 1024L * 1024 * 1024 -> "%.1f MB".format(bytes / 1024.0 / 1024.0)
    else -> "%.2f GB".format(bytes / 1024.0 / 1024.0 / 1024.0)
}
