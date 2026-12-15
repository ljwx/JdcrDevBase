import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.multiplatform.library)
    `maven-publish`
}

group = providers.gradleProperty("group").getOrElse("com.github.ljwx.JdcrDevBase")
version = providers.gradleProperty("version").getOrElse("1.0.0-SNAPSHOT")

kotlin {
    compilerOptions { freeCompilerArgs.add("-Xexpect-actual-classes") }
    jvmToolchain(17)
    android {
        namespace = "com.jdcr.jdcrbase"
        compileSdk { version = release(37) { minorApiLevel = 1 } }
        minSdk = 24
        compilerOptions { jvmTarget = JvmTarget.JVM_11 }
        withHostTest {}
    }
    jvm()
    iosArm64()
    iosSimulatorArm64()
    sourceSets {
        commonMain.dependencies {
            api(libs.coroutines.core)
            api("androidx.datastore:datastore-preferences-core:1.2.1")
            implementation("org.jetbrains.kotlinx:atomicfu:0.32.1")
            implementation("org.jetbrains.kotlinx:kotlinx-datetime:0.7.1")
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
            implementation(libs.coroutines.test)
        }
        androidMain.dependencies {
            api(libs.androidx.appcompat)
            api(libs.androidx.core.ktx)
            api(libs.coroutines.android)
            api(libs.androidx.lifecycle.runtime.ktx)
            api("androidx.lifecycle:lifecycle-process:2.11.0")
            api("androidx.startup:startup-runtime:1.2.0")
            api("androidx.datastore:datastore-preferences:1.2.1")
        }
    }
}

// JitPack 会去掉 iOS 元数据 URL 中的 classifier，两个文件名均提供相同内容。
publishing.publications.withType<MavenPublication>().configureEach {
    if (name == "kotlinMultiplatform") artifactId = "base"
    if (name == "android") {
        groupId = "com.github.ljwx"
        artifactId = "JdcrDevBase"
    }
    if (name.startsWith("ios")) {
        val metadata = "${name}MetadataElements"
        artifact(providers.provider { tasks.getByName(metadata).outputs.files.singleFile }) {
            extension = "jar"
            builtBy(providers.provider { tasks.getByName(metadata) })
        }
        pom.packaging = "klib"
    }
}
