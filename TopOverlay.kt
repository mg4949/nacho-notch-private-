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
    // Android 12+ rejects some touches passing through fully opaque untrusted overlays,
    // so cap the overlay window opacity below the default 0.8 obscuring threshold.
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
        // Do not use FLAG_DIM_BEHIND: on some Android 14/OEM builds its system dim
        // layer can cause touches outside this status-bar overlay to be rejected.
        // Keep the overlay non-modal while Force Light is enabled.
        flags = if (forceLightIcons) {
            flags or FLAG_NOT_TOUCH_MODAL
        } else {
            flags and FLAG_NOT_TOUCH_MODAL.inv()
        }

        // The public WindowInsetsController API also marks this window as
        // controlling system-bar appearance. Writing insetsFlags.appearance
        // alone is insufficient because it does not set that control flag.
        // The controller is available after this View has been attached.

        dimAmount = 0f
    }
}