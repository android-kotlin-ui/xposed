/*
 * Copyright (c) 2026 ankio(ankio@ankio.net)
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *         http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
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
 * 单次 Dex 适配过程的进度弹窗。
 *
 * 由 [net.ankio.xposed.lib.hook.utils.AdaptationUtils] 按次创建实例，避免全局单例状态冲突。
 * 通过 [Application.ActivityLifecycleCallbacks] 等待首个 [Activity] 后再显示，防止 BadTokenException。
 */
class AdaptationProgressDialog {

    private var dialog: AlertDialog? = null
    private var messageView: TextView? = null
    private var progressBar: ProgressBar? = null
    private var lifecycleCallbacks: Application.ActivityLifecycleCallbacks? = null

    /**
     * 注册生命周期回调，在目标应用首个 Activity `onResume` 时弹出不可取消的进度对话框。
     *
     * @param app 目标应用 [Application]
     * @param appName 显示在对话框标题中的应用名
     */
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

    /**
     * 更新进度条与当前正在匹配的规则名。
     *
     * @param found 已命中的规则数
     * @param total 规则总数
     * @param ruleName 刚命中的规则 [net.ankio.xposed.lib.dex.model.Clazz.name]
     */
    fun updateProgress(found: Int, total: Int, ruleName: String) {
        withMain {
            if (dialog?.isShowing != true) return@withMain
            messageView?.text = "正在适配 ($found/$total)\n$ruleName"
            progressBar?.max = total.coerceAtLeast(1)
            progressBar?.progress = found
        }
    }

    /**
     * 将弹窗切换为结果展示（隐藏进度条），可选延迟后自动关闭。
     *
     * @param message 结果文案（成功/失败/错误）
     * @param dismissAfterMs 大于 0 时在主线程延迟 [dismiss] 的毫秒数
     */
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

    /** 关闭弹窗并释放 View 引用。 */
    fun dismiss() {
        withMain {
            runCatching { dialog?.dismiss() }
            dialog = null
            messageView = null
            progressBar = null
        }
    }

    /**
     * 注销未触发的生命周期回调并 [dismiss]。
     *
     * @param app 注册过回调的 [Application]
     */
    fun dismissAndUnregister(app: Application) {
        withMain {
            unregisterLifecycle(app)
            dismiss()
        }
    }

    /** 取消 [Application.ActivityLifecycleCallbacks] 注册。 */
    private fun unregisterLifecycle(app: Application) {
        lifecycleCallbacks?.let { app.unregisterActivityLifecycleCallbacks(it) }
        lifecycleCallbacks = null
    }

    /**
     * 在指定 [Activity] 上创建并显示 AlertDialog。
     *
     * @param activity 用于获取 Context 的 Activity
     * @param appName 对话框标题中的应用名
     */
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
