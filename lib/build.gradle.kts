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

plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.serialization)
    `maven-publish`
}

group = findProperty("GROUP") ?: "com.github.android-kotlin-ui.xposed"
version = findProperty("VERSION_NAME") ?: "unspecified"

android {
    namespace = "net.ankio.xposed.lib"
    compileSdk {
        version = release(36) {
            minorApiLevel = 1
        }
    }

    defaultConfig {
        minSdk = 30

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        consumerProguardFiles("consumer-rules.pro")
    }

    // 两套 Xposed API 各出一个 AAR，差异只在 src/legacy 和 src/modern 的 bridge 包
    flavorDimensions += "xposed"
    productFlavors {
        create("legacy") {
            dimension = "xposed"
            isDefault = true
        }
        create("modern") { dimension = "xposed" }
    }

    buildTypes {
        release {
            // lib 默认不开启 R8；若改为 true，使用 proguard-rules.pro（不精简、不混淆）
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
    }

    publishing {
        singleVariant("legacyRelease") { withSourcesJar() }
        singleVariant("modernRelease") { withSourcesJar() }
    }
}

afterEvaluate {
    publishing {
        publications {
            // 旧坐标 lib 保持为 legacy，已接入的模块升级后行为不变
            mapOf("legacy" to "lib", "modern" to "lib-modern").forEach { (flavor, artifact) ->
                create<MavenPublication>(flavor) {
                    from(components["${flavor}Release"])
                    groupId = project.group.toString()
                    artifactId = artifact
                    version = project.version.toString()
                }
            }
        }
    }
}

dependencies {
    "legacyCompileOnly"(libs.xposed)
    "modernCompileOnly"(libs.libxposed.api)
    implementation(libs.dexlib2)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.coroutines.android)
    testImplementation(libs.junit)
    "testModernImplementation"(libs.libxposed.api)
}
