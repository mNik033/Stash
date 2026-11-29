plugins {
    id("stash.kmp.library")
    alias(libs.plugins.hilt)
    alias(libs.plugins.ksp)
    alias(libs.plugins.kotlin.serialization)
}

// Cloud storage libraries (spec docs/superpowers/specs/2026-10-19-cloud-storage-design.md).
// Dropbox and OneDrive: sign-in (PKCE); Google Drive: the Play services picker (drive.file), folder browse,
// the resumable library scan, ranged tag reading and the playback/download link resolver.
android {
    namespace = "com.stash.data.cloud"

    testOptions {
        unitTests {
            isReturnDefaultValues = true
            // Robolectric scanner test runs an in-memory StashDatabase.
            isIncludeAndroidResources = true
        }
    }
}

kotlin {
    sourceSets {
        commonMain.dependencies {
            implementation(project(":core:model"))
            implementation(project(":core:common"))
            implementation(project(":core:data"))
            implementation(project(":core:auth"))
            implementation(project(":core:network"))

            implementation(libs.kotlinx.coroutines.core)
            implementation(libs.kotlinx.serialization.json)
            implementation(libs.okhttp)
            implementation(libs.datastore.preferences)
            implementation(libs.dagger)
        }

        androidMain.dependencies {
            implementation(libs.hilt.android)
            implementation(libs.kotlinx.coroutines.android)
            implementation(libs.work.runtime.ktx)
            implementation(libs.hilt.work)
            // Custom Tabs for the sign-in browser (small; AppAuth is not used: one PKCE path serves both providers).
            implementation("androidx.browser:browser:1.8.0")
            // Google Drive: the Android Picker through Google Identity Services' AuthorizationClient.
            implementation(libs.play.services.auth)
        }

        desktopMain.dependencies {
            implementation(libs.dagger)
        }

        desktopTest.dependencies {
            implementation(project(":core:model"))
            implementation(project(":core:common"))
            implementation(project(":core:data"))
            implementation(project(":core:auth"))
            implementation("junit:junit:4.13.2")
            implementation(libs.truth)
            implementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.10.1")
            implementation("com.squareup.okhttp3:mockwebserver:4.12.0")
        }
    }
}

dependencies {
    kspAndroid(libs.hilt.android.compiler)
    kspAndroid(libs.hilt.work.compiler)
    kspDesktop(libs.dagger.compiler)

    testImplementation(project(":core:model"))
    testImplementation(project(":core:common"))
    testImplementation(project(":core:data"))
    testImplementation(project(":core:auth"))
    testImplementation(project(":core:network"))
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
    testImplementation(libs.room.runtime)
    testImplementation(libs.room.ktx)
    testImplementation("junit:junit:4.13.2")
    testImplementation(libs.truth)
    testImplementation(libs.mockk)
    testImplementation(libs.work.testing)
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.10.1")
    testImplementation("com.squareup.okhttp3:mockwebserver:4.12.0")
}
