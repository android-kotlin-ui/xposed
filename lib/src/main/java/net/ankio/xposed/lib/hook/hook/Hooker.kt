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

package net.ankio.xposed.lib.hook.hook

import net.ankio.xposed.lib.bridge.MethodHook
import net.ankio.xposed.lib.bridge.MethodHookParam
import net.ankio.xposed.lib.bridge.Unhook
import net.ankio.xposed.lib.bridge.XposedBridge
import net.ankio.xposed.lib.bridge.XposedHelpers
import net.ankio.xposed.lib.log.Logger
import net.ankio.xposed.lib.hook.utils.AppRuntime
import java.lang.reflect.Method
import java.util.concurrent.ConcurrentHashMap

/**
 * Xposed Hook 封装工具。
 *
 * 对 [XposedHelpers.findAndHookMethod]、[XposedBridge.hookMethod] 等提供统一入口，
 * 失败时捕获 [Throwable]（含 [LinkageError]、[NoSuchMethodError]）并打日志，避免异常泄漏到框架。
 *
 * 支持 before/after/replace、一次性 Hook、全方法 Hook、调试监视 [watch] 等常用模式。
 */
object Hooker {

    /** 尚未完成的一次性 Hook；键为「方法 + 是否 before」，同键重复注册时新的替换旧的 */
    private val onceHooks = ConcurrentHashMap<Pair<Method, Boolean>, OnceHook>()

    /**
     * 加载类。
     *
     * @param clazz 全限定类名
     * @param classloader 指定 ClassLoader；为 `null` 时使用 [AppRuntime.classLoader]
     * @return 已加载的 [Class]
     */
    fun loader(clazz: String, classloader: ClassLoader? = null): Class<*> {
        return (classloader ?: AppRuntime.classLoader).loadClass(clazz)
    }

    /**
     * 将字符串或 [Class] 参数列表转换为 Hook 所需的 [Class] 数组。
     *
     * @param parameterTypes [Class] 或全限定类名字符串
     * @return 参数类型数组
     * @throws IllegalArgumentException 类型无效时
     */
    private fun buildParameterTypes(vararg parameterTypes: Any): Array<Class<*>> {
        return parameterTypes.map {
            when (it) {
                is Class<*> -> it
                is String -> {
                    try {
                        loader(it, AppRuntime.classLoader)
                    } catch (e: ClassNotFoundException) {
                        throw IllegalArgumentException("Invalid parameter type: $it", e)
                    }
                }

                else -> throw IllegalArgumentException("Invalid parameter type: $it")
            }
        }.toTypedArray()
    }

    /**
     * 在方法执行后进行钩子操作。
     * @param clazz 类的名称。
     * @param method 方法的名称。
     * @param parameterTypes 方法的参数类型。
     * @param hook 钩子函数，用于在方法执行后进行调用。
     */
    fun after(
        clazz: String,
        method: String,
        vararg parameterTypes: Any = emptyArray(),
        hook: (MethodHookParam) -> Unit
    ) {
        try {
            val loadedClass = loader(clazz, AppRuntime.classLoader)
            val types = buildParameterTypes(*parameterTypes)
            after(loadedClass, method, *types, hook = hook)
        } catch (e: ClassNotFoundException) {
            Logger.e("Class not found: $clazz", e)
        } catch (e: IllegalArgumentException) {
            Logger.e("Invalid parameter type: ${e.message}", e)
        } catch (e: Throwable) {
            Logger.e("Error hooking method after: $clazz.$method - ${e.message}", e)
        }
    }

    /**
     * 在方法执行后进行钩子操作。
     * @param clazz 类对象。
     * @param method 方法的名称。
     * @param parameterTypes 方法的参数类型。
     * @param hook 钩子函数，用于在方法执行后进行调用。
     */
    fun after(
        clazz: Class<*>,
        method: String,
        vararg parameterTypes: Class<*> = emptyArray(),
        hook: (MethodHookParam) -> Unit
    ) {
        try {
            XposedHelpers.findAndHookMethod(
                clazz,
                method,
                *parameterTypes,
                object : MethodHook() {
                    override fun afterHookedMethod(param: MethodHookParam) {
                        hook(param)
                    }
                })
        } catch (e: Throwable) {
            Logger.e("Error hooking method after: $clazz.$method - ${e.message}", e)
        }
    }

    /**
     * 在方法执行前进行钩子操作。
     * @param clazz 类的名称。
     * @param method 方法的名称。
     * @param parameterTypes 方法的参数类型。
     * @param hook 钩子函数，用于在方法执行前进行调用。
     */
    fun before(
        clazz: String,
        method: String,
        vararg parameterTypes: Any = emptyArray(),
        hook: (MethodHookParam) -> Unit
    ) {
        try {
            val loadedClass = loader(clazz, AppRuntime.classLoader)
            val types = buildParameterTypes(*parameterTypes)
            before(loadedClass, method, *types, hook = hook)
        } catch (e: ClassNotFoundException) {
            Logger.e("Class not found: $clazz", e)
        } catch (e: Throwable) {
            Logger.e("Error hooking method before: $clazz.$method - ${e.message}", e)
        }
    }

    /**
     * 在方法执行前进行钩子操作。
     * @param clazz 类对象。
     * @param method 方法的名称。
     * @param parameterTypes 方法的参数类型。
     * @param hook 钩子函数，用于在方法执行前进行调用。
     */
    fun before(
        clazz: Class<*>,
        method: String,
        vararg parameterTypes: Class<*> = emptyArray(),
        hook: (MethodHookParam) -> Unit
    ) {
        try {
            XposedHelpers.findAndHookMethod(
                clazz,
                method,
                *parameterTypes,
                object : MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        hook(param)
                    }
                })
        } catch (e: Throwable) {
            Logger.e("Error hooking method before: $clazz.$method - ${e.message}", e)
        }
    }

    /**
     * 一次性在方法执行后进行钩子操作，执行后自动解除钩子。
     * @param clazz 类对象。
     * @param method 方法的名称。
     * @param parameterTypes 方法的参数类型。
     * @param hook 钩子函数，用于在方法执行后进行调用，返回 true 时解除钩子。
     */
    fun onceAfter(
        clazz: Class<*>,
        method: String,
        vararg parameterTypes: Class<*> = emptyArray(),
        hook: (MethodHookParam) -> Boolean
    ) {
        try {
            hookOnce(clazz.getDeclaredMethod(method, *parameterTypes), before = false, hook)
        } catch (e: Throwable) {
            Logger.e("Error hooking once method after: $clazz.$method - ${e.message}", e)
        }
    }

    /**
     * 一次性在方法执行前进行钩子操作，执行后自动解除钩子。
     * @param clazz 类对象。
     * @param method 方法的名称。
     * @param parameterTypes 方法的参数类型。
     * @param hook 钩子函数，用于在方法执行前进行调用，返回 true 时解除钩子。
     */
    fun onceBefore(
        clazz: Class<*>,
        method: String,
        vararg parameterTypes: Class<*> = emptyArray(),
        hook: (MethodHookParam) -> Boolean
    ) {
        try {
            hookOnce(clazz.getDeclaredMethod(method, *parameterTypes), before = true, hook)
        } catch (e: Throwable) {
            Logger.e("Error hooking once method before: $clazz.$method - ${e.message}", e)
        }
    }

    /**
     * 将所有方法的执行前进行钩子操作。
     * @param clazz 类对象。
     * @param hook 钩子函数，用于在每个方法执行前进行调用。
     */
    fun allMethodsBefore(
        clazz: Class<*>,
        hook: (MethodHookParam, Method) -> Any?
    ) {
        clazz.declaredMethods.forEach { method ->
            try {
                XposedBridge.hookMethod(method, object : MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        hook(param, method)
                    }
                })
            } catch (e: Throwable) {
                Logger.e("Error hooking method before: ${method.name} - ${e.message}", e)
            }
        }
    }

    /**
     * 将所有方法的执行后进行钩子操作。
     * @param clazz 类对象。
     * @param hook 钩子函数，用于在每个方法执行后进行调用。
     */
    fun allMethodsAfter(
        clazz: Class<*>,
        hook: (MethodHookParam, Method) -> Any?
    ) {
        clazz.declaredMethods.forEach { method ->
            try {
                XposedBridge.hookMethod(method, object : MethodHook() {
                    override fun afterHookedMethod(param: MethodHookParam) {
                        hook(param, method)
                    }
                })
            } catch (e: Throwable) {
                Logger.e("Error hooking method after: ${method.name} - ${e.message}", e)
            }
        }
    }

    /**
     * 对指定方法名的所有方法执行前进行钩子操作。
     * @param clazz 类对象。
     * @param methodName 要钩子的方法名。
     * @param hook 钩子函数，用于在方法执行前进行调用。
     */
    fun allMethodsEqBefore(
        clazz: Class<*>,
        methodName: String,
        hook: (MethodHookParam, Method) -> Any?
    ) {
        clazz.declaredMethods.filter { it.name == methodName }.forEach { method ->
            XposedBridge.hookMethod(method, object : MethodHook() {
                override fun beforeHookedMethod(param: MethodHookParam) {
                    hook(param, method)
                }
            })
        }
    }

    /**
     * 对指定方法名的所有方法执行后进行钩子操作。
     * @param clazz 类对象。
     * @param methodName 要钩子的方法名。
     * @param hook 钩子函数，用于在方法执行后进行调用。
     */
    fun allMethodsEqAfter(
        clazz: Class<*>,
        methodName: String,
        hook: (MethodHookParam, Method) -> Any?
    ) {
        clazz.declaredMethods.filter { it.name == methodName }.forEach { method ->
            XposedBridge.hookMethod(method, object : MethodHook() {
                override fun afterHookedMethod(param: MethodHookParam) {
                    hook(param, method)
                }
            })
        }
    }

    /**
     * 将任意值转换为字符串表示形式。
     * @param value 任意值。
     * @return 字符串表示形式。
     */
    fun valueToString(value: Any?): String {
        return when (value) {
            is Array<*> -> value.joinToString(prefix = "[", postfix = "]")
            is List<*> -> value.joinToString(prefix = "[", postfix = "]")
            is Set<*> -> value.joinToString(prefix = "{", postfix = "}")
            is Map<*, *> -> value.entries.joinToString(
                prefix = "{",
                postfix = "}"
            ) { (k, v) -> "$k=$v" }

            null -> "null"
            else -> value.toString()
        }
    }

    /**
     * 替换指定方法的执行结果。
     * @param clazz 类的名称。
     * @param method 方法的名称。
     * @param parameterTypes 方法的参数类型。
     * @param hook 钩子函数，用于替换方法的执行结果。
     */
    fun replace(
        clazz: String,
        method: String,
        vararg parameterTypes: Any,
        hook: (MethodHookParam) -> Unit
    ) {
        try {
            val loadedClass = loader(clazz, AppRuntime.classLoader)
            val types = buildParameterTypes(*parameterTypes)
            replace(loadedClass, method, *types, hook = hook)
        } catch (e: ClassNotFoundException) {
            Logger.e("Class not found: $clazz", e)
        } catch (e: IllegalArgumentException) {
            Logger.e("Invalid parameter type: ${e.message}", e)
        } catch (e: Throwable) {
            Logger.e("Error replacing method: $clazz.$method - ${e.message}", e)
        }
    }

    /**
     * 替换指定类和方法的执行结果。
     * @param clazz 类对象。
     * @param method 方法的名称。
     * @param parameterTypes 方法的参数类型。
     * @param hook 钩子函数，用于替换方法的执行结果。
     */
    fun replace(
        clazz: Class<*>,
        method: String,
        vararg parameterTypes: Class<*>,
        hook: (MethodHookParam) -> Unit
    ) {
        XposedHelpers.findAndHookMethod(
            clazz,
            method,
            *parameterTypes,
            object : MethodHook() {
                override fun beforeHookedMethod(param: MethodHookParam) {
                    try {
                        hook(param)
                        // 回调没有设置结果时也要跳过原方法，此时返回 null
                        param.result = param.result
                    } catch (e: Throwable) {
                        param.throwable = e
                    }
                }
            }
        )
    }

    /**
     * 替换方法执行后的返回值。
     * @param clazz 类的名称。
     * @param method 方法的名称。
     * @param value 要替换的返回值。
     * @param parameterTypes 方法的参数类型。
     */
    fun replaceReturn(
        clazz: String,
        method: String,
        value: Any?,
        vararg parameterTypes: Any
    ) {
        try {
            val loadedClass = loader(clazz, AppRuntime.classLoader)
            val types = buildParameterTypes(*parameterTypes)
            replaceReturn(loadedClass, method, value, *types)
        } catch (e: ClassNotFoundException) {
            Logger.e("Class not found: $clazz", e)
        } catch (e: IllegalArgumentException) {
            Logger.e("Invalid parameter type: ${e.message}", e)
        } catch (e: Throwable) {
            Logger.e("Error replacing return value: $clazz.$method - ${e.message}", e)
        }
    }

    /**
     * 替换方法执行后的返回值。
     * @param clazz 类的名称。
     * @param method 方法的名称。
     * @param value 要替换的返回值。
     * @param parameterTypes 方法的参数类型。
     */
    fun replaceReturn(
        clazz: Class<*>,
        method: String,
        value: Any?,
        vararg parameterTypes: Class<*>
    ) {
        XposedHelpers.findAndHookMethod(
            clazz,
            method,
            *parameterTypes,
            object : MethodHook() {
                override fun beforeHookedMethod(param: MethodHookParam) {
                    param.result = value
                }
            }
        )
    }

    /**
     * 调用原始方法执行，只有在replace里面可能需要。
     * 一般情况下使用 before函数并使用it.setResult(null)来阻止方法执行。
     */
    fun MethodHookParam.callOriginalMethod(): Any? {
        return XposedBridge.invokeOriginalMethod(this.method, this.thisObject, this.args)
    }

    /** 注册一次性 Hook：[hook] 返回 true 后解除 */
    private fun hookOnce(
        method: Method,
        before: Boolean,
        hook: (MethodHookParam) -> Boolean
    ) {
        val key = method to before
        val once = OnceHook(before, hook)
        onceHooks.put(key, once)?.cancel()
        once.attach(XposedBridge.hookMethod(method, once))
    }

    private class OnceHook(
        private val before: Boolean,
        private val hook: (MethodHookParam) -> Boolean
    ) : MethodHook() {

        @Volatile
        private var done = false

        @Volatile
        private var unhook: Unhook? = null

        /** 方法可能在注册返回前就被其他线程触发，所以要补查一次 [done] */
        fun attach(handle: Unhook) {
            unhook = handle
            if (done) handle.unhook()
        }

        fun cancel() {
            done = true
            unhook?.unhook()
        }

        override fun beforeHookedMethod(param: MethodHookParam) {
            if (before) fire(param)
        }

        override fun afterHookedMethod(param: MethodHookParam) {
            if (!before) fire(param)
        }

        private fun fire(param: MethodHookParam) {
            if (done || !hook(param)) return
            cancel()
            onceHooks.values.remove(this)
        }
    }

    /** 对名为 [methodName] 的每个重载各注册一次；回调抛异常也算已执行 */
    private fun hookOnceByName(
        clazz: Any,
        methodName: String,
        before: Boolean,
        hook: (MethodHookParam) -> Unit
    ) {
        try {
            val targetClass = when (clazz) {
                is String -> loader(clazz)
                is Class<*> -> clazz
                else -> throw IllegalArgumentException("Invalid class type")
            }
            targetClass.declaredMethods.filter { it.name == methodName }.forEach { method ->
                hookOnce(method, before) { param ->
                    try {
                        hook(param)
                    } catch (e: Throwable) {
                        Logger.e("Error in once hook: $method", e)
                    }
                    true
                }
            }
        } catch (e: Throwable) {
            Logger.e("Error hooking method: $clazz.$methodName", e)
        }
    }

    /**
     * 一次性在方法执行前进行Hook，按方法名匹配所有重载，每个重载各执行一次
     * @param clazz 要Hook的类（可以是Class对象或类名字符串）
     * @param methodName 要Hook的方法名
     * @param hook Hook处理函数
     */
    fun onceBeforeNoParams(
        clazz: Any,
        methodName: String,
        hook: (MethodHookParam) -> Unit
    ) = hookOnceByName(clazz, methodName, before = true, hook)

    /**
     * 一次性在方法执行后进行Hook，按方法名匹配所有重载，每个重载各执行一次
     * @param clazz 要Hook的类（可以是Class对象或类名字符串）
     * @param methodName 要Hook的方法名
     * @param hook Hook处理函数
     */
    fun onceAfterNoParams(
        clazz: Any,
        methodName: String,
        hook: (MethodHookParam) -> Unit
    ) = hookOnceByName(clazz, methodName, before = false, hook)

    /**
     * 监视类的所有方法调用，打印详细信息
     * @param clazz 类名或类对象
     * @param methodFilter 方法名过滤器，只监视包含此关键字的方法（不区分大小写），null表示监视所有方法
     * @param printStack 是否打印调用堆栈
     * @param printArgs 是否打印参数
     * @param printReturn 是否打印返回值
     * @param maxStackDepth 堆栈打印深度，默认5层
     */
    fun watch(
        clazz: Any,
        methodFilter: String? = null,
        printStack: Boolean = true,
        printArgs: Boolean = true,
        printReturn: Boolean = true,
        maxStackDepth: Int = 5
    ) {
        try {
            val targetClass = when (clazz) {
                is String -> loader(clazz, AppRuntime.classLoader)
                is Class<*> -> clazz
                else -> throw IllegalArgumentException("Invalid class type: must be String or Class<*>")
            }

            Logger.d("Watching class: ${targetClass.name}")
            Logger.d("Watch options: filter=${methodFilter ?: "none"}")
            Logger.d("Watch options: stack=$printStack, args=$printArgs, return=$printReturn")

            var hookedCount = 0
            targetClass.declaredMethods
                .filter { method ->
                    methodFilter == null || method.name.contains(methodFilter, ignoreCase = true)
                }
                .forEach { method ->
                    try {
                        XposedBridge.hookMethod(method, object : MethodHook() {
                            override fun beforeHookedMethod(param: MethodHookParam) {
                                val sb = StringBuilder()
                                sb.append("\n" + "=".repeat(80) + "\n")
                                sb.append("Method called: ${targetClass.simpleName}.${method.name}\n")
                                sb.append("=".repeat(80) + "\n")

                                // 打印调用堆栈
                                if (printStack) {
                                    sb.append("Stack trace:\n")
                                    val stackTrace = Thread.currentThread().stackTrace
                                    stackTrace.take(maxStackDepth + 3).drop(3)
                                        .forEachIndexed { index, element ->
                                            if (index < maxStackDepth) {
                                                sb.append("   ${index + 1}. ${element.className}.${element.methodName}")
                                                sb.append("(${element.fileName}:${element.lineNumber})\n")
                                            }
                                        }
                                }

                                // 打印参数
                                if (printArgs && param.args.isNotEmpty()) {
                                    sb.append("\nArguments:\n")
                                    method.parameterTypes.forEachIndexed { index, paramType ->
                                        val argValue = param.args.getOrNull(index)
                                        sb.append(
                                            "   [$index] ${paramType.simpleName} = ${
                                                formatValue(
                                                    argValue
                                                )
                                            }\n"
                                        )
                                    }
                                } else if (printArgs) {
                                    sb.append("\nArguments: none\n")
                                }

                                Logger.d(sb.toString())
                            }

                            override fun afterHookedMethod(param: MethodHookParam) {
                                // 打印返回值
                                if (printReturn) {
                                    val sb = StringBuilder()
                                    sb.append(
                                        "Return value: ${method.returnType.simpleName} = ${
                                            formatValue(
                                                param.result
                                            )
                                        }\n"
                                    )
                                    sb.append("=".repeat(80) + "\n")
                                    Logger.d(sb.toString())
                                }
                            }
                        })
                        hookedCount++
                    } catch (e: Throwable) {
                        Logger.e("Failed to hook method: ${method.name}", e)
                    }
                }

            Logger.d("Watching $hookedCount method(s)")

        } catch (e: Throwable) {
            Logger.e("Watch failed: ${e.message}", e)
        }
    }

    /**
     * 格式化值用于打印
     * 通用格式化函数，不依赖特定类型
     */
    private fun formatValue(value: Any?): String {
        return try {
            when (value) {
                null -> "null"
                is String -> "\"$value\""
                is CharSequence -> "\"$value\""
                is Number -> value.toString()
                is Boolean -> value.toString()
                is Array<*> -> "[${
                    value.take(3).joinToString(", ")
                }${if (value.size > 3) "..." else ""}] (${value.size})"

                is Collection<*> -> "[${
                    value.take(3).joinToString(", ")
                }${if (value.size > 3) "..." else ""}] (${value.size})"

                else -> {
                    val className = value.javaClass.simpleName
                    "$className@${Integer.toHexString(value.hashCode())} -> ${value.toString()}"
                }
            }
        } catch (e: Throwable) {
            // 任何格式化错误都不应该导致hook崩溃
            "Error:${e.javaClass.simpleName}"
        }
    }


}
