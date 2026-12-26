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
    alias(libs.plugins.android.application)
    id("net.ankio.xposed")
}

android {
    namespace = "net.ankio.xposed.demo"
    compileSdk {
        version = release(36) {
            minorApiLevel = 1
        }
    }

    defaultConfig {
        applicationId = "net.ankio.xposed.demo"
        minSdk = 30
        targetSdk = 36
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildFeatures {
        buildConfig = true
    }

    // legacy：旧版 API 82；modern：新版 libxposed API 102。applicationId 相同，用户装其中一个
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
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
}

xposed {
    entryClass.set("net.ankio.xposed.demo.DemoXposedEntry")
    moduleDescription.set("xposed 演示：Dex 规则测试")
    minXposedVersion.set(93)
    scope(
        "com.mutangtech.qianji",
        "android",
        "net.ankio.xposed.demo",
    )
}

dependencies {
    implementation(project(":lib"))
    "legacyCompileOnly"(libs.xposed)
    "modernCompileOnly"(libs.libxposed.api)
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.core.ktx)
    implementation(libs.material)
    testImplementation(libs.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
}