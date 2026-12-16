package com.console.module.notifyshortcut

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.widget.Toast

/** 透明代理 Activity（03 §3.4）：解析包名并 getLaunchIntentForPackage 启动目标。 */
class ShortcutLaunchProxyActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val pkg = intent?.getStringExtra(EXTRA_PACKAGE).orEmpty()
        val launch = if (pkg.isNotEmpty()) packageManager.getLaunchIntentForPackage(pkg) else null
        if (launch == null) {
            Toast.makeText(this, R.string.notifyshortcut_app_missing, Toast.LENGTH_SHORT).show()
            finish()
            return
        }
        try {
            launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            startActivity(launch)
        } catch (_: Throwable) {
            Toast.makeText(this, R.string.notifyshortcut_app_missing, Toast.LENGTH_SHORT).show()
        }
        finish()
        overridePendingTransition(0, 0)
    }

    companion object {
        const val EXTRA_PACKAGE = "packageName"
    }
}
