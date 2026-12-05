package com.xda.nachonotch.views

import android.content.Context
import android.content.SharedPreferences
import android.graphics.Color
import android.os.Build
import android.view.Gravity
import android.view.View
import android.view.WindowInsetsController
import android.view.WindowManager
import android.view.WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
import android.view.WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
import android.view.WindowManager.LayoutParams.MATCH_PARENT
import com.xda.nachonotch.services.BackgroundHandler
import com.xda.nachonotch.util.EnvironmentManager
import com.xda.nachonotch.util.PrefManager
import com.xda.nachonotch.util.environmentManager
import com.xda.nachonotch.util.prefManager
import com.xda.nachonotch.util.startService

class TopOverlay(context: Context) : BaseOverlay(context, backgroundColor = Color.BLACK) {
    override val params: WindowManager.LayoutParams = super.params.apply {
        gravity = Gravity.TOP
        width = MATCH_PARENT
        height = context.prefManager.statusBarHeight

        updateLightIconsState()
    }

    override val listenKeys: List<String>
        get() = listOf(PrefManager.STATUS_HEIGHT)

    override fun onSharedPreferenceChanged(sharedPreferences: SharedPreferences?, key: String?) {
        super.onSharedPreferenceChanged(sharedPreferences, key)

        when (key) {
            PrefManager.FORCE_LIGHT_STATUS_BAR_ICONS -> {
                params.updateLightIconsState()
                updateStatusBarAppearance()

                hide {
                    show()
                }
            }
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        updateStatusBarAppearance()

        if (!BackgroundHandler.isCreated) {
            context.startService()
        }
    }

    // Keep the status-bar overlay from receiving touches while Force Light is enabled.
    // Do not use FLAG_DIM_BEHIND: its system dim layer caused rejected touches on
    // the affected Android 14 device.
    override fun update() {
        if (context.prefManager.forceLightStatusBarIcons) {
            params.flags = params.flags or FLAG_NOT_TOUCHABLE or FLAG_NOT_TOUCH_MODAL
            params.alpha = params.alpha.coerceAtMost(0.79f)
        } else {
            params.flags = params.flags and FLAG_NOT_TOUCHABLE.inv()
        }
        super.update()
    }

    override fun onUpdateParams() {
        params.height = context.prefManager.statusBarHeight
    }

    override fun canAdd(): Boolean {
        return context.prefManager.isEnabled
    }

    override fun canShow(): Boolean {
        return !context.environmentManager.hasAllStatuses(EnvironmentManager.EnvironmentStatus.STATUS_IMMERSIVE)
                && checkLandscape()
    }

    private fun updateStatusBarAppearance() {
        val forceLightIcons = context.prefManager.forceLightStatusBarIcons
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            windowInsetsController?.setSystemBarsAppearance(
                if (forceLightIcons) 0 else WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS,
                WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS,
            )
        } else {
            @Suppress("DEPRECATION")
            systemUiVisibility = if (forceLightIcons) {
                systemUiVisibility and View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR.inv()
            } else {
                systemUiVisibility or View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
            }
        }
    }

    private fun WindowManager.LayoutParams.updateLightIconsState() {
        val forceLightIcons = context.prefManager.forceLightStatusBarIcons

        // Preserve the tested touch-through behavior without FLAG_DIM_BEHIND.
        flags = if (forceLightIcons) {
            flags or FLAG_NOT_TOUCH_MODAL
        } else {
            flags and FLAG_NOT_TOUCH_MODAL.inv()
        }

        // Match the original implementation: set the status-bar appearance on
        // this overlay's LayoutParams. This hidden field is accessed reflectively
        // because it is not part of the public SDK API.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            try {
                val insetsFlagsField = WindowManager.LayoutParams::class.java
                    .getDeclaredField("insetsFlags")
                    .apply { isAccessible = true }
                val insetsFlagsObject = insetsFlagsField.get(this)
                val appearanceField = insetsFlagsObject.javaClass
                    .getDeclaredField("appearance")
                    .apply { isAccessible = true }
                val currentAppearance = appearanceField.getInt(insetsFlagsObject)
                val lightStatusBars = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
                appearanceField.setInt(
                    insetsFlagsObject,
                    if (forceLightIcons) currentAppearance or lightStatusBars
                    else currentAppearance and lightStatusBars.inv()
                )
            } catch (_: ReflectiveOperationException) {
                // Keep the overlay functional if an OEM changes the hidden fields.
            } catch (_: SecurityException) {
                // Keep the overlay functional if reflective access is restricted.
            }
        }

        dimAmount = 0f
    }
}
