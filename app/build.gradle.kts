import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.hilt.android)
    alias(libs.plugins.ksp)
}

val localProperties = Properties().apply {
    val localPropertiesFile = rootProject.file("local.properties")
    if (localPropertiesFile.exists()) {
        localPropertiesFile.inputStream().use(::load)
    }
}

/**
 * Resolves a signing property from environment variables first, then Gradle properties,
 * then local.properties for local developer setups.
 */
fun signingProperty(vararg names: String): String? =
    names.firstNotNullOfOrNull { name ->
        System.getenv(name)
            ?.takeIf { it.isNotBlank() }
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?: providers.gradleProperty(name)
                .orNull
                ?.takeIf { it.isNotBlank() }
                ?.trim()
                ?.takeIf { it.isNotEmpty() }
            ?: localProperties.getProperty(name)
                ?.takeIf { it.isNotBlank() }
                ?.trim()
                ?.takeIf { it.isNotEmpty() }
    }

/**
 * Resolves a keystore path as absolute when provided, otherwise relative to the project root.
 */
fun resolveKeystoreFile(path: String?) =
    path
        ?.let(::file)
        ?.takeIf { it.isAbsolute && it.exists() }
        ?: path
            ?.let(rootProject::file)
            ?.takeIf { it.exists() }
        ?: rootProject.file("release.jks")

android {
    namespace = "com.tony.incognitall"
    compileSdk {
        version = release(37) {
            minorApiLevel = 2
        }
    }

    defaultConfig {
        applicationId = "com.tony.incognitall"
        minSdk = 29
        targetSdk = 36
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        create("release") {
            val keystorePath = signingProperty("KEYSTORE_FILE", "keystorePath")
            val resolvedStorePassword = signingProperty("KEYSTORE_PASSWORD", "keystorePassword") ?: ""

            storeFile = resolveKeystoreFile(keystorePath)
            storePassword = resolvedStorePassword
            keyAlias = signingProperty("KEY_ALIAS", "keystoreAlias") ?: ""
            keyPassword = signingProperty("KEY_PASSWORD", "keyPassword") ?: resolvedStorePassword
        }
    }

    buildTypes {
        debug {
            isDebuggable = true
            isMinifyEnabled = false
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
        }

        release {
            isDebuggable = false
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            signingConfig = signingConfigs.getByName("release")

            // Manifest placeholders for release build
            manifestPlaceholders["applicationLabel"] = "@string/app_name"
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }
}

dependencies {
    // Compose BOM — governs all androidx.compose.* versions
    implementation(platform(libs.androidx.compose.bom))

    // Core AndroidX
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.activity.compose)

    // Compose UI + Material 3
    // M3 Expressive components are included in the material3 artifact from BOM 2026.02.01+
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)

    // CoreUI library
    implementation(libs.coreui)

    // Hilt dependency injection
    implementation(libs.hilt.android)
    ksp(libs.hilt.android.compiler)
    implementation(libs.hilt.navigation.compose)

    // Browser engine — GeckoView (Mozilla Maven repo, see settings.gradle.kts)
    implementation(libs.geckoview.default)

    // Cryptography & secure storage
    implementation(libs.tink.android)
    implementation(libs.security.crypto)

    // Preferences DataStore — persists search-engine key across sessions
    implementation(libs.datastore.preferences)

    // Networking (DNS-over-HTTPS support)
    implementation(libs.okhttp)
    implementation(libs.okhttp.dnsoverhttps)

    // WorkManager — background blocklist update worker

    // Immutable collections for stable UiModel types
    implementation(libs.kotlinx.collections.immutable)

    // Testing
    testImplementation(libs.junit)
    testImplementation(libs.truth)
    testImplementation(libs.coroutines.test)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.truth)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.tooling)
}

/**
 * Prevents the removed Chromium persona and page-level farbling injector from silently
 * returning to production sources without an explicit security-design change.
 */
val verifyNativeGeckoIdentity by tasks.registering {
    group = "verification"
    description = "Verifies that production sources preserve Gecko's native browser identity."

    val productionSources = fileTree("src/main") {
        include("**/*.kt", "**/*.js", "**/*.json")
    }
    inputs.files(productionSources)

    doLast {
        val forbiddenMarkers = listOf(
            "SpoofedIdentity",
            "userAgentOverride(",
            "Chrome/135.0.0.0",
            "Chrome/136.0.0.0",
            "Linux armv81",
            "\"farbling.js\"",
        )
        val violations = productionSources.files.flatMap { source ->
            val content = source.readText()
            forbiddenMarkers
                .filter(content::contains)
                .map { marker -> "${source.relativeTo(projectDir)} contains '$marker'" }
        }

        if (violations.isNotEmpty()) {
            throw GradleException(
                violations.joinToString(
                    prefix = "Native Gecko identity verification failed:\n",
                    separator = "\n",
                ),
            )
        }
    }
}

tasks.named("check") {
    dependsOn(verifyNativeGeckoIdentity)
}
