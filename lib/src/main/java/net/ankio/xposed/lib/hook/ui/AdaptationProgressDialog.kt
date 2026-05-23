/*
 * Copyright (c) 2026 ankio(ankio@ankio.net)
 * Licensed under the Apache License, Version 2.0 (the "License");
 */

package net.ankio.xposed.lib.hook.ui

import android.app.Activity
import android.app.AlertDialog
import android.app.Application
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import net.ankio.xposed.lib.hook.utils.CoroutineUtils.Companion.withMain

/**
 * 单次适配过程的进度弹窗，由 [net.ankio.xposed.lib.hook.utils.AdaptationUtils] 按次创建。
 */
class AdaptationProgressDialog {

    private var dialog: AlertDialog? = null
    private var messageView: TextView? = null
    private var progressBar: ProgressBar? = null
    private var lifecycleCallbacks: Application.ActivityLifecycleCallbacks? = null

    fun showWhenActivityReady(app: Application, appName: String) {
        withMain {
            if (dialog?.isShowing == true) return@withMain
            unregisterLifecycle(app)

            val callbacks = object : Application.ActivityLifecycleCallbacks {
                override fun onActivityResumed(activity: Activity) {
                    app.unregisterActivityLifecycleCallbacks(this)
                    lifecycleCallbacks = null
                    if (dialog?.isShowing == true) return
                    createDialog(activity, appName)
                }

                override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {}
                override fun onActivityStarted(activity: Activity) {}
                override fun onActivityPaused(activity: Activity) {}
                override fun onActivityStopped(activity: Activity) {}
                override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) {}
                override fun onActivityDestroyed(activity: Activity) {}
            }
            lifecycleCallbacks = callbacks
            app.registerActivityLifecycleCallbacks(callbacks)
        }
    }

    fun updateProgress(found: Int, total: Int, ruleName: String) {
        withMain {
            if (dialog?.isShowing != true) return@withMain
            messageView?.text = "正在适配 ($found/$total)\n$ruleName"
            progressBar?.max = total.coerceAtLeast(1)
            progressBar?.progress = found
        }
    }

    fun showResult(message: String, dismissAfterMs: Long = 0L) {
        withMain {
            if (dialog?.isShowing != true) return@withMain
            messageView?.text = message
            progressBar?.visibility = View.GONE
            if (dismissAfterMs > 0L) {
                messageView?.postDelayed({ dismiss() }, dismissAfterMs)
            }
        }
    }

    fun dismiss() {
        withMain {
            runCatching { dialog?.dismiss() }
            dialog = null
            messageView = null
            progressBar = null
        }
    }

    fun dismissAndUnregister(app: Application) {
        withMain {
            unregisterLifecycle(app)
            dismiss()
        }
    }

    private fun unregisterLifecycle(app: Application) {
        lifecycleCallbacks?.let { app.unregisterActivityLifecycleCallbacks(it) }
        lifecycleCallbacks = null
    }

    private fun createDialog(activity: Activity, appName: String) {
        val density = activity.resources.displayMetrics.density
        val pad = (24 * density).toInt()

        val message = TextView(activity).apply {
            text = "正在适配，请稍候…"
            gravity = Gravity.CENTER_HORIZONTAL
        }
        val bar = ProgressBar(
            activity,
            null,
            android.R.attr.progressBarStyleHorizontal,
        ).apply {
            max = 100
            progress = 0
            isIndeterminate = false
        }

        val content = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad / 2, pad, pad / 2)
            addView(message)
            addView(bar)
        }

        dialog = AlertDialog.Builder(activity)
            .setTitle("$appName 正在适配")
            .setView(content)
            .setCancelable(false)
            .create()
            .also { it.show() }

        messageView = message
        progressBar = bar
    }
}
