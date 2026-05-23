plugins {
    `kotlin-dsl`
    `java-gradle-plugin`
}

repositories {
    google()
    mavenCentral()
    gradlePluginPortal()
}

gradlePlugin {
    plugins {
        create("xposed") {
            id = "net.ankio.xposed"
            implementationClass = "net.ankio.xposed.gradle.XposedPlugin"
        }
    }
}

dependencies {
    compileOnly("com.android.tools.build:gradle-api:9.2.1")
    compileOnly("com.android.tools.build:gradle:9.2.1")
}
