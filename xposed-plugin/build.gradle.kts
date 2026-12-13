plugins {
    `kotlin-dsl`
    `java-gradle-plugin`
    `maven-publish`
}

group = findProperty("GROUP") ?: "com.github.android-kotlin-ui.xposed"
version = findProperty("VERSION_NAME") ?: "unspecified"

repositories {
    google()
    mavenCentral()
    gradlePluginPortal()
}

java {
    withSourcesJar()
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
