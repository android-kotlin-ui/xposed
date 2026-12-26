package net.ankio.xposed.lib.bridge

import android.content.pm.ApplicationInfo
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedInterface.Chain
import io.github.libxposed.api.XposedInterface.ExceptionMode
import io.github.libxposed.api.XposedInterface.HookBuilder
import io.github.libxposed.api.XposedInterface.HookHandle
import io.github.libxposed.api.XposedInterface.Hooker
import io.github.libxposed.api.XposedInterface.Invoker
import java.lang.reflect.Executable
import java.lang.reflect.InvocationTargetException
import java.lang.reflect.Method
import java.lang.reflect.Proxy
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList

/** modern 测试驱动：按 libxposed 文档的拦截器链语义实现用到的那部分 [XposedInterface] */
object FakeXposed {
    private class Hook(val hooker: Hooker, val mode: ExceptionMode)

    private val hooks = ConcurrentHashMap<Executable, CopyOnWriteArrayList<Hook>>()

    /** 模拟「注册尚未返回，方法已被其他线程调用」 */
    var onHooked: ((Executable) -> Unit)? = null

    /** 仍然有效的 Hook，对应热重载时框架交给新代码的旧句柄 */
    val handles = CopyOnWriteArrayList<HookHandle>()

    fun reset() {
        hooks.clear()
        handles.clear()
        XposedBridge.framework = framework
    }

    fun hookCount() = hooks.values.sumOf { it.size }

    fun invoke(method: Method, thisObject: Any?, vararg args: Any?): Any? =
        proceed(method, hooks[method].orEmpty().toList(), thisObject, args)

    private fun proceed(method: Method, rest: List<Hook>, thisObject: Any?, args: Array<out Any?>): Any? {
        val hook = rest.firstOrNull() ?: return invokeOriginal(method, thisObject, args)
        val chain = stub<Chain> { name, params ->
            when (name) {
                "getExecutable" -> method
                "getThisObject" -> thisObject
                "getArgs" -> args.toList()
                "proceed" -> {
                    @Suppress("UNCHECKED_CAST")
                    val next = if (params.isEmpty()) args else params[0] as Array<Any?>
                    proceed(method, rest.drop(1), thisObject, next)
                }
                else -> error("unexpected Chain.$name")
            }
        }
        return try {
            hook.hooker.intercept(chain)
        } catch (e: Throwable) {
            // PROTECTIVE 会吞掉回调抛出的异常并当作没有 Hook
            if (hook.mode == ExceptionMode.PASSTHROUGH) throw e
            proceed(method, rest.drop(1), thisObject, args)
        }
    }

    private fun invokeOriginal(method: Method, thisObject: Any?, args: Array<out Any?>): Any? =
        try {
            method.invoke(thisObject, *args)
        } catch (e: InvocationTargetException) {
            throw e.targetException
        }

    val framework = stub<XposedInterface> { name, params ->
        when (name) {
            "hook" -> builder(params[0] as Executable)
            "getInvoker" -> invoker(params[0] as Method)
            "log" -> null
            "getModuleApplicationInfo" -> ApplicationInfo().apply { sourceDir = "/module.apk" }
            else -> error("unexpected XposedInterface.$name")
        }
    }

    private fun builder(target: Executable): HookBuilder {
        var mode = ExceptionMode.DEFAULT
        lateinit var self: HookBuilder
        self = stub<HookBuilder> { name, params ->
            when (name) {
                "setExceptionMode" -> self.also { mode = params[0] as ExceptionMode }
                "intercept" -> {
                    val hook = Hook(params[0] as Hooker, mode)
                    val list = hooks.computeIfAbsent(target) { CopyOnWriteArrayList() }
                    list += hook
                    onHooked?.invoke(target)
                    lateinit var handle: HookHandle
                    handle = stub<HookHandle> { n, p ->
                        when (n) {
                            "unhook" -> { list -= hook; handles.removeIf { it === handle }; null }
                            "equals" -> handle === p[0]
                            "hashCode" -> System.identityHashCode(hook)
                            else -> error("unexpected HookHandle.$n")
                        }
                    }
                    handle.also { handles += it }
                }
                else -> error("unexpected HookBuilder.$name")
            }
        }
        return self
    }

    private fun invoker(method: Method): Invoker<*, *> {
        lateinit var self: Invoker<*, *>
        self = stub<Invoker<*, *>> { name, params ->
            when (name) {
                "setType" -> self.also { check(params[0] == Invoker.Type.ORIGIN) }
                "invoke" -> {
                    @Suppress("UNCHECKED_CAST")
                    invokeOriginal(method, params[0], params[1] as Array<Any?>)
                }
                else -> error("unexpected Invoker.$name")
            }
        }
        return self
    }

    private inline fun <reified T> stub(crossinline body: (String, Array<Any?>) -> Any?): T =
        Proxy.newProxyInstance(javaClass.classLoader, arrayOf(T::class.java)) { _, method, args ->
            body(method.name, args ?: emptyArray())
        } as T
}
