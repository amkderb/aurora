package com.ace.aurora

import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings

object DefaultBrowser {
    fun isDefault(ctx: Context): Boolean {
        return try {
            if (Build.VERSION.SDK_INT >= 29) {
                val rm = ctx.getSystemService(Context.ROLE_SERVICE) as? RoleManager
                rm?.isRoleHeld(RoleManager.ROLE_BROWSER) == true
            } else {
                val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://example.com"))
                intent.addCategory(Intent.CATEGORY_BROWSABLE)
                val res = ctx.packageManager.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)
                res?.activityInfo?.packageName == ctx.packageName
            }
        } catch (_: Throwable) {
            false
        }
    }

    fun statusLine(ctx: Context): String =
        if (isDefault(ctx)) "Aurora is your default browser" else "Aurora isn't your default browser"

    fun requestIntent(ctx: Context): Intent? {
        return try {
            if (Build.VERSION.SDK_INT >= 29) {
                val rm = ctx.getSystemService(Context.ROLE_SERVICE) as? RoleManager
                if (rm != null && rm.isRoleAvailable(RoleManager.ROLE_BROWSER)) {
                    rm.createRequestRoleIntent(RoleManager.ROLE_BROWSER)
                } else {
                    Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS)
                }
            } else {
                Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS)
            }
        } catch (_: Throwable) {
            try {
                Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS)
            } catch (_: Throwable) {
                null
            }
        }
    }
}
