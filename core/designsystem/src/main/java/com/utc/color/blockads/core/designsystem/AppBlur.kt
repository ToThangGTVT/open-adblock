package com.utc.color.blockads.core.designsystem

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import io.github.suqi8.coui.kmp.blur.LayerBackdrop
import io.github.suqi8.coui.kmp.blur.MaterialBlendMode
import io.github.suqi8.coui.kmp.blur.MaterialBlurStyle
import io.github.suqi8.coui.kmp.blur.ViewBlurStyle
import io.github.suqi8.coui.kmp.blur.couiMaterialBlur
import io.github.suqi8.coui.kmp.blur.couiViewBlur
import io.github.suqi8.coui.kmp.blur.isRuntimeShaderSupported
import io.github.suqi8.coui.kmp.blur.rememberLayerBackdrop
import io.github.suqi8.coui.kmp.effect.MaterialBackdropProvider
import io.github.suqi8.coui.kmp.effect.MaterialBlurBlendMode
import io.github.suqi8.coui.kmp.effect.MaterialBlurProvider
import io.github.suqi8.coui.kmp.theme.COUITheme

// The bridge between coui-blur and coui-ui from COUI's own page scaffold
// (.claude/skills/coui-app/references/scaffold.md, v2.3.0).

/** A backdrop recording a page over the window background, or null without shader support. */
@Composable
internal fun rememberPageBackdrop(): LayerBackdrop? {
    if (!isRuntimeShaderSupported()) return null
    return rememberLayerBackdrop(backgroundColor = COUITheme.colorScheme.backgroundWithCard)
}

/** Material of bars and floating buttons, which must sit outside what [backdrop] records. */
@Composable
internal fun rememberMaterialBackdrop(backdrop: LayerBackdrop?): MaterialBackdropProvider? = remember(backdrop) {
    backdrop?.let {
        MaterialBackdropProvider { spec, shape ->
            Modifier.couiViewBlur(
                backdrop = it,
                style = ViewBlurStyle(
                    blurRadiusPx = spec.blurRadiusPx,
                    layer1 = spec.layer1,
                    mode1 = spec.mode1,
                    layer2 = spec.layer2,
                    mode2 = spec.mode2,
                ),
                shape = shape,
            )
        }
    }
}

/** Material of menus, dialogs and bottom sheets opened from the page [backdrop] records. */
@Composable
internal fun rememberPanelBlur(backdrop: LayerBackdrop?): MaterialBlurProvider? = remember(backdrop) {
    backdrop?.let {
        MaterialBlurProvider { spec, shape ->
            Modifier.couiMaterialBlur(
                backdrop = it,
                style = MaterialBlurStyle(
                    blurRadiusPx = spec.blurRadiusPx,
                    mixColor = spec.mixColor,
                    blendColor = spec.blendColor,
                    blendMode = when (spec.blendMode) {
                        MaterialBlurBlendMode.Overlay -> MaterialBlendMode.Overlay
                        MaterialBlurBlendMode.ColorDodge -> MaterialBlendMode.ColorDodge
                        MaterialBlurBlendMode.GlowOverlay -> MaterialBlendMode.GlowOverlay
                        MaterialBlurBlendMode.GlowColorDodge -> MaterialBlendMode.GlowColorDodge
                    },
                ),
                shape = shape,
            )
        }
    }
}
