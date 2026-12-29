package com.hot20s.launcher.ui.views

import android.app.Dialog
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.Window
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.graphics.ColorUtils
import com.hot20s.launcher.R
import com.hot20s.launcher.data.AppRepository
import com.hot20s.launcher.model.AppEntry
import com.hot20s.launcher.ui.DisplayUtils
import com.hot20s.launcher.ui.LauncherPalette
import com.hot20s.launcher.ui.ThemeEngine

object GlassMenus {

    fun showAppMenu(
        context: Context,
        app: AppEntry,
        repo: AppRepository,
        palette: LauncherPalette,
        isOnHome: Boolean,
        onAddToHome: (() -> Unit)? = null,
        onRemoveFromHome: (() -> Unit)? = null,
        onHide: () -> Unit
    ) {
        val dialog = createGlassSheet(context, palette)
        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = ThemeEngine.glassDrawable(
                menuSurfaceColor(palette),
                palette.glassBorder,
                DisplayUtils.dpF(context, 28f),
                DisplayUtils.dp(context, 1f)
            )
            setPadding(
                DisplayUtils.dp(context, 14f),
                DisplayUtils.dp(context, 14f),
                DisplayUtils.dp(context, 14f),
                DisplayUtils.dp(context, 12f)
            )
        }

        // App Header
        val header = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(
                DisplayUtils.dp(context, 8f),
                DisplayUtils.dp(context, 4f),
                DisplayUtils.dp(context, 8f),
                DisplayUtils.dp(context, 12f)
            )
        }
        val iconView = ImageView(context).apply {
            val cached = repo.getCachedIcon(app)
            if (cached != null) {
                setImageDrawable(cached)
            } else {
                repo.loadIconAsync(app) { icon ->
                    if (isAttachedToWindow) setImageDrawable(icon)
                }
            }
        }
        val iconSz = DisplayUtils.dp(context, 42f)
        header.addView(iconView, LinearLayout.LayoutParams(iconSz, iconSz))

        val titleCol = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
        }
        titleCol.addView(TextView(context).apply {
            text = app.label
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f)
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setTextColor(palette.textPrimary)
        })
        titleCol.addView(TextView(context).apply {
            text = app.packageName
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            setTextColor(palette.textSecondary)
            maxLines = 1
        })
        header.addView(titleCol, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
            leftMargin = DisplayUtils.dp(context, 12f)
        })
        root.addView(header)

        // Divider
        root.addView(divider(context, palette))

        // App dynamic / manifest shortcuts if permitted
        val shortcuts = repo.getAppShortcuts(app)
        if (shortcuts.isNotEmpty()) {
            for (sc in shortcuts) {
                val label = (sc.shortLabel ?: sc.longLabel)?.toString() ?: continue
                root.addView(actionRow(context, R.drawable.ic_chevron_right, label, palette.accent, palette.textPrimary) {
                    dialog.dismiss()
                    repo.launchShortcut(sc)
                })
            }
            root.addView(divider(context, palette))
        }

        if (isOnHome && onRemoveFromHome != null) {
            root.addView(actionRow(context, R.drawable.ic_close, "Remove from Home", palette.textPrimary, palette.textPrimary) {
                dialog.dismiss()
                onRemoveFromHome()
            })
        } else if (!isOnHome && onAddToHome != null) {
            root.addView(actionRow(context, R.drawable.ic_add, "Add to Home screen", palette.accent, palette.textPrimary) {
                dialog.dismiss()
                onAddToHome()
            })
        }

        root.addView(actionRow(context, R.drawable.ic_info, "App info", palette.textPrimary, palette.textPrimary) {
            dialog.dismiss()
            repo.openAppInfo(app)
        })

        root.addView(actionRow(context, R.drawable.ic_hide, "Hide from drawer", palette.textPrimary, palette.textPrimary) {
            dialog.dismiss()
            onHide()
        })

        if (!app.isSystemApp) {
            val danger = if (palette.isDark) 0xFFF87171.toInt() else 0xFFDC2626.toInt()
            root.addView(actionRow(context, R.drawable.ic_delete, "Uninstall", danger, danger) {
                dialog.dismiss()
                repo.uninstallApp(app)
            })
        }

        showDialogWithMargins(dialog, root, palette, context)
    }

    fun showWallpaperMenu(
        context: Context,
        palette: LauncherPalette,
        onSettings: () -> Unit,
        onWallpaper: () -> Unit,
        onRefresh: () -> Unit,
        onResetLayout: () -> Unit
    ) {
        val dialog = createGlassSheet(context, palette)
        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = ThemeEngine.glassDrawable(
                menuSurfaceColor(palette),
                palette.glassBorder,
                DisplayUtils.dpF(context, 28f),
                DisplayUtils.dp(context, 1f)
            )
            setPadding(
                DisplayUtils.dp(context, 14f),
                DisplayUtils.dp(context, 16f),
                DisplayUtils.dp(context, 14f),
                DisplayUtils.dp(context, 14f)
            )
        }

        root.addView(TextView(context).apply {
            text = "Home Screen"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f)
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setTextColor(palette.textPrimary)
            setPadding(
                DisplayUtils.dp(context, 12f),
                DisplayUtils.dp(context, 2f),
                DisplayUtils.dp(context, 12f),
                DisplayUtils.dp(context, 10f)
            )
        })
        root.addView(divider(context, palette))

        root.addView(actionRow(context, R.drawable.ic_settings, "Launcher settings", palette.accent, palette.textPrimary) {
            dialog.dismiss()
            onSettings()
        })
        root.addView(actionRow(context, R.drawable.ic_wallpaper, "Change wallpaper", palette.textPrimary, palette.textPrimary) {
            dialog.dismiss()
            onWallpaper()
        })
        root.addView(actionRow(context, R.drawable.ic_refresh, "Refresh apps", palette.textPrimary, palette.textPrimary) {
            dialog.dismiss()
            onRefresh()
        })
        root.addView(actionRow(context, R.drawable.ic_home, "Reset home layout", palette.textSecondary, palette.textSecondary) {
            dialog.dismiss()
            onResetLayout()
        })

        showDialogWithMargins(dialog, root, palette, context)
    }

    private fun menuSurfaceColor(palette: LauncherPalette): Int {
        // Keep the glass tint and border while raising opacity so icons behind the menu
        // do not bleed through the labels.
        val alpha = when {
            palette.isAmoled -> 248
            palette.isDark -> 242
            else -> 246
        }
        return ColorUtils.setAlphaComponent(palette.glassFillStrong, alpha)
    }

    private fun createGlassSheet(context: Context, palette: LauncherPalette): Dialog {
        return Dialog(context).apply {
            requestWindowFeature(Window.FEATURE_NO_TITLE)
            window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            window?.setDimAmount(if (palette.isDark) 0.56f else 0.34f)
            window?.setGravity(Gravity.BOTTOM)
        }
    }

    private fun showDialogWithMargins(
        dialog: Dialog,
        content: View,
        palette: LauncherPalette,
        context: Context
    ) {
        DisplayUtils.showBottomSheetDialog(
            dialog = dialog,
            content = content,
            palette = palette,
            context = context,
            dimAmount = if (palette.isDark) 0.56f else 0.34f
        )
    }

    private fun divider(context: Context, palette: LauncherPalette): View {
        return View(context).apply {
            setBackgroundColor(ColorUtils.setAlphaComponent(palette.textPrimary, 24))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                DisplayUtils.dp(context, 1f)
            ).apply {
                bottomMargin = DisplayUtils.dp(context, 6f)
            }
        }
    }

    private fun actionRow(
        context: Context,
        iconRes: Int,
        label: String,
        iconTint: Int,
        textColor: Int,
        onClick: () -> Unit
    ): LinearLayout {
        return LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            isClickable = true
            isFocusable = true
            setPadding(
                DisplayUtils.dp(context, 12f),
                DisplayUtils.dp(context, 13f),
                DisplayUtils.dp(context, 12f),
                DisplayUtils.dp(context, 13f)
            )
            val icon = ImageView(context).apply {
                setImageResource(iconRes)
                setColorFilter(iconTint)
            }
            val iconSz = DisplayUtils.dp(context, 21f)
            addView(icon, LinearLayout.LayoutParams(iconSz, iconSz))
            addView(TextView(context).apply {
                text = label
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 15.5f)
                typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                setTextColor(textColor)
            }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                leftMargin = DisplayUtils.dp(context, 14f)
            })
            setOnClickListener { onClick() }
        }
    }
}
