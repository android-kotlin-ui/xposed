# XposedLib

[![JitPack](https://jitpack.io/v/AnkioTomas/XposedLib.svg)](https://jitpack.io/#AnkioTomas/XposedLib)
[![GitHub](https://img.shields.io/github/v/tag/AnkioTomas/XposedLib?label=release)](https://github.com/AnkioTomas/XposedLib)

Android Xposed 模块开发库：封装 Hook 生命周期、Dex 混淆适配、日志与 Gradle 元数据生成，减少样板代码。

仓库地址：[github.com/AnkioTomas/XposedLib](https://github.com/AnkioTomas/XposedLib)

## 模块结构

| 模块 | 说明 |
|------|------|
| **`lib`** | 核心库（`App` 入口、`HookerManifest`、`Dex` 规则扫描、`Hooker` 工具等） |
| **`xposed-plugin`** | Gradle 插件 `net.ankio.xposed`，自动生成 `xposed_init`、作用域、`AndroidManifest` meta-data |
| **`app`** | 演示模块（钱迹 Dex 规则测试等） |

## 特性

- **统一入口**：继承 `App`，配置 `hookers` 即可，框架处理包名匹配、Application 挂接、适配与 Hook 启动
- **Dex 自动适配**：按 `Clazz` 规则扫描目标 APK，缓存适配结果，首次适配显示进度弹窗并重启目标应用
- **Gradle 插件**：无需手写 `assets/xposed_init` 与 Xposed manifest meta-data
- **ProGuard**：`consumer-rules.pro` 在宿主开启混淆时完整保留 lib 代码

## 环境要求

- Android `minSdk 30`
- AGP 8+（本仓库使用 9.2.1）
- Kotlin 2.x
- Xposed 兼容框架（LSPosed / EdXposed 等），编译期依赖 `de.robv.android.xposed:api`

---

## JitPack 发布与依赖

Maven 坐标前缀：`com.github.AnkioTomas.XposedLib`

### 1. 发布到 JitPack

1. 仓库地址：[https://github.com/AnkioTomas/XposedLib](https://github.com/AnkioTomas/XposedLib)
2. 打开 [jitpack.io/#AnkioTomas/XposedLib](https://jitpack.io/#AnkioTomas/XposedLib)，点击 **Look up** 添加仓库
3. 推送 Git Tag（如 `1.0.0`），在 JitPack 页面选择对应 Tag 触发构建

> 构建配置见 [`jitpack.yml`](jitpack.yml)，会发布 **`lib`**（AAR）与 **`xposed-plugin`**（Gradle 插件）两个构件。  
> `gradle.properties` 中 `GROUP=com.github.AnkioTomas.XposedLib` 已配置，一般无需修改。

### 2. 依赖 lib（AAR）

**`settings.gradle.kts`：**

```kotlin
dependencyResolutionManagement {
    repositories {
        google()
        mavenCentral()
        maven { url = uri("https://jitpack.io") }
        maven { url = uri("https://api.xposed.info/") }
    }
}
```

**`app/build.gradle.kts`：**

```kotlin
dependencies {
    implementation("com.github.AnkioTomas.XposedLib:lib:1.0.0")
    compileOnly("de.robv.android.xposed:api:82")
}
```

将 `1.0.0` 替换为你在 JitPack 上成功的 Tag 版本。

### 3. 使用 Gradle 插件（JitPack）

JitPack 发布的是 `xposed-plugin` 构件，需通过 `resolutionStrategy` 映射到插件 ID `net.ankio.xposed`：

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
                useModule("com.github.AnkioTomas.XposedLib:xposed-plugin:${requested.version}")
            }
        }
    }
}
```

**`app/build.gradle.kts`：**

```kotlin
plugins {
    alias(libs.plugins.android.application)
    id("net.ankio.xposed") version "1.0.0"
}

xposed {
    entryClass.set("com.example.myapp.MyXposedEntry")
    moduleDescription.set("我的 Xposed 模块")
    scope("com.target.app")
}
```

### 发布构件一览

| 构件 | Maven 坐标 | 说明 |
|------|------------|------|
| lib | `com.github.AnkioTomas.XposedLib:lib:<tag>` | Android 库 AAR |
| xposed-plugin | `com.github.AnkioTomas.XposedLib:xposed-plugin:<tag>` | Gradle 插件 JAR |

---

## 在其他项目中使用（源码 / Composite Build）

除 JitPack 外，也可通过源码引用：[github.com/AnkioTomas/XposedLib](https://github.com/AnkioTomas/XposedLib)

### 方式一：引用本仓库的 `lib` + `xposed-plugin`（推荐）

目录示例：

```
workspace/
├── XposedLib/          # git clone git@github.com:AnkioTomas/XposedLib.git
│   ├── lib/
│   └── xposed-plugin/
└── YourApp/
    ├── settings.gradle.kts
    └── app/
```

**`YourApp/settings.gradle.kts`：**

```kotlin
pluginManagement {
    includeBuild("../XposedLib/xposed-plugin")
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositories {
        google()
        mavenCentral()
        maven { url = uri("https://api.xposed.info/") }
    }
}

rootProject.name = "YourApp"
include(":app")
include(":xposedlib")
project(":xposedlib").projectDir = file("../XposedLib/lib")
```

**`YourApp/app/build.gradle.kts`：**

```kotlin
plugins {
    alias(libs.plugins.android.application)
    id("net.ankio.xposed")
}

dependencies {
    implementation(project(":xposedlib"))
    compileOnly("de.robv.android.xposed:api:82")
}
```

路径 `../XposedLib` 请按你机器上的实际相对路径调整。

> **注意**：`lib` 模块依赖 Kotlin Serialization，若单独引用，需在 `lib/build.gradle.kts` 中保留 `kotlin-serialization` 插件（本仓库已配置）。

### 方式二：将 `lib` 与 `xposed-plugin` 拷入你的工程

1. 复制 `lib/` → `YourApp/xposedlib/`（或任意模块名）
2. 复制 `xposed-plugin/` → `YourApp/xposed-plugin/`
3. `settings.gradle.kts` 中 `includeBuild("xposed-plugin")` 与 `include(":xposedlib")`
4. `app` 按下文配置插件与 `implementation(project(":xposedlib"))`

---

## App 模块配置

### 1. 应用 Gradle 插件

**`app/build.gradle.kts`：**

```kotlin
plugins {
    alias(libs.plugins.android.application)
    id("net.ankio.xposed")   // 来自 includeBuild("xposed-plugin")
}

dependencies {
    implementation(project(":lib"))           // 或 composite 替换后的坐标
    compileOnly("de.robv.android.xposed:api:82")
}
```

### 2. 配置 `xposed { }`

```kotlin
xposed {
    // 必填：Xposed 入口类，必须继承 net.ankio.xposed.lib.hook.App
    entryClass.set("com.example.myapp.MyXposedEntry")

    // 模块描述（写入 xposeddescription）
    moduleDescription.set("我的 Xposed 模块")

    // 最低 Xposed 接口版本，默认 93
    minXposedVersion.set(93)

    // 作用域包名（写入 @array/xposed_scope）
    scope(
        "com.target.app",
        "net.ankio.xposed.demo",  // 可选：模块自身
    )

    // 是否自动生成 Xposed manifest meta-data，默认 true
    // generateManifest.set(true)
}
```

插件会在构建时自动生成：

| 产物 | 内容 |
|------|------|
| `assets/xposed_init` | `entryClass` 全限定名 |
| `res/values/xposed_generated.xml` | `xposed_scope` 字符串数组 |
| Manifest overlay | `xposedmodule`、`xposeddescription`、`xposedminversion`、`xposedscope` |

**不要**在 `src/main/assets` 手写 `xposed_init`，**不要**在 Manifest 手写上述 meta-data（除非 `generateManifest.set(false)`）。

### 3. 编写入口类

```kotlin
class MyXposedEntry : App() {

    override val hookers = listOf(MyAppHooker())

    override val debug = BuildConfig.DEBUG

    override val showLoadSuccessToast = true

    override val loadSuccessMessage = "模块已加载"

    override val hostApplicationId = BuildConfig.APPLICATION_ID

    // 可选：自定义日志，默认走 android.util.Log
    // override fun setUpLogger() {
    //     Logger.install(myLogger)
    // }
}
```

### 4. 编写 Hook 目标清单

```kotlin
class MyAppHooker : HookerManifest() {
    override val packageName = "com.target.app"
    override val appName = "目标应用"

  override fun hookLoadPackage() {
        // 包级 Hook，在 PartHooker 之前执行
    }

    override var partHookers = mutableListOf<PartHooker>(
        MyFeatureHooker(),
    )

    override var rules = mutableListOf<Clazz>(
        // Dex 定位规则，见 app/.../rules/QianjiRules.kt
    )

    override var minVersion = 0L  // 最低 versionCode，0 表示不限制
}
```

```kotlin
class MyFeatureHooker : PartHooker() {
    override fun hook() {
        Hooker.after("com.target.app.SomeClass", "someMethod") { param ->
            // ...
        }
    }
}
```

---

## 在本仓库构建

```bash
./gradlew :app:assembleDebug
```

安装 APK 后，在 LSPosed 中启用模块并勾选作用域包名。

---

## 混淆配置

`lib` 已提供：

- **`lib/consumer-rules.pro`**：宿主 app 开启 `minifyEnabled true` 时自动合并，保留 `net.ankio.xposed.lib.**`
- **`lib/proguard-rules.pro`**：若 lib 自身 release 开启 R8，则不精简、不混淆 lib 内容

宿主 app 开启混淆示例：

```kotlin
buildTypes {
    release {
        isMinifyEnabled = true
        proguardFiles(
            getDefaultProguardFile("proguard-android-optimize.txt"),
            "proguard-rules.pro",
        )
    }
}
```

`lib` 的 consumer 规则会随 AAR 传递，一般无需在 app 里重复 keep lib 包名。

---

## 核心 API 一览

| 类型 | 说明 |
|------|------|
| `App` | Xposed 入口基类，`hookers` / `debug` / Toast 等 |
| `HookerManifest` | 单包 Hook 配置：包名、规则、PartHooker 列表 |
| `PartHooker` | 功能级 Hook 单元 |
| `Hooker` | Xposed Hook 封装（before / after / replace / watch 等） |
| `Dex.findClazz` | 按 `Clazz` 规则扫描 APK |
| `AdaptationUtils` | 自动适配与 SharedPreferences 缓存 |
| `HookerClazz` | 适配完成后按规则名取 Class / 方法名 |
| `Logger` | 可注入的日志门面，默认 `NoOpLogger` → Logcat |

---

## 插件在其他仓库的目录示例

```
your-project/
├── settings.gradle.kts      # includeBuild("../XposedLib/xposed-plugin")
├── app/
│   └── build.gradle.kts     # plugins { id("net.ankio.xposed") }
└── lib/                     # 可选：拷贝或 composite 引用 XposedLib/lib
```

```
XposedLib/                   # 与本项目并列或作为 git submodule
├── lib/
└── xposed-plugin/
```

---

## 许可证

Apache License 2.0（见各模块源文件头）
