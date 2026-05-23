/*
 * Copyright (c) 2026 ankio(ankio@ankio.net)
 * Licensed under the Apache License, Version 2.0 (the "License");
 */

package net.ankio.xposed.demo

import android.os.Bundle
import android.view.View
import android.widget.ProgressBar
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.button.MaterialButton
import net.ankio.xposed.demo.rules.QianjiRules
import java.util.concurrent.Executors

class DexTestActivity : AppCompatActivity() {

    private val executor = Executors.newSingleThreadExecutor()

    private lateinit var tvStatus: TextView
    private lateinit var tvResult: TextView
    private lateinit var progressBar: ProgressBar
    private lateinit var btnStart: MaterialButton

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_dex_test)
        title = getString(R.string.dex_test_title)

        tvStatus = findViewById(R.id.tvStatus)
        tvResult = findViewById(R.id.tvResult)
        progressBar = findViewById(R.id.progressBar)
        btnStart = findViewById(R.id.btnStart)

        btnStart.setOnClickListener { startTest() }
    }

    private fun startTest() {
        btnStart.isEnabled = false
        progressBar.visibility = View.VISIBLE
        progressBar.progress = 0
        tvResult.text = ""
        tvStatus.setText(R.string.dex_test_idle)

        val total = QianjiRules.all.size
        progressBar.max = total

        executor.execute {
            try {
                val result = DexTestRunner.run(this) { found, ruleTotal, ruleName ->
                    runOnUiThread {
                        progressBar.progress = found
                        tvStatus.text = getString(R.string.dex_test_running, found, ruleTotal)
                        appendLine("✓ $ruleName")
                    }
                }

                val report = buildString {
                    appendLine("APK: ${DexTestRunner.ASSET_APK}")
                    appendLine("规则总数: $total")
                    appendLine("命中: ${result.found.size}")
                    appendLine("未命中: ${result.missing.size}")
                    appendLine()
                    appendLine("=== 命中 ===")
                    result.found.forEach { (name, clazzResult) ->
                        appendLine("$name -> ${clazzResult.clazzName}")
                        clazzResult.methodResults.forEach { (methodKey, methodResult) ->
                            appendLine("  $methodKey -> ${methodResult.methodName}")
                        }
                    }
                    if (result.missing.isNotEmpty()) {
                        appendLine()
                        appendLine("=== 未命中 ===")
                        result.missing.forEach { appendLine("✗ $it") }
                    }
                }

                runOnUiThread {
                    tvStatus.text = getString(
                        R.string.dex_test_done,
                        result.found.size,
                        total,
                    )
                    tvResult.text = report
                    progressBar.progress = total
                    btnStart.isEnabled = true
                }
            } catch (e: Exception) {
                runOnUiThread {
                    tvStatus.text = getString(R.string.dex_test_failed, e.message ?: e.javaClass.simpleName)
                    appendLine("错误: ${e.stackTraceToString()}")
                    btnStart.isEnabled = true
                }
            }
        }
    }

    private fun appendLine(line: String) {
        tvResult.append(line)
        tvResult.append("\n")
    }

    override fun onDestroy() {
        executor.shutdownNow()
        super.onDestroy()
    }
}
