package net.ankio.xposed.lib.bridge

import de.robv.android.xposed.XposedBridge
import java.lang.reflect.Member

/** legacy 测试驱动：转到同名替身 [XposedBridge] */
object FakeXposed {
    /** 模拟「注册尚未返回，方法已被其他线程调用」 */
    var onHooked: ((Member) -> Unit)?
        get() = XposedBridge.onHooked?.let { it::accept }
        set(value) { XposedBridge.onHooked = value?.let { f -> java.util.function.Consumer { f(it) } } }

    fun reset() = XposedBridge.reset()
    fun invoke(method: Member, thisObject: Any?, vararg args: Any?): Any? = XposedBridge.invoke(method, thisObject, *args)
    fun hookCount() = XposedBridge.HOOKS.values.sumOf { it.size }
}
