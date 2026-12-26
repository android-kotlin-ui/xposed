package net.ankio.xposed.lib.bridge

import android.app.Application
import android.os.Bundle
import io.github.libxposed.api.XposedInterface.HookHandle
import io.github.libxposed.api.XposedModuleInterface.HotReloadedParam
import io.github.libxposed.api.XposedModuleInterface.HotReloadingParam
import io.github.libxposed.api.XposedModuleInterface.ModuleLoadedParam
import io.github.libxposed.api.XposedModuleInterface.SystemServerStartingParam
import net.ankio.xposed.lib.dex.model.Clazz
import net.ankio.xposed.lib.hook.App
import net.ankio.xposed.lib.hook.api.HookerManifest
import net.ankio.xposed.lib.hook.api.PartHooker
import net.ankio.xposed.lib.hook.hook.Hooker
import net.ankio.xposed.lib.hook.utils.AppRuntime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class HotReloadTest {
    class Target {
        fun version() = "original"
    }

    private class Manifest(
        override val packageName: String,
        val version: String,
        val accept: Boolean,
    ) : HookerManifest() {
        override val appName = packageName
        override var partHookers = mutableListOf<PartHooker>()
        override var rules = mutableListOf<Clazz>()
        override fun hookLoadPackage() {
            Hooker.before(Target::class.java, "version") { it.result = version }
        }

        override fun onHotReload() = accept
    }

    private class Module(vararg manifests: HookerManifest) : App() {
        override val hookers = manifests.toList()
        override val debug = false
        override val showLoadSuccessToast = false
        override val loadSuccessMessage = ""
        override val hostApplicationId = ""
        var ready: (Application?) -> Unit = {}

        override fun onApplicationReady(application: Application?) = ready(application)

        init {
            attachFramework(FakeXposed.framework) {}
        }
    }

    private class Loaded(private val process: String, private val system: Boolean) : ModuleLoadedParam {
        override fun isSystemServer() = system
        override fun getProcessName() = process
    }

    private class Reloading : HotReloadingParam {
        var state: Any? = null
        override fun getExtras(): Bundle? = null
        override fun setSavedInstanceState(outState: Any?) {
            state = outState
        }
    }

    private class Reloaded(loaded: Loaded, private val state: Any?) : HotReloadedParam, ModuleLoadedParam by loaded {
        override fun getExtras(): Bundle? = null
        override fun getSavedInstanceState() = state
        override fun getOldHookHandles(): List<HookHandle> = FakeXposed.handles.toList()
    }

    private val loader = javaClass.classLoader!!
    private val version = Target::class.java.getDeclaredMethod("version")

    @Before fun reset() {
        FakeXposed.reset()
        AppRuntime.started = false
    }

    private fun startSystem(module: Module) {
        module.onModuleLoaded(Loaded("system", true))
        module.onSystemServerStarting(SystemServerStartingParam { loader })
    }

    /** 框架每次更新 ClassLoader 都会再回调一次 */
    @Test fun repeatedLoadCallbacksStartHooksOnce() {
        val module = Module(Manifest("android", "v1", accept = true))
        startSystem(module)
        module.onSystemServerStarting(SystemServerStartingParam { loader })
        assertEquals(1, FakeXposed.hookCount())
    }

    @Test fun systemServerSwitchesToTheNewCode() {
        val old = Module(Manifest("android", "v1", accept = true))
        startSystem(old)
        assertEquals("v1", FakeXposed.invoke(version, Target()))

        val reloading = Reloading()
        assertTrue(old.onHotReloading(reloading))
        val new = Module(Manifest("android", "v2", accept = true))
        new.onHotReloaded(Reloaded(Loaded("system", true), reloading.state))

        assertEquals("v2", FakeXposed.invoke(version, Target()))
        assertEquals("old hooks removed", 1, FakeXposed.hookCount())
        assertSame(new, XposedBridge.framework)
    }

    /** 热重载时 Application.onCreate 早就过了，不能再等它 */
    @Test fun appProcessReusesTheExistingApplication() {
        val application = Application()
        AppRuntime.init(application, loader, Manifest("com.phone", "v1", accept = true))
        AppRuntime.started = true
        val reloading = Reloading()
        assertTrue(Module().onHotReloading(reloading))

        val new = Module(Manifest("com.phone", "v2", accept = true))
        // 单测的 android.jar 没有 PackageManager，走到这里就够了，后面的流程与正常启动相同
        class Ready(val application: Application?) : Throwable()
        new.ready = { throw Ready(it) }
        val ready = assertThrows(Ready::class.java) {
            new.onHotReloaded(Reloaded(Loaded("com.phone", false), reloading.state))
        }
        assertSame(application, ready.application)
    }

    @Test fun refusesUntilHooksAreStarted() {
        AppRuntime.manifest = Manifest("com.phone", "v1", accept = true)
        assertFalse(Module().onHotReloading(Reloading()))
    }

    @Test fun refusingKeepsTheOldHooks() {
        val old = Module(Manifest("android", "v1", accept = false))
        startSystem(old)

        val reloading = Reloading()
        assertFalse(old.onHotReloading(reloading))
        assertNull(reloading.state)
        assertEquals("v1", FakeXposed.invoke(version, Target()))
    }
}
