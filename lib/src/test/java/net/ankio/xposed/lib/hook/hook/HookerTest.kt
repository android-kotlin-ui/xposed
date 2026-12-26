package net.ankio.xposed.lib.hook.hook

import net.ankio.xposed.lib.bridge.FakeXposed
import net.ankio.xposed.lib.hook.hook.Hooker.callOriginalMethod
import net.ankio.xposed.lib.hook.utils.AppRuntime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Before
import org.junit.Test

/** 宿主替身 */
class Host {
    var calls = 0
    fun pay(amount: Int, who: String): String { calls++; return "$who:$amount" }
    fun pay(amount: Int): String { calls++; return "anon:$amount" }
    fun tick(): Int { calls++; return calls }
}

/** Hook 语义。同一份用例对 legacy、modern 各跑一遍，[FakeXposed] 在各自的测试源集里模拟对应框架 */
class HookerTest {
    private val pay2 = Host::class.java.getDeclaredMethod("pay", Int::class.javaPrimitiveType, String::class.java)
    private val pay1 = Host::class.java.getDeclaredMethod("pay", Int::class.javaPrimitiveType)
    private val tick = Host::class.java.getDeclaredMethod("tick")

    @Before fun reset() {
        FakeXposed.reset()
        AppRuntime.classLoader = javaClass.classLoader!!
    }

    @Test fun beforeAndAfterTargetTheExactOverload() {
        val h = Host()
        val seen = mutableListOf<String>()
        Hooker.before(Host::class.java, "pay", Int::class.javaPrimitiveType!!, String::class.java) { p ->
            seen += "before:${p.args[0]}"; p.args[0] = (p.args[0] as Int) * 2
        }
        Hooker.after(Host::class.java.name, "pay", Int::class.javaPrimitiveType!!, "java.lang.String") { p ->
            seen += "after:${p.result}"; p.result = (p.result as String).uppercase()
        }
        assertEquals("BOB:20", FakeXposed.invoke(pay2, h, 10, "bob"))
        assertEquals(listOf("before:10", "after:bob:20"), seen)
        assertEquals("other overload untouched", "anon:5", FakeXposed.invoke(pay1, h, 5))
    }

    @Test fun beforeCanShortCircuitAndCallOriginal() {
        val h = Host()
        Hooker.before(Host::class.java, "tick") { p -> p.result = 99 }
        assertEquals(99, FakeXposed.invoke(tick, h))
        assertEquals("original skipped", 0, h.calls)
        FakeXposed.reset()
        var orig: Any? = null
        Hooker.after(Host::class.java, "tick") { p -> orig = p.callOriginalMethod() }
        assertEquals(1, FakeXposed.invoke(tick, h)); assertEquals(2, orig)
    }

    @Test fun onceHooksUnhookAfterReturningTrue() {
        val h = Host()
        var n = 0
        Hooker.onceAfter(Host::class.java, "tick") { n++; n >= 2 }
        repeat(4) { FakeXposed.invoke(tick, h) }
        assertEquals("fires until it returns true, then removed", 2, n)

        var b = 0
        Hooker.onceBefore(Host::class.java, "tick") { b++; true }
        Hooker.onceBefore(Host::class.java, "tick") { b += 10; true }  // 同键重挂替换旧回调
        repeat(3) { FakeXposed.invoke(tick, h) }
        assertEquals(10, b)

        var c = 0
        Hooker.onceAfterNoParams(Host::class.java.name, "pay") { c++ }
        FakeXposed.invoke(pay1, h, 1); FakeXposed.invoke(pay1, h, 1); FakeXposed.invoke(pay2, h, 1, "x")
        assertEquals("each overload once", 2, c)
    }

    @Test fun onceBeforeAndOnceAfterDoNotReplaceEachOther() {
        val h = Host()
        val seen = mutableListOf<String>()
        Hooker.onceBefore(Host::class.java, "tick") { seen += "before"; true }
        Hooker.onceAfter(Host::class.java, "tick") { seen += "after"; true }
        repeat(2) { FakeXposed.invoke(tick, h) }
        assertEquals(listOf("before", "after"), seen)

        seen.clear()
        Hooker.onceBeforeNoParams(Host::class.java, "tick") { seen += "before" }
        Hooker.onceAfterNoParams(Host::class.java, "tick") { seen += "after" }
        repeat(2) { FakeXposed.invoke(tick, h) }
        assertEquals(listOf("before", "after"), seen)
    }

    @Test fun onceNoParamsIsRemovedEvenWhenCallbackThrows() {
        var n = 0
        Hooker.onceBeforeNoParams(Host::class.java, "tick") { n++; error("boom") }
        repeat(3) { FakeXposed.invoke(tick, Host()) }
        assertEquals(1, n)
        assertEquals(0, FakeXposed.hookCount())
    }

    @Test fun onceIsRemovedWhenFiredBeforeRegistrationReturns() {
        var n = 0
        FakeXposed.onHooked = { m -> if (m == tick) FakeXposed.invoke(tick, Host()) }
        Hooker.onceAfter(Host::class.java, "tick") { n++; true }
        FakeXposed.onHooked = null
        repeat(2) { FakeXposed.invoke(tick, Host()) }
        assertEquals(1, n)
    }

    @Test fun throwableReachesTheCaller() {
        val h = Host()
        Hooker.before(Host::class.java, "tick") { p -> p.throwable = IllegalStateException("blocked") }
        val e = assertThrows(IllegalStateException::class.java) { FakeXposed.invoke(tick, h) }
        assertEquals("blocked", e.message)
        assertEquals("original skipped", 0, h.calls)

        FakeXposed.reset()
        Hooker.replace(Host::class.java, "tick") { error("from replace") }
        assertThrows(IllegalStateException::class.java) { FakeXposed.invoke(tick, h) }

        FakeXposed.reset()
        Hooker.after(Host::class.java, "tick") { p -> if (p.throwable != null) p.result = -1 }
        Hooker.before(Host::class.java, "tick") { p -> p.throwable = IllegalStateException() }
        assertEquals("after can swallow it", -1, FakeXposed.invoke(tick, h))
    }

    @Test fun callbackErrorsDoNotAffectTheHost() {
        val h = Host()
        Hooker.before(Host::class.java, "tick") { p -> p.result = 99; error("boom") }
        Hooker.after(Host::class.java, "tick") { p -> p.result = 99; error("boom") }
        assertEquals("real result survives", 1, FakeXposed.invoke(tick, h))
    }

    @Test fun bulkHooksReplaceAndErrors() {
        val h = Host()
        val names = mutableListOf<String>()
        Hooker.allMethodsEqBefore(Host::class.java, "pay") { _, m -> names += m.parameterCount.toString() }
        FakeXposed.invoke(pay1, h, 1); FakeXposed.invoke(pay2, h, 1, "a")
        assertEquals(listOf("1", "2"), names)
        FakeXposed.reset()
        val all = mutableSetOf<String>()
        Hooker.allMethodsAfter(Host::class.java) { _, m -> all += m.name }
        FakeXposed.invoke(tick, h)
        assertEquals(setOf("tick"), all)

        FakeXposed.reset()
        Hooker.replaceReturn(Host::class.java.name, "tick", 7)
        assertEquals(7, FakeXposed.invoke(tick, h))
        Hooker.replace(Host::class.java, "pay", Int::class.javaPrimitiveType!!) { }
        assertEquals("no Unit leaks into host", null, FakeXposed.invoke(pay1, h, 3))
        FakeXposed.reset()
        Hooker.replace(Host::class.java, "pay", Int::class.javaPrimitiveType!!) { p -> p.result = "r${p.args[0]}" }
        assertEquals("r3", FakeXposed.invoke(pay1, h, 3))

        // 不存在的类/参数类型只记录错误，不抛出
        Hooker.after("no.such.Clazz", "x") { }
        Hooker.before(Host::class.java.name, "pay", "no.such.Type") { }
        Hooker.after(Host::class.java.name, "pay", 42) { }
        assertEquals(1, FakeXposed.hookCount())
    }
}
