import java.util.Properties

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.compose.multiplatform)
    alias(libs.plugins.compose.compiler)
    alias(libs.plugins.ksp)
}

val localProps = Properties().apply {
    val f = rootProject.file("local.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}
fun desktopProp(key: String, env: String): String =
    localProps.getProperty(key) ?: System.getenv(env).orEmpty()

val lastFmApiKey = desktopProp("lastfm.apiKey", "LASTFM_API_KEY")
val lastFmApiSecret = desktopProp("lastfm.apiSecret", "LASTFM_API_SECRET")
val lastFmExtraApiKeys = desktopProp("lastfm.extraApiKeys", "LASTFM_EXTRA_API_KEYS")
val lastFmProxyUrl = desktopProp("lastfm.proxyUrl", "LASTFM_PROXY_URL")

val generateDesktopLastFmConfig = tasks.register("generateDesktopLastFmConfig") {
    val outputDir = layout.buildDirectory.dir("generated/lastFmConfig/kotlin")
    outputs.dir(outputDir)
    inputs.property("apiKey", lastFmApiKey)
    inputs.property("apiSecret", lastFmApiSecret)
    inputs.property("extraApiKeys", lastFmExtraApiKeys)
    inputs.property("proxyUrl", lastFmProxyUrl)
    doLast {
        fun esc(s: String) = s.replace("\\", "\\\\").replace("\"", "\\\"")
        val file = outputDir.get().file("com/stash/desktop/di/GeneratedLastFmConfig.kt").asFile
        file.parentFile.mkdirs()
        file.writeText(
            """
            package com.stash.desktop.di

            internal object GeneratedLastFmConfig {
                const val API_KEY = "${esc(lastFmApiKey)}"
                const val API_SECRET = "${esc(lastFmApiSecret)}"
                const val EXTRA_API_KEYS = "${esc(lastFmExtraApiKeys)}"
                const val PROXY_URL = "${esc(lastFmProxyUrl)}"
            }
            """.trimIndent(),
        )
    }
}

kotlin {
    jvm("desktop") {
        mainRun {
            mainClass.set("com.stash.desktop.MainKt")
        }
    }

    sourceSets {
        val desktopMain by getting {
            kotlin.srcDir(generateDesktopLastFmConfig)
            dependencies {
                implementation(project(":core:model"))
                implementation(project(":core:common"))
                implementation(project(":core:addons"))
                implementation(project(":core:network"))
                implementation(project(":core:auth"))
                implementation(project(":core:data"))
                implementation(project(":core:media"))
                implementation(project(":core:ui"))

                implementation(project(":data:spotify"))
                implementation(project(":data:ytmusic"))
                implementation(project(":data:lyrics"))
                implementation(project(":data:download"))
                implementation(project(":data:soundcloud"))
                implementation(project(":data:cloud"))

                implementation(project(":feature:home"))
                implementation(project(":feature:listening"))
                implementation(project(":feature:community"))
                implementation(project(":feature:record"))
                implementation(project(":feature:nowplaying"))
                implementation(project(":feature:library"))
                implementation(project(":feature:search"))
                implementation(project(":feature:sync"))
                implementation(project(":feature:settings"))

                implementation(compose.desktop.currentOs)
                implementation(compose.material3)
                implementation(compose.foundation)
                implementation(compose.ui)
                implementation(compose.materialIconsExtended)
                implementation(compose.components.resources)

                implementation(libs.coil.compose)
                implementation(libs.coil.network.okhttp)
                implementation(libs.lifecycle.runtime.compose)
                implementation(libs.lifecycle.viewmodel.compose)
                implementation(libs.lifecycle.viewmodel.savedstate)
                implementation(libs.kotlinx.coroutines.core)
                implementation(libs.kotlinx.coroutines.swing)
                implementation(libs.kotlinx.serialization.json)
                implementation(libs.datastore.preferences)
                implementation(libs.okhttp)

                implementation(libs.jna)
                implementation(libs.jna.platform)
                implementation(libs.dagger)
                implementation(libs.room.runtime)
                implementation(libs.sqlite.bundled)
            }
        }
    }
}

dependencies {
    add("kspDesktop", libs.dagger.compiler)
    add("kspDesktop", libs.room.compiler)
}

compose.desktop {
    application {
        mainClass = "com.stash.desktop.MainKt"
        nativeDistributions {
            targetFormats(
                org.jetbrains.compose.desktop.application.dsl.TargetFormat.Dmg,
                org.jetbrains.compose.desktop.application.dsl.TargetFormat.Msi,
                org.jetbrains.compose.desktop.application.dsl.TargetFormat.Deb
            )
            packageName = "Stash"
            packageVersion = "1.0.0"
            description = "Stash — Lossless music player & library manager"
            vendor = "Stash"

            macOS {
                bundleID = "com.stash.desktop"
                dockName = "Stash"
            }
            windows {
                menuGroup = "Stash"
                upgradeUuid = "6b6e4e0c-512d-4560-b6c8-5089fa2d9f7a"
            }
            linux {
                shortcut = true
            }
        }
    }
}
