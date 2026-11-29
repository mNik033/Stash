plugins {
    id("stash.kmp.library")
    id("stash.kmp.compose")
    alias(libs.plugins.hilt)
    alias(libs.plugins.ksp)
    // The taste's body (`record_taste`), written and read as JSON
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "com.stash.feature.record"

    // The taste's vectors, read on the phone too (TasteIcuAndroidTest: ICU's regexes and ART's maths, not the JVM's)
    sourceSets.getByName("androidTest").assets.srcDir("src/test/resources/taste")

    testOptions {
        unitTests {
            // android.util.Log in the host and the ViewModels returns defaults instead of throwing "not mocked".
            isReturnDefaultValues = true
            // Robolectric (the import written through a real Room database) boots on the merged resources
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
            implementation(project(":core:media"))
            implementation(project(":data:ytmusic"))

            implementation(libs.coil.compose)
            implementation(libs.coil.network.okhttp)
            implementation(libs.lifecycle.runtime.compose)
            implementation(libs.lifecycle.viewmodel.compose)
            implementation(libs.lifecycle.viewmodel.savedstate)
            implementation(libs.okhttp)
            implementation(libs.kotlinx.serialization.json)
            implementation(libs.dagger)
        }

        androidMain.dependencies {
            implementation(libs.hilt.android)
            implementation(libs.hilt.navigation.compose)
            // The bundled record in a WebView: WebViewAssetLoader and the StashHost bridge (addWebMessageListener)
            implementation(libs.androidx.webkit)
            // Bring your Spotify: the import runs as a foreground job, so it goes on when the person leaves the app
            implementation(libs.work.runtime.ktx)
            implementation(libs.hilt.work)
            // WorkManager's updateWork answers with a ListenableFuture, awaited
            implementation(libs.kotlinx.coroutines.guava)
        }

        desktopMain.dependencies {
            implementation(libs.dagger)
            implementation(libs.room.runtime)
        }

        desktopTest.dependencies {
            implementation(project(":core:model"))
            implementation(project(":core:common"))
            implementation(project(":core:data"))
            implementation("junit:junit:4.13.2")
            implementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.10.1")
            implementation("com.google.truth:truth:1.4.4")
        }
    }
}

dependencies {
    kspAndroid(libs.hilt.android.compiler)
    kspAndroid(libs.hilt.work.compiler)
    kspDesktop(libs.dagger.compiler)

    testImplementation(project(":core:ui"))
    testImplementation(project(":core:model"))
    testImplementation(project(":core:common"))
    testImplementation(project(":core:data"))
    testImplementation(project(":core:media"))
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.10.1")
    testImplementation("com.google.truth:truth:1.4.4")
    testImplementation("io.mockk:mockk:1.13.8")
    // The golden export written through a real (in-memory) Room database, as core/data's DAO tests run it
    testImplementation("org.robolectric:robolectric:4.13")
    testImplementation("androidx.test:core:1.6.1")
    testImplementation(libs.room.runtime)
    // The lengths pass's job: what it asks of WorkManager (its network), against WorkManager's own test runtime
    testImplementation(libs.work.testing)
    // RecordInMixesPageRowTest composes the page's toggle on Robolectric, as :feature:home's HomeAlbumRowsSizeTest does its rows.
    // The Compose BOM is only on the main classpath, so it is applied again here.
    testImplementation(platform(libs.compose.bom))
    testImplementation("androidx.compose.ui:ui-test-junit4")
    testImplementation("androidx.compose.ui:ui-test-manifest")

    androidTestImplementation("androidx.test:runner:1.6.2")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
}
