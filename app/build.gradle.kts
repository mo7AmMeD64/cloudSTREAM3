import org.jetbrains.kotlin.gradle.dsl.JvmDefaultMode
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.tasks.KotlinJvmCompile

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.compose.compiler)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.google.services)
}

val javaTarget = JvmTarget.fromTarget(libs.versions.jvmTarget.get())
val supabaseUrl = providers.gradleProperty("SUPABASE_URL").orElse("").get()
val supabaseAnonKey = providers.gradleProperty("SUPABASE_ANON_KEY").orElse("").get()

android {
    namespace = "com.kodastream.app"
    compileSdk = libs.versions.compileSdk.get().toInt()

    defaultConfig {
        applicationId = "com.kodastream.app"
        // 26 keeps Jackson 2.13.1 (required by the extension API) safe and covers
        // practically every device in use. NewPipe (inside the engine) needs the
        // desugaring enabled below on anything older than API 33.
        minSdk = 26
        targetSdk = libs.versions.targetSdk.get().toInt()
        versionCode = 24
        versionName = "0.13.1"
        // Empty on forks that do not configure Supabase; the account page says so.
        buildConfigField("String", "SUPABASE_URL", "\"$supabaseUrl\"")
        buildConfigField("String", "SUPABASE_ANON_KEY", "\"$supabaseAnonKey\"")
    }

    // CI decodes the stable release keystore from secrets. There is deliberately no
    // debug-key fallback: without a keystore the release APK stays unsigned, and the
    // workflow refuses to publish it.
    val releaseKeystore = System.getenv("ANDROID_KEYSTORE_FILE")?.takeIf { file(it).exists() }
    signingConfigs {
        if (releaseKeystore != null) {
            create("release") {
                storeFile = file(releaseKeystore)
                storePassword = System.getenv("ANDROID_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("ANDROID_KEY_ALIAS")
                keyPassword = System.getenv("ANDROID_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            // Extensions (.cs3 files) are linked against the engine's class and
            // method names at runtime. R8 would rename or strip them, so shrinking
            // stays OFF (CloudStream itself ships the same way).
            isMinifyEnabled = false
            isShrinkResources = false
            if (releaseKeystore != null) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
        debug {
            isMinifyEnabled = false
        }
    }

    compileOptions {
        isCoreLibraryDesugaringEnabled = true
        sourceCompatibility = JavaVersion.toVersion(javaTarget.target)
        targetCompatibility = JavaVersion.toVersion(javaTarget.target)
    }

    buildFeatures {
        compose = true
        buildConfig = true
        // The original CloudStream player UI is ViewBinding-based XML.
        viewBinding = true
    }

    packaging {
        resources {
            excludes += setOf(
                "/META-INF/{AL2.0,LGPL2.1}",
                "META-INF/DEPENDENCIES",
                "META-INF/INDEX.LIST",
            )
        }
        jniLibs {
            useLegacyPackaging = true
        }
    }

    lint {
        checkReleaseBuilds = false
        abortOnError = false
    }

    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }
}

// Same form CloudStream's own app module uses for these settings.
tasks.withType<KotlinJvmCompile> {
    compilerOptions {
        jvmTarget.set(javaTarget)
        jvmDefault.set(JvmDefaultMode.ENABLE)
        optIn.addAll(
            // Material 3 Expressive (same opt-ins Koda uses)
            "androidx.compose.material3.ExperimentalMaterial3ExpressiveApi",
            "androidx.compose.material3.ExperimentalMaterial3Api",
            // Engine APIs that the plugin loader has to touch
            "com.lagradost.cloudstream3.InternalAPI",
            "com.lagradost.cloudstream3.Prerelease",
            // Media3 marks most of its player classes as unstable
            "androidx.media3.common.util.UnstableApi",
        )
    }
}

// MockWebServer 4.12 has to run against OkHttp 4.12; NiceHttp drags 5.x onto
// this classpath, where okhttp3.internal.Util no longer exists.
configurations.matching { it.name.contains("UnitTestRuntimeClasspath") }.configureEach {
    resolutionStrategy.force("com.squareup.okhttp3:okhttp:4.12.0")
}

dependencies {
    testImplementation(libs.junit)
    testImplementation(libs.ax.okhttp.mockwebserver4)

    coreLibraryDesugaring(libs.desugar.jdk.libs.nio) // NIO flavour needed by NewPipeExtractor

    // ---- Broadcast announcements (FCM topic only; no token registry) ----
    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.messaging)

    // ---- The CloudStream engine (MainAPI, extractors, networking) ----
    implementation(project(":library"))

    // Mihon-compatible manga extension runtime (source-api + network, private copy).
    implementation(project(":mihon-compat"))
    // Parsing the Mihon extension store index (protobuf).
    implementation(libs.kotlinx.serialization.protobuf)

    // The engine declares these as `implementation`, so they are on the runtime
    // classpath but NOT visible at compile time. This module (and the extensions
    // it loads) needs them, so they are repeated here, same as CloudStream's app.
    implementation(libs.nicehttp)
    // CloudStream's TLS provider: some providers fail against Google/CDN
    // endpoints without it. Pinned, same as the original app.
    implementation(libs.conscrypt.android)
    implementation(libs.jsoup)
    implementation(libs.ksoup)
    implementation(libs.rhino)
    implementation(libs.jackson.module.kotlin)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.newpipeextractor)
    implementation("com.google.code.gson:gson:2.11.0") // used by many extensions
    implementation("me.xdrop:fuzzywuzzy:1.4.0") // used by many extensions
    implementation(libs.ax.okhttp)
    implementation(libs.ax.coroutines.android)
    implementation(libs.kotlinx.collections.immutable) // original player immutable state
    implementation(libs.palette.ktx) // source profile colored labels
    implementation(libs.juniversalchardet) // subtitle charset detection

    // ---- Koda's UI stack: Compose + Material 3 Expressive ----
    implementation(libs.ax.core.ktx)
    implementation(libs.ax.documentfile) // SAF DocumentFile for the download location
    // Mihon's storage abstraction, so chapter downloads use the same SAF/file code paths.
    implementation(libs.unifile)
    implementation(libs.work.runtime.ktx) // Mihon's chapter DownloadWorker
    implementation(libs.appcompat) // MainActivity is an AppCompatActivity, like CloudStream's
    implementation(libs.ax.recyclerview) // original player's RecyclerView UI
    implementation(libs.constraintlayout) // player dialog layouts
    implementation(libs.preference.ktx) // player/result preference keys
    implementation(libs.media3.session) // original player's MediaSession
    implementation(libs.ax.lifecycle.runtime.ktx)
    implementation(libs.ax.lifecycle.viewmodel.compose)
    implementation(libs.ax.activity.compose)
    implementation(platform(libs.ax.compose.bom))
    implementation(libs.ax.compose.ui)
    implementation(libs.ax.compose.ui.graphics)
    implementation(libs.ax.compose.material3)
    implementation(libs.ax.compose.icons.extended)
    implementation(libs.ax.navigation.compose)
    // Installs the hand-written baseline profile on sideloaded builds.
    implementation(libs.ax.profileinstaller)
    // HCT colour generation used by Koda's palette system
    implementation(libs.ax.material.colors)
    implementation(libs.ax.coil.compose)
    implementation(libs.ax.coil.gif)
    // Manga reader viewers: Mihon's directional pager and tiled image view.
    implementation(libs.ax.directional.viewpager)
    implementation(libs.ax.photoview)
    implementation(libs.ax.subsampling) {
        exclude(group = "ca.mpreg", module = "imagedecoder")
    }
    implementation(libs.image.decoder)

    // ---- Player ----
    implementation(libs.ax.media3.exoplayer)
    // The original CloudStream player's codec/renderers layer (software
    // codecs, NextRenderersFactory, preview timebar).
    implementation(libs.nextlib.media3ext)
    // Scrub-preview timebar in the original player (rubensousa, via jitpack).
    implementation(libs.previewseekbar.media3)
    implementation(libs.colorpicker) // original subtitle color picker
    implementation(libs.ax.media3.exoplayer.dash)
    implementation(libs.ax.media3.exoplayer.hls)
    implementation(libs.ax.media3.ui)
    implementation(libs.ax.media3.effect)
    implementation(libs.ax.media3.datasource.okhttp)
}
