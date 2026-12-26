# xposed

[![JitPack](https://jitpack.io/v/android-kotlin-ui/xposed.svg)](https://jitpack.io/#android-kotlin-ui/xposed)

Android Xposed / LSPosed 模块开发库。帮你自动生成模块元数据、挂接 Application、Dex 混淆适配，并提供统一的 Hook 工具链。

同一份模块代码可以同时打出旧版 API（82）和新版 API（102）两个安装包，见[新旧两版 API](#新旧两版-api)。

**适合谁用**：正在写 Xposed 模块、需要 Hook 第三方 App（尤其类名被混淆）的开发者。

---

## 目录

- [环境要求](#环境要求)
- [接入项目](#接入项目)
- [新旧两版 API](#新旧两版-api)
- [整体流程](#整体流程)
- [Gradle 插件 `xposed { }`](#gradle-插件-xposed--)
- [入口类 `App`](#入口类-app)
- [Hook 目标 `HookerManifest`](#hook-目标-hookermanifest)
- [功能 Hook `PartHooker`](#功能-hook-parthooker)
- [Hook 工具 `Hooker`](#hook-工具-hooker)
- [Dex 混淆适配](#dex-混淆适配)
- [适配后取类名 `HookerClazz`](#适配后取类名-hookerclazz)
- [运行时上下文 `AppRuntime`](#运行时上下文-appruntime)
- [本地存储 `DataUtils`](#本地存储-datautils)
- [日志 `Logger`](#日志-logger)
- [其他工具](#其他工具)
- [Release 混淆](#release-混淆)
- [常见问题](#常见问题)

---

## 环境要求

| 项目 | 要求 |
|------|------|
| Android | `minSdk 30` |
| 构建 | AGP 8+、Kotlin |
| 运行 | LSPosed 等 Xposed 兼容框架 |
| 编译 | legacy：`de.robv.android.xposed:api:82`；modern：`io.github.libxposed:api:102.0.0`（均为 `compileOnly`） |

---

## 接入项目

### 1. 仓库

**`settings.gradle.kts`：**

```kotlin
pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
        maven { url = uri("https://jitpack.io") }
    }
    resolutionStrategy {
        eachPlugin {
            if (requested.id.id == "net.ankio.xposed") {
                useModule("com.github.android-kotlin-ui.xposed:xposed-plugin:${requested.version}")
            }
        }
    }
}

dependencyResolutionManagement {
    repositories {
        google()
        mavenCentral()
        maven { url = uri("https://jitpack.io") }
        maven { url = uri("https://api.xposed.info/") }
    }
}
```

> 版本号见 [JitPack](https://jitpack.io/#android-kotlin-ui/xposed) 最新 Tag，lib 与 plugin 请保持一致。

### 2. 依赖与插件

**`app/build.gradle.kts`：**

```kotlin
plugins {
    alias(libs.plugins.android.application)
    id("net.ankio.xposed") version "1.0.0"
}

dependencies {
    implementation("com.github.android-kotlin-ui.xposed:lib:1.0.0")
    compileOnly("de.robv.android.xposed:api:82")
}

xposed {
    entryClass.set("com.example.myapp.MyXposedEntry")
    moduleDescription.set("我的 Xposed 模块")
    scope("com.target.app", "com.example.myapp")  // Gradle 脚本里没有 BuildConfig，写包名字面量
}
```

以上只出旧版安装包。要同时支持新版 API，看[新旧两版 API](#新旧两版-api)。

### 3. 最小代码结构

```
app/src/main/java/com/example/myapp/
├── MyXposedEntry.kt      # 继承 App，Xposed 入口
├── hook/
│   ├── TargetAppHooker.kt   # 继承 HookerManifest
│   └── FeatureHooker.kt     # 继承 PartHooker
└── rules/
    └── TargetRules.kt       # Clazz 规则（可选，有混淆时需要）
```

---

## 新旧两版 API

| | legacy | modern |
|---|---|---|
| Xposed API | `de.robv.android.xposed` 82 | `io.github.libxposed` 102 |
| 声明的框架最低版本 | `xposedminversion` = 93 | `minApiVersion` = 102 |
| 依赖坐标 | `lib` | `lib-modern` |
| 入口声明 | `assets/xposed_init` 和 Manifest meta-data | `META-INF/xposed/{java_init.list,module.prop,scope.list}` |
| 系统进程的作用域 | `android` 和 `system` | `system` |
| 更新后不重启生效 | 不支持 | 支持，见[热重载](#热重载仅-modern) |

新版框架**禁止**模块调用 `de.robv.android.xposed`，所以两版不能合成一个包，要分开打包，由用户按自己的框架下载。两个包的 `applicationId` 相同，可以互相覆盖安装。

### 同时出两个包

声明 `legacy`、`modern` 两个 flavor。插件认 `modern` 这个名字：叫这个名字的生成新版元数据，其余一律生成旧版。

```kotlin
android {
    flavorDimensions += "xposed"
    productFlavors {
        create("legacy") { dimension = "xposed"; isDefault = true }
        create("modern") { dimension = "xposed" }
    }
}

dependencies {
    "legacyImplementation"("com.github.android-kotlin-ui.xposed:lib:<版本>")
    "legacyCompileOnly"("de.robv.android.xposed:api:82")

    "modernImplementation"("com.github.android-kotlin-ui.xposed:lib-modern:<版本>")
    "modernCompileOnly"("io.github.libxposed:api:102.0.0")
}
```

`./gradlew assembleRelease` 会同时产出两个 APK。只出新版时，只声明 `modern` 一个 flavor。

### 代码怎么写

`App`、`Hooker`、`PartHooker` 等在两版里完全一样。要直接用 Xposed API 时，从 `net.ankio.xposed.lib.bridge` 引入，不要引 `de.robv`：

| 名字 | legacy | modern |
|------|--------|--------|
| `XposedHelpers` | 框架原类 | 库自带，只有下列函数 |
| `XposedBridge` | 框架原类 | `hookMethod`、`invokeOriginalMethod`、`log` |
| `MethodHook` | `XC_MethodHook` | 同名回调 |
| `MethodHookParam` | `XC_MethodHook.MethodHookParam` | 成员同名，没有 `setObjectExtra` |
| `Unhook` | `XC_MethodHook.Unhook` | 框架的 `HookHandle`，都有 `unhook()` |

modern 的 `XposedHelpers` 提供：`findClass`、`findAndHookMethod(Class, …)`、`callMethod`、`callStaticMethod`、`newInstance`、`getObjectField`、`setObjectField`、`getDoubleField`、`setDoubleField`、`getStaticObjectField`。重载选择和异常类型与旧版一致；用了其他函数，modern 会编译失败。

legacy 的这些名字都是 `typealias`，直接指向框架原类，旧模块不改代码也能继续用。

### 判断当前是哪一版

```kotlin
import net.ankio.xposed.lib.bridge.isModernXposed

if (isModernXposed()) { /* modern */ } else { /* legacy */ }
```

模块自己的界面和被 Hook 的进程里都能调用。它只说明**安装的是哪个包**，不代表模块已激活；legacy 包装在同时支持两版 API 的框架上，返回的仍是 `false`。

### 热重载（仅 modern）

模块更新后，框架可以在**不重启目标进程**的情况下换上新代码。最有用的是系统进程，否则每次更新都要重启手机。

默认不启用，在目标的 `HookerManifest` 里打开：

```kotlin
class SystemHooker : HookerManifest() {
    override val packageName = "android"

    override fun onHotReload(): Boolean {
        // 在旧代码里执行：注销广播接收器、停掉自己的线程、移除加到目标应用里的 View
        return true
    }
    // ...
}
```

返回 `true` 后，框架拆掉全部旧 Hook，新代码重新走一遍 `onApplicationReady` → `hookLoadPackage()` → `PartHooker.hook()`；这时 `onApplicationReady` 在框架的后台线程执行。返回 `false` 则继续跑旧代码，直到进程重启。

以下情况不要返回 `true`：

- Hook 依赖应用启动阶段才能拿到的对象，例如启动时打开的数据库。新代码拿不到它们。
- 有清理不掉的东西，例如已经加载的 native 库还在回调模块。

框架只在 **`versionCode` 变化**时触发，调试时重复安装同一版本号不会生效。换代时有不到一秒的空窗，期间的调用不会被 Hook。每次热重载会在进程里残留一份旧代码和几个空闲线程，重启后释放。

---

## 整体流程

目标应用进程被加载时，框架按以下顺序执行（**你不需要手写这些步骤**）：

```
框架加载模块        → 记录模块 APK 路径
onLoadPackage       → 按包名/进程名匹配 hookers
setUpLogger         → 安装日志（可自定义）
等待 Application    → 挂接 Application.attach，在它的 onCreate 之后继续（系统进程直接继续）
AppRuntime.init     → 写入运行时上下文
onApplicationReady  → 你的进程级初始化（可选）
Dex 自动适配        → 首次扫描 APK，弹窗进度，成功后重启目标 App
hookLoadPackage()   → 包级 Hook
PartHooker.hook()   → 各功能 Hook
Toast（可选）       → 加载成功提示
```

---

## Gradle 插件 `xposed { }`

插件 ID：`net.ankio.xposed`。构建时**自动生成**，无需手写：

| 生成物 | 说明 |
|--------|------|
| `assets/xposed_init` | 入口类全限定名 |
| `@array/xposed_scope` | LSPosed 作用域包名列表 |
| Manifest meta-data | `xposedmodule`、`xposeddescription`、`xposedminversion`、`xposedscope` |

`modern` flavor 改为生成 `META-INF/xposed` 下的三个文件，模块描述写入 `android:description`。

### 配置项

| 属性 | 类型 | 必填 | 默认值 | 说明 |
|------|------|------|--------|------|
| `entryClass` | `String` | 是 | — | 继承 `App` 的入口类全名 |
| `moduleDescription` | `String` | 否 | `""` | 模块描述，显示在 Xposed 管理器 |
| `scope(...)` | 包名 | 否 | — | 作用域，可传多个；系统进程写 `android`，插件自动处理：legacy 补上 `system`（Vector 2.2 只认它），modern 换成 `system` |
| `generateManifest` | `Boolean` | 否 | `true` | 是否自动生成 Manifest meta-data |

```kotlin
xposed {
    entryClass.set("com.example.myapp.MyXposedEntry")
    moduleDescription.set("我的模块")
    scope("com.target.app", "com.other.app")
    // generateManifest.set(false)  // 若你想完全自己写 Manifest
}
```

---

## 入口类 `App`

继承 `App`，作为模块入口，两版 API 共用。框架回调（`handleLoadPackage`、`onPackageReady` 等）已由库接管并声明为 `final`。

### 必须实现的属性

| 属性 | 类型 | 说明 |
|------|------|------|
| `hookers` | `List<HookerManifest>` | 要 Hook 的目标应用列表 |
| `debug` | `Boolean` | 是否调试模式，写入 `AppRuntime.debugMode` |
| `showLoadSuccessToast` | `Boolean` | Hook 成功后是否在目标 App 弹 Toast；在后台线程读取，可以做 IO |
| `loadSuccessMessage` | `String` | Toast 文案 |
| `hostApplicationId` | `String` | 模块自身 `applicationId`，用于跳过对模块自身的 Toast |

### 可选覆盖

| 方法 | 说明 |
|------|------|
| `setUpLogger()` | 自定义日志，默认输出到 Logcat（标签 `XposedLib`）；此时可读 `AppRuntime.manifest` |
| `onApplicationReady(application)` | Application 就绪后、Dex 适配前调用一次，做进程级初始化；系统进程传 `null` |

### 示例

```kotlin
class MyXposedEntry : App() {

    override val hookers = listOf(TargetAppHooker())

    override val debug = BuildConfig.DEBUG

    override val showLoadSuccessToast = true

    override val loadSuccessMessage = "模块已加载"

    override val hostApplicationId = BuildConfig.APPLICATION_ID

    override fun setUpLogger() {
        Logger.install(object : Logger {
            override fun d(msg: String) = XposedBridge.log("[D] $msg")
            override fun i(msg: String) = XposedBridge.log("[I] $msg")
            override fun w(msg: String) = XposedBridge.log("[W] $msg")
            override fun e(msg: String, tr: Throwable?) = XposedBridge.log(tr ?: Exception(msg))
        })
    }
}
```

---

## Hook 目标 `HookerManifest`

每个要 Hook 的应用对应一个 `HookerManifest` 子类。

### 必须实现

| 成员 | 说明 |
|------|------|
| `packageName` | 目标包名 |
| `appName` | 显示名（日志、适配弹窗标题） |
| `hookLoadPackage()` | 包级 Hook，在 `PartHooker` 之前执行 |
| `partHookers` | `PartHooker` 列表 |
| `rules` | Dex 适配规则 `List<Clazz>`，无混淆可 `mutableListOf()` |

### 可选配置

| 成员 | 默认值 | 说明 |
|------|--------|------|
| `processName` | `""`（同包名） | 限定进程名，多进程 App 使用 |
| `systemApp` | `false` | `true` 时不弹加载成功 Toast |
| `minVersion` | `0` | 最低 `versionCode`，低于则拒绝 Hook |
| `applicationName` | `"android.app.Application"` | 已不起作用，仅为源码兼容保留；自定义 Application 会自动识别 |
| `permissions` | 空 | 预留 |
| `clazz` | 空 Map | **框架写入**，适配后的类/方法映射，不要手动改 |

### 示例

```kotlin
class TargetAppHooker : HookerManifest() {
    override val packageName = "com.target.app"
    override val appName = "目标应用"

    override fun hookLoadPackage() {
        // 例如：Hook 全局静态初始化
    }

    override var partHookers = mutableListOf(
        BillHooker(),
        LoginHooker(),
    )

    override var rules = TargetRules.all.toMutableList()

    override var minVersion = 100L
}
```

---

## 功能 Hook `PartHooker`

按功能拆分 Hook，便于单独捕获异常。框架会依次调用每个 `PartHooker.hook()`。

| 成员 | 说明 |
|------|------|
| `manifest` | 只读，当前 `HookerManifest`（懒加载） |
| `hook()` | 注册 Xposed Hook，默认空实现 |

```kotlin
class BillHooker : PartHooker() {
    override fun hook() {
        Hooker.after("com.target.app.ui.MainActivity", "onCreate") { param ->
            Logger.i("MainActivity created")
        }
    }
}
```

> 某个 `PartHooker.hook()` 抛异常时只记日志，其余 `PartHooker` 照常执行，适配缓存保留；有失败时不弹加载成功 Toast。

---

## Hook 工具 `Hooker`

对 Xposed API 的封装，**注册失败时自动 catch 并打日志**，避免 `NoSuchMethodError` 等直接崩溃框架。

`parameterTypes` 支持传 `Class<*>` 或类名字符串。未传 ClassLoader 时默认用 `AppRuntime.classLoader`。

### 基础 Hook

| 方法 | 时机 | 说明 |
|------|------|------|
| `before(clazz, method, *paramTypes) { }` | 方法执行前 | `clazz` 可为 `String` 或 `Class` |
| `after(clazz, method, *paramTypes) { }` | 方法执行后 | 同上 |

```kotlin
// 字符串类名
Hooker.before("com.target.app.Foo", "bar", String::class.java) { param ->
    param.args[0] = "modified"
}

// Class 对象（适配后推荐）
Hooker.after(clazz, "onCreate", Bundle::class.java) { param ->
    Logger.d("result = ${param.result}")
}
```

### 替换与拦截

| 方法 | 说明 |
|------|------|
| `replace(clazz, method, *paramTypes) { }` | 完全替换方法体，回调抛出的异常会传给调用方 |
| `replaceReturn(clazz, method, value, *paramTypes)` | 固定返回值 |

```kotlin
Hooker.replaceReturn("com.target.app.Util", "isVip", true)

Hooker.replace(targetClass, "check") { param ->
    param.result = false  // 返回值；不设置则返回 null，基本类型返回值必须设置
}
```

### 一次性 Hook

| 方法 | 说明 |
|------|------|
| `onceBefore(clazz, method, *paramTypes) { → Boolean }` | 回调返回 `true` 时自动 unhook |
| `onceAfter(clazz, method, *paramTypes) { → Boolean }` | 同上，after 时机；与 `onceBefore` 互不影响 |
| `onceBeforeNoParams(clazz, methodName) { }` | 按方法名匹配**所有重载**，每个重载各执行一次后 unhook，回调抛异常也算已执行 |
| `onceAfterNoParams(clazz, methodName) { }` | 同上，after 时机 |

`clazz` 参数支持 `String` 或 `Class<*>`。

### 批量 Hook

| 方法 | 说明 |
|------|------|
| `allMethodsBefore(clazz) { param, method → }` | 类上所有 declared 方法，before |
| `allMethodsAfter(clazz) { param, method → }` | 类上所有 declared 方法，after |
| `allMethodsEqBefore(clazz, methodName) { }` | 指定方法名的所有重载，before |
| `allMethodsEqAfter(clazz, methodName) { }` | 指定方法名的所有重载，after |

### 调试

| 方法 | 说明 |
|------|------|
| `watch(clazz, methodFilter?, printStack?, printArgs?, printReturn?, maxStackDepth?)` | 监视类的方法调用，输出参数/返回值/堆栈到 Logcat |
| `valueToString(value)` | 将任意对象格式化为可读字符串 |
| `param.callOriginalMethod()` | 扩展函数，在 `replace` 回调中调用原方法 |

```kotlin
Hooker.watch("com.target.app.Foo", methodFilter = "login", maxStackDepth = 8)
```

### 工具

| 方法 | 说明 |
|------|------|
| `loader(className, classLoader?)` | 加载类，默认 `AppRuntime.classLoader` |

### `MethodHookParam` 常用操作

```kotlin
Hooker.before("com.target.app.Foo", "pay", Int::class.java) { param ->
    val amount = param.args[0] as Int
    param.args[0] = 0                    // 改参数
    param.result = true                  // 改返回值（before 末尾生效）
    param.throwable = RuntimeException() // 抛异常
}
```

---

## Dex 混淆适配

目标 App 发布新版本后类名/方法名可能被混淆，通过 `Clazz` 规则在 APK 的 dex 里定位真实类名。

### 自动适配（推荐）

把规则放进 `HookerManifest.rules`，框架在 Hook 前自动处理：

1. 校验 `minVersion`
2. 读缓存（版本号、目标 APK 安装路径、规则内容都没变则跳过扫描）
3. 首次：后台扫描 APK → 目标 App 内弹窗显示进度 → 成功则**重启目标 App**
4. 结果写入 `HookerManifest.clazz`，供 `HookerClazz` / 手动读取

规则任何字段改动、目标 App 重新安装或升级，都会自动重新适配。需要强制重扫时：

```kotlin
AdaptationUtils.clearCache()
```

### 规则模型 `Clazz`

一条规则描述「如何找到一个类」。**所有非空条件之间是「与」关系**。

| 字段 | 说明 |
|------|------|
| `name` | **规则 ID**，你自己起名，用于从 `manifest.clazz[name]` 取结果；同一批规则内不可重复，重复直接报错 |
| `nameRule` | 类全名正则，如 `"com.foo.Bar"` 或 `"^\\w{2}\\..+"` |
| `type` | `""` / `"interface"` / `"abstract"` / `"enum"`；枚举的 `fields` 按**常量名**匹配，不受字段混淆影响 |
| `fields` | 必须存在的字段列表 `ClazzField` |
| `methods` | 必须存在的方法列表 `ClazzMethod` |
| `strings` | 类字节码中必须出现的字符串常量 |

### `ClazzField`（字段 / 方法参数）

| 字段 | 说明 |
|------|------|
| `name` | 字段名，空则忽略 |
| `type` | Java 全限定类型，如 `"java.lang.String"`，空则忽略 |

### `ClazzMethod`（方法）

| 字段 | 说明 |
|------|------|
| `name` | 方法名；构造函数写 `"constructor"` |
| `returnType` | 返回值类型全名 |
| `modifiers` | 与 `Method.getModifiers().toString()` 一致，如 `public static` 为 `"9"` |
| `parameters` | 参数类型列表（`ClazzField` 只填 `type` 即可） |
| `regex` | 方法名正则，整串匹配 |
| `strings` | 方法字节码内必须出现的字符串 |
| `findName` | **结果键名**，适配后通过 `method(findName)` 取真实方法名 |

### 规则示例

```kotlin
object TargetRules {
    val all = listOf(
        // 简单：类名固定
        Clazz(
            name = "MainActivity",
            nameRule = "com.target.app.ui.MainActivity",
        ),
        // 混淆：类名正则 + 方法特征
        Clazz(
            name = "UserModel",
            nameRule = "^\\w{0,2}\\..+",
            methods = listOf(
                ClazzMethod(name = "isLogin", returnType = "boolean"),
                ClazzMethod(name = "isVip", returnType = "boolean"),
            ),
        ),
        // 混淆方法：参数类型 + 方法名正则 + 字节码字符串
        Clazz(
            name = "BillParser",
            nameRule = "com.target.app.bill.Parser",
            methods = listOf(
                ClazzMethod(
                    findName = "parse",
                    parameters = listOf(ClazzField(type = "java.lang.String")),
                    regex = "^\\w{2}$",
                    strings = listOf("bill_id", "amount"),
                ),
            ),
        ),
    )
}
```

完整示例见仓库：`app/src/main/java/net/ankio/xposed/demo/rules/QianjiRules.kt`。

### 手动扫描（高级）

一般不需要，框架已封装。如需在模块 App 内测试规则：

```kotlin
val results = Dex.findClazz(
    apkPath,           // 目标 APK 路径
    classLoader,
    rules,
) { found, total, ruleName ->
    Logger.i("进度 $found/$total: $ruleName")
}
// results: Map<规则name, ClazzResult>
```

| API | 说明 |
|-----|------|
| `Dex.findClazz(path, loader, rules, onProgress?)` | 批量查找 |
| `Dex.findField(clazz, ClazzField)` | 在已加载类中找字段名 |
| `Dex.findMethod(clazz, ClazzMethod)` | 在已加载类中找方法名 |
| `Dex.clearDexCache()` | 清空 dex 解析缓存 |

### 适配结果 `ClazzResult` / `MethodResult`

```kotlin
data class ClazzResult(
    val clazzName: String,                              // 运行时类全名
    val methodResults: HashMap<String, MethodResult>,   // key = findName
)

data class MethodResult(
    val methodName: String,   // 运行时方法名
)
```

读取方式：

```kotlin
val result = AppRuntime.manifest.clazz["MainActivity"]
val className = result?.clazzName
val parseMethod = result?.methodResults?.get("parse")?.methodName
```

---

## 适配后取类名 `HookerClazz`

封装「从适配结果取 Class / 方法名」的逻辑，适合每个混淆类写一个 Helper。

| 方法 | 说明 |
|------|------|
| `clazz(name)` | 按规则 `name` 加载 `Class<*>`，失败抛异常 |
| `method(clazzName, methodName)` | 取 `findName` 对应的运行时方法名 |
| `clazz()` / `method(name)` | 用**当前子类 JVM 类名**作规则名（一般不推荐，请用 `clazz("MainActivity")`） |

```kotlin
object MainActivityHelper : HookerClazz() {
    override var rule = TargetRules.mainActivityRule  // 对应 Clazz.name

    fun hook() {
        val cls = clazz("MainActivity")
        Hooker.after(cls, "onCreate") { param ->
            Logger.i("MainActivity hooked")
        }
    }
}
```

更常见的写法——直接在 `PartHooker` 里读 `manifest.clazz`：

```kotlin
class BillHooker : PartHooker() {
    override fun hook() {
        val clsName = manifest.clazz["BillParser"]?.clazzName ?: return
        val parse = manifest.clazz["BillParser"]?.methodResults?.get("parse")?.methodName ?: return
        Hooker.after(clsName, parse, String::class.java) { /* ... */ }
    }
}
```

---

## 运行时上下文 `AppRuntime`

Hook 命中后可用，保存当前进程环境。**不要在模块自身进程依赖它**（只在目标 App 进程有效）。

| 成员 | 说明 |
|------|------|
| `application` | 目标 App 的 `Application`，可能为 `null` |
| `classLoader` | 目标进程 ClassLoader |
| `manifest` | 当前 `HookerManifest` |
| `name` | 同 `manifest.appName` |
| `modulePath` | 模块 APK 路径 |
| `moduleSoPath` | native 库目录前缀（以 `/` 结尾），框架不会填，用 `load` 前自行赋值 |
| `hostApplicationId` | 模块 applicationId |
| `debugMode` / `isDebugMode()` | 是否调试 |

| 方法 | 说明 |
|------|------|
| `attachResource(context)` | 把模块 APK assets 挂到目标 Context（读模块资源时用） |
| `restart()` | 重启目标 App 进程（适配完成后框架内部会调） |
| `load(soName)` | 从 `moduleSoPath` 加载 `lib{soName}.so` |

```kotlin
// 在 PartHooker 里读模块 assets
AppRuntime.attachResource(AppRuntime.application!!)
```

---

## 本地存储 `DataUtils`

数据存在**目标 App 的 SharedPreferences**（文件名 `HookerEnvironment`），按包名隔离。

| 方法 | 说明 |
|------|------|
| `set(key, value)` | 写字符串 |
| `get(key, def)` | 读字符串 |
| `configString(key, def)` | 同 `get` |
| `configBoolean(key, def)` | 读布尔（存 `"true"` / `"false"` 字符串） |

框架内部用于 Dex 适配缓存（`adaptation_version` 等），你也可以存自己的配置：

```kotlin
DataUtils.set("my_flag", "true")
if (DataUtils.configBoolean("my_flag")) { /* ... */ }
```

---

## 日志 `Logger`

```kotlin
Logger.d("debug")
Logger.i("info")
Logger.w("warn")
Logger.e("error")
Logger.e(exception)
```

| API | 说明 |
|-----|------|
| `Logger.install(logger)` | 替换实现，在 `App.setUpLogger()` 里调用 |
| 默认 | `NoOpLogger` → Logcat，标签 `XposedLib`，可通过 `NoOpLogger.tag` 修改 |

默认实现只写 Logcat。想让日志出现在框架管理器的「模块日志」里，方便用户导出反馈，就在自己的 `Logger` 实现里调用 `XposedBridge.log(msg)`（从 `net.ankio.xposed.lib.bridge` 引入，两版通用）。modern 版用的是框架自己的标签，在 Logcat 里搜 `XposedLib` 搜不到。

库输出的日志都是英文，用包名标识目标 App，例如 `Hook init success, com.target.app`。

---

## 其他工具

### `MessageUtils.toast(msg)`

在目标 App 主线程弹 Toast，并写一条 INFO 日志（`Toast: 文案`）。`AppRuntime.application` 为 null 时不执行。

默认用系统 Toast，要换成自己的样式就在 `onApplicationReady` 里替换：

```kotlin
MessageUtils.show = { application, msg -> MyToast.show(application, msg) }
```

### `ViewUtils.getViewById(rClass, view/activity, classLoader, id)`

通过目标 App 的 R 类反射取 `findViewById`，Hook 自定义布局时用：

```kotlin
val tv = ViewUtils.getViewById(
    "com.target.app.R\$id",
    activity,
    AppRuntime.classLoader,
    "tv_title",
) as TextView
```

### `NetSecurityUtils.allowCleartextTraffic()`

允许目标 App 明文 HTTP。框架**不会**自动调用，需要时在 `onApplicationReady()` 或 `hookLoadPackage()` 里自行调用：它会放宽整个目标 App 的网络策略。

### `CoroutineUtils.withIO { }` / `withMain { }`

库内部用于适配、Toast 等，你也可以在 Hook 里用：

```kotlin
CoroutineUtils.withIO {
    // 后台任务
    CoroutineUtils.withMain {
        MessageUtils.toast("完成")
    }
}
```

### `VersionUtils`（一般无需直接调用）

| 方法 | 说明 |
|------|------|
| `version()` | 返回目标 App `(versionCode, versionName)` |
| `check(manifest)` | 是否满足 `manifest.minVersion` |

---

## Release 混淆

引入 lib 后自带 `consumer-rules.pro`，宿主开启 `minifyEnabled true` 时**自动 keep** `net.ankio.xposed.lib.**` 和继承 `App` 的入口类，通常无需额外配置。

> [!WARNING]
> modern 包里不要自己用 lambda 调 `framework.hook(...).intercept { }`，请用 `Hooker` 或 `XposedBridge.hookMethod`。libxposed 是 `compileOnly`，R8 看不到它的接口，会把 lambda 里的 `intercept` 当成没人调用而删掉。构建照样成功，但目标进程会报 `AbstractMethodError` 崩溃；Hook 的是系统进程时手机会反复重启。**上线前务必实测 release 包**，debug 包没有这个问题。

---

## 常见问题

**LSPosed 看不到模块 / 没有作用域**  
重新编译安装 APK；确认 `xposed { scope(...) }` 非空。

**系统进程的 Hook 没生效**  
在框架里确认已勾选「系统」并重启手机（首次启用必须重启；之后的更新可以用[热重载](#热重载仅-modern)）。覆盖安装不会更新已保存的作用域，老用户升级后要手动勾选一次。

**Hook 没生效**  
看日志（默认在 Logcat 标签 `XposedLib`，协程异常在 `HookerEnvironment`）：有 `Hook init success` 说明已加载，有 `Adaptation failed` 说明适配失败，都没有说明模块没进这个进程，先检查作用域。若正在 Dex 适配，等弹窗完成并重启目标 App。

**适配一直失败**  
检查 `rules` 是否与当前 App 版本匹配；可调用 `AdaptationUtils.clearCache()` 后重试。

**某个 PartHooker 报错**  
只影响它自己，按日志 `Part hooker error` 修复后重启目标 App 即可。

**多进程 App 只 Hook 主进程**  
在 `HookerManifest` 设置 `processName = "com.target.app:push"` 等。

**自定义 Application**  
无需配置，框架在 `Application.onCreate` 之后取得实际实例；带壳应用拿到的是真正的 Application，不是壳的。

---

## 升级说明

新增 `lib-modern`（API 102）。`lib` 仍是旧版 API 82，坐标和用法不变，不需要新版就不用改任何东西。

从 1.0.0 升级时，以下行为有变化：

- `ClazzMethod.regex` 以前被忽略，现在真正参与匹配；写错的正则会导致适配失败。
- `ClazzMethod.modifiers` 以前永远匹配不上，现在可用。
- 规则 `name` 重复会抛 `IllegalArgumentException`，以前是互相覆盖后一直适配失败。
- 框架不再自动放开明文 HTTP，依赖它的模块要自己调用 `NetSecurityUtils.allowCleartextTraffic()`。
- `showLoadSuccessToast` 和 `loadSuccessMessage` 改为在后台线程读取。
- `PartHooker` 失败不再清适配缓存。
- 作用域写了 `android` 的，legacy 包会同时声明 `system`。
- 库的日志统一为英文，按旧文案搜索日志的脚本要改。
- 缓存指纹变了，升级后每个目标 App 会重新适配并重启一次。

---

## 许可证

Apache License 2.0
