package io.github.ycyx1994.qrhelper.ui

import android.app.Activity
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import io.github.ycyx1994.qrhelper.data.AccentPref
import io.github.ycyx1994.qrhelper.data.ThemePref

/**
 * 主题/accent 切换时配色平滑过渡（280ms tween）。
 * 注意：必须无条件调用（不能放在 if/else 分支里），否则 dark 切换时
 * Compose 调用点改变、动画状态重建，过渡会跳变。
 */
@Composable
private fun animColor(target: Color): Color =
    animateColorAsState(target, tween(280), label = "themeColor").value

/**
 * Material3 配色由 6 accent×明暗的完整令牌组驱动（对齐 src/app.css）。
 * secondary* 映射到 primary 容器系，让 NavigationBar 指示药丸随 accent 变色；
 * 系统栏图标明暗由 SideEffect 跟随生效主题（不再 recreate Activity）。
 */
@Composable
fun QrHelperTheme(
    themePref: ThemePref,
    accent: AccentPref,
    content: @Composable () -> Unit
) {
    val dark = when (themePref) {
        ThemePref.light -> false
        ThemePref.dark -> true
        ThemePref.system -> isSystemInDarkTheme()
    }
    val p = paletteFor(accent, dark)

    // 无条件动画（调用点稳定，dark 切换也平滑过渡）
    val primary = animColor(p.primary)
    val onPrimary = animColor(p.onPrimary)
    val primaryContainer = animColor(p.primaryContainer)
    val onPrimaryContainer = animColor(p.onPrimaryContainer)
    val bg = animColor(p.bg)
    val onBg = animColor(p.text)
    val surface = animColor(p.surface)
    val onSurface = animColor(p.text)
    val surfaceVariant = animColor(p.surface2)
    val onSurfaceVariant = animColor(p.muted)
    val outline = animColor(p.line)
    val error = animColor(if (dark) dangerDark else dangerLight)

    val scheme = if (dark) {
        darkColorScheme(
            primary = primary,
            onPrimary = onPrimary,
            primaryContainer = primaryContainer,
            onPrimaryContainer = onPrimaryContainer,
            secondary = primary,
            onSecondary = onPrimary,
            secondaryContainer = primaryContainer,
            onSecondaryContainer = onPrimaryContainer,
            background = bg,
            onBackground = onBg,
            surface = surface,
            onSurface = onSurface,
            surfaceVariant = surfaceVariant,
            onSurfaceVariant = onSurfaceVariant,
            surfaceContainer = surfaceVariant,
            surfaceContainerLow = surface,
            surfaceContainerHigh = surfaceVariant,
            surfaceContainerHighest = surfaceVariant,
            outline = outline,
            error = error
        )
    } else {
        lightColorScheme(
            primary = primary,
            onPrimary = onPrimary,
            primaryContainer = primaryContainer,
            onPrimaryContainer = onPrimaryContainer,
            secondary = primary,
            onSecondary = onPrimary,
            secondaryContainer = primaryContainer,
            onSecondaryContainer = onPrimaryContainer,
            background = bg,
            onBackground = onBg,
            surface = surface,
            onSurface = onSurface,
            surfaceVariant = surfaceVariant,
            onSurfaceVariant = onSurfaceVariant,
            surfaceContainer = surfaceVariant,
            surfaceContainerLow = surface,
            surfaceContainerHigh = surfaceVariant,
            surfaceContainerHighest = surfaceVariant,
            outline = outline,
            error = error
        )
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            (view.context as? Activity)?.window?.let { w ->
                WindowCompat.getInsetsController(w, view).apply {
                    isAppearanceLightStatusBars = !dark
                    isAppearanceLightNavigationBars = !dark
                }
            }
        }
    }

    MaterialTheme(colorScheme = scheme, content = content)
}
