/*
 * SPDX-FileCopyrightText: 2026 Monica Team and contributors <https://github.com/monicahq/android/graphs/contributors>
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */
plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.kover)
    alias(libs.plugins.ksp)
    alias(libs.plugins.room)
    alias(libs.plugins.sonarqube)
}

android {
    namespace = "com.monicahq.android"
    compileSdk {
        version =
            release(37) {
                minorApiLevel = 2
            }
    }

    defaultConfig {
        applicationId = "com.monicahq.android"
        minSdk = 28
        targetSdk = 37
        versionCode = 1
        versionName = "0.1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    // The key comes from these variables: the testing key in CI (specs/022), the release key when a
    // release is made (specs/030). Without all four (forks, Dependabot, a developer's machine) debug
    // keeps the default debug key and release stays unsigned.
    val signing =
        listOf(
            "MONICA_SIGNING_STORE_FILE",
            "MONICA_SIGNING_STORE_PASSWORD",
            "MONICA_SIGNING_KEY_ALIAS",
            "MONICA_SIGNING_KEY_PASSWORD",
        ).map { System.getenv(it).orEmpty() }
    val ciSigning =
        if (signing.all { it.isNotEmpty() }) {
            signingConfigs.create("ci") {
                storeFile = file(signing[0])
                storePassword = signing[1]
                keyAlias = signing[2]
                keyPassword = signing[3]
            }
        } else {
            null
        }

    buildTypes {
        debug {
            // Installs beside the release build, as "Monica Debug" (src/debug/res).
            applicationIdSuffix = ".debug"
            ciSigning?.let { signingConfig = it }
        }
        release {
            signingConfig = ciSigning
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    // Lists the languages of res/values-* in the system's per-app language setting (Android 13+).
    androidResources {
        generateLocaleConfig = true
    }

    lint {
        warningsAsErrors = false
        abortOnError = true
        checkDependencies = true
        sarifReport = true
    }
}

// The offline copy's schema is exported so every migration is reviewed and tested against it.
room {
    schemaDirectory("$projectDir/schemas")
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.browser)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)
    implementation(libs.sqlcipher.android)
    implementation(libs.okhttp)
    implementation(libs.kotlinx.serialization.json)
    // Notes are Markdown: parsed as the web parses them (specs/020-knowledge-folders-notes, research R2).
    implementation(libs.commonmark)
    implementation(libs.commonmark.ext.gfm.tables)
    implementation(libs.commonmark.ext.gfm.strikethrough)
    implementation(libs.commonmark.ext.task.list.items)
    implementation(libs.commonmark.ext.autolink)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.mockwebserver3)
    testImplementation(libs.okhttp.tls)

    androidTestImplementation(libs.androidx.junit)
    // AndroidJUnitRunner (testInstrumentationRunner); Espresso used to bring it in.
    androidTestImplementation(libs.androidx.test.runner)
    // MigrationTestHelper for the offline copy's schema versions (docs/testing.md).
    androidTestImplementation(libs.androidx.room.testing)

    debugImplementation(libs.androidx.compose.ui.tooling)
}

// Coverage gate for non-UI code (constitution, principle III). Composables hold no logic and have
// no automated tests (principle IV): they are checked with previews and by hand.
kover {
    reports {
        filters {
            // sonar.coverage.exclusions in the sonar { } block below lists the same files: keep both in step.
            excludes {
                annotatedBy(
                    "androidx.compose.runtime.Composable",
                    "androidx.compose.ui.tooling.preview.Preview",
                )
                packages("com.monicahq.android.ui.theme")
                // Screen and sheet files hold only composables; their logic lives in other files.
                classes(
                    "com.monicahq.android.MainActivity",
                    "com.monicahq.android.MonicaApplication",
                    "*ScreenKt",
                    "*ScreenKt$*",
                    "*SheetKt",
                    "*SheetKt$*",
                    "*.R",
                    "*.R$*",
                    "*.BuildConfig",
                    "*ComposableSingletons*",
                    // Generated by Room: covered by the database tests on a device.
                    "*_Impl",
                    "*_Impl$*",
                    // Need the Android Keystore or SQLCipher: covered by OfflineDatabaseTest and
                    // KeystoreTokenCipherTest on a device.
                    "com.monicahq.android.auth.KeystoreTokenCipher*",
                    "com.monicahq.android.offline.RoomOfflineCopy*",
                    "com.monicahq.android.offline.OfflineDatabase*",
                    "com.monicahq.android.offline.VaultEntity*",
                    "com.monicahq.android.offline.VaultDao*",
                    "com.monicahq.android.offline.SyncMetaEntity*",
                    "com.monicahq.android.offline.SyncMetaDao*",
                    "com.monicahq.android.offline.SessionMetaEntity*",
                    "com.monicahq.android.offline.SessionMetaDao*",
                )
            }
        }
        verify {
            rule {
                minBound(80)
            }
        }
    }
}

// SonarQube Cloud analysis, run by the Analysis job of .github/workflows/ci.yml. The reports come
// from the Unit tests job; the token comes from the job's OIDC exchange, never from this file.
sonar {
    properties {
        property("sonar.projectName", "android")
        property("sonar.sourceEncoding", "UTF-8")
        property(
            "sonar.coverage.jacoco.xmlReportPaths",
            layout.buildDirectory
                .file("reports/kover/reportDebug.xml")
                .get()
                .asFile.path,
        )
        property(
            "sonar.junit.reportPaths",
            layout.buildDirectory
                .dir("test-results/testDebugUnitTest")
                .get()
                .asFile.path,
        )
        // Mirrors the excludes of the kover { } block above, file by file. A new file that holds
        // composables is named *Screen.kt or *Sheet.kt, or is added to both lists.
        property(
            "sonar.coverage.exclusions",
            listOf(
                "**/*Screen.kt",
                "**/*Sheet.kt",
                "**/ui/theme/**",
                "**/MainActivity.kt",
                "**/MonicaApplication.kt",
                "**/SignedInApp.kt",
                "**/ui/StaleNotice.kt",
                "**/vault/VaultChrome.kt",
                "**/auth/TokenCipher.kt",
                "**/offline/RoomOfflineCopy.kt",
                "**/offline/OfflineDatabase.kt",
            ).joinToString(","),
        )
    }
}
