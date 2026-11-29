plugins {
    id("stash.kmp.library")
    id("stash.kmp.compose")
    alias(libs.plugins.hilt)
    alias(libs.plugins.ksp)
}

android {
    namespace = "com.stash.feature.settings"

    testOptions {
        unitTests {
            // Return Kotlin defaults from stubbed Android SDK methods so
            // android.util.Log calls in production code don't throw in JVM tests.
            isReturnDefaultValues = true
            // The cloud cards' tests draw real strings and logos under Robolectric.
            isIncludeAndroidResources = true
        }
    }
}
kotlin {
    sourceSets {
        commonMain.dependencies {
            implementation(project(":core:ui"))
            implementation(project(":core:model"))
            implementation(project(":core:common"))
            implementation(project(":core:data"))
            implementation(project(":core:auth"))
            implementation(project(":core:media"))
            implementation(project(":data:download"))
            implementation(project(":data:lyrics"))
            implementation(project(":data:ytmusic"))

            implementation(libs.coil.compose)
            implementation(libs.coil.network.okhttp)
            implementation(libs.lifecycle.runtime.compose)
            implementation(libs.lifecycle.viewmodel.compose)
            implementation(libs.dagger)
        }

        androidMain.dependencies {
            implementation(project(":data:cloud"))
            implementation(project(":core:addons"))
            implementation(libs.hilt.android)
            implementation(libs.hilt.navigation.compose)
            // For the "Fix wrong-version downloads" backfill trigger in Settings,
            // which enqueues YtLibraryBackfillWorker via WorkManager.
            implementation(libs.work.runtime.ktx)
            // For LoudnessFirstRunStore — shares the app-wide DataStore<Preferences>
            // with LoudnessStore / LoudnessProgressStore in :core:data and :core:media.
            implementation(libs.datastore.preferences)
            // Link Stash on the web: the QR scanner. CameraX + ZXing core, no Google Play services (spec 2026-10-10 link-sync §1).
            implementation(libs.camera.camera2)
            implementation(libs.camera.lifecycle)
            implementation(libs.camera.view)
            implementation(libs.zxing.core)
        }

        desktopMain.dependencies {
            implementation(libs.dagger)
        }
    }
}

// JoinedStringSpacesTest reads every module's strings: they're inputs of these tests too, so a change
// to any of them reruns it instead of leaving its last result up to date.
tasks.withType<Test>().configureEach {
    inputs.files(
        rootProject.allprojects.map { module ->
            fileTree(module.projectDir.resolve("src/main/res")) { include("values*/strings.xml") }
        },
    ).withPathSensitivity(PathSensitivity.RELATIVE).withPropertyName("allModuleStrings")
}
dependencies {
    kspAndroid(libs.hilt.android.compiler)

    testImplementation(project(":core:ui"))
    testImplementation(project(":core:model"))
    testImplementation(project(":core:common"))
    testImplementation(project(":core:data"))
    testImplementation(project(":core:auth"))
    testImplementation(project(":core:media"))
    testImplementation(project(":core:addons"))
    testImplementation(project(":data:download"))
    testImplementation(project(":data:lyrics"))
    testImplementation(project(":data:ytmusic"))
    testImplementation(project(":data:cloud"))

    implementation(libs.appcompat)

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.10.1")
    testImplementation(libs.truth)
    testImplementation(libs.mockk)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
    testImplementation(platform(libs.compose.bom))
    testImplementation("androidx.compose.ui:ui-test-junit4")
    testImplementation("androidx.compose.ui:ui-test-manifest")
}
