package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.cache.MediaCacheManager
import com.example.data.local.UserPrefsSnapshot
import com.example.data.model.AppThemeMode
import com.example.data.model.AudioQuality
import com.example.ui.util.formatBytesFa

@Composable
fun SettingsScreen(
    prefs: UserPrefsSnapshot,
    cacheUsageBytes: Long,
    onSelectQuality: (AudioQuality) -> Unit,
    onSelectTheme: (AppThemeMode) -> Unit,
    onOpenEqualizer: () -> Unit,
    onClearCache: () -> Unit,
    onClearSearchHistory: () -> Unit,
    bottomContentPadding: PaddingValues
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = 12.dp,
            bottom = bottomContentPadding.calculateBottomPadding() + 16.dp
        ),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(key = "settings_head") {
            Column {
                Text(stringResource(R.string.settings_title), style = MaterialTheme.typography.headlineSmall)
                Text(
                    text = "شخصی‌سازی کیفیت صدا، ظاهر استودیو و مدیریت حافظه کش",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        item(key = "quality_card") {
            SettingsCard(
                icon = Icons.Rounded.HighQuality,
                title = stringResource(R.string.settings_quality),
                subtitle = "کیفیت استریم آنلاین و فایل‌های MP3 دانلودشده"
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AudioQuality.entries.forEach { q ->
                        FilterChip(
                            selected = prefs.quality == q,
                            onClick = { onSelectQuality(q) },
                            label = { Text(q.labelFa) },
                            modifier = Modifier.testTag("settings_quality_${q.kbps}")
                        )
                    }
                }
            }
        }

        item(key = "theme_card") {
            SettingsCard(
                icon = Icons.Rounded.Palette,
                title = stringResource(R.string.settings_theme),
                subtitle = "انتخاب حال‌وهوای دارک سینمایی یا روشن گرم استودیویی"
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val items = listOf(
                        AppThemeMode.DARK to stringResource(R.string.theme_dark),
                        AppThemeMode.LIGHT to stringResource(R.string.theme_light),
                        AppThemeMode.SYSTEM to stringResource(R.string.theme_system)
                    )
                    items.forEach { (mode, label) ->
                        FilterChip(
                            selected = prefs.themeMode == mode,
                            onClick = { onSelectTheme(mode) },
                            label = { Text(label, style = MaterialTheme.typography.labelMedium) },
                            modifier = Modifier.testTag("settings_theme_${mode.key}")
                        )
                    }
                }
            }
        }

        item(key = "eq_card") {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .clickable(onClick = onOpenEqualizer)
                    .testTag("settings_open_equalizer"),
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.28f))
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Equalizer,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(stringResource(R.string.equalizer), style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = "حالت فعلی: ${prefs.eqPreset.titleFa}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Text(
                        text = "تنظیم",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }

        item(key = "cache_card") {
            val fraction = (cacheUsageBytes.toFloat() / MediaCacheManager.MAX_CACHE_BYTES.toFloat()).coerceIn(0f, 1f)
            SettingsCard(
                icon = Icons.Rounded.Storage,
                title = stringResource(R.string.settings_cache),
                subtitle = "فضای اشغال‌شده: ${formatBytesFa(cacheUsageBytes)} از ۵۰۰ مگابایت"
            ) {
                LinearProgressIndicator(
                    progress = { fraction },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(4.dp)),
                    color = MaterialTheme.colorScheme.secondary,
                    trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
                )
                Spacer(modifier = Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = onClearCache,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.testTag("settings_clear_cache_button")
                    ) {
                        Icon(Icons.Rounded.CleaningServices, contentDescription = null, modifier = Modifier.size(17.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.settings_clear_cache))
                    }
                    OutlinedButton(
                        onClick = onClearSearchHistory,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                        modifier = Modifier.testTag("settings_clear_history_button")
                    ) {
                        Icon(Icons.Rounded.DeleteSweep, contentDescription = null, modifier = Modifier.size(17.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("پاک‌سازی جستجوها")
                    }
                }
            }
        }

        item(key = "auto_info_card") {
            SettingsCard(
                icon = Icons.Rounded.DirectionsCar,
                title = stringResource(R.string.settings_android_auto),
                subtitle = "سرویس Media3 بومی فعال است: داغ‌ترین آهنگ‌ها، پادکست‌ها، آرشیو شوها، نشان‌شده‌ها و فایل‌های آفلاین شما مستقیماً روی مانیتور خودرو و کلیدهای فرمان در دسترس هستند."
            ) {}
        }

        item(key = "about_card") {
            SettingsCard(
                icon = Icons.Rounded.Info,
                title = stringResource(R.string.settings_about),
                subtitle = "نسخه ۱.۴ نیتیو • طراحی‌شده با Jetpack Compose، Media3 و دیتابیس آفلاین Room"
            ) {}
        }
    }
}

@Composable
private fun SettingsCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    content: @Composable () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(text = title, style = MaterialTheme.typography.titleMedium)
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(10.dp))
            content()
        }
    }
}
