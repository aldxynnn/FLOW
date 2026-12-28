import java.io.File
import java.io.StringReader
import java.net.URI
import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.devtools.ksp")
    id("com.google.dagger.hilt.android")
}

fun normalizeBaseUrl(raw: String, requireHttps: Boolean, sourceName: String): String {
    val trimmed = raw.trim()
    if (requireHttps) {
        require(trimmed.startsWith("https://")) {
            "$sourceName must start with https:// for release builds"
        }
        val host = URI(trimmed).host?.lowercase().orEmpty()
        require(host.isNotEmpty() && host != "localhost" && host != "127.0.0.1" && host != "10.0.2.2") {
            "$sourceName must not target a local or emulator host for release builds"
        }
    } else {
        require(trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
            "$sourceName must start with http:// or https://"
        }
    }
    return if (trimmed.endsWith("/")) trimmed else "$trimmed/"
}

val releasePlaceholderUrl = "https://api.flow.example.com/api/"

val debugApiBaseUrl = normalizeBaseUrl(
    raw = providers.gradleProperty("FLOW_DEBUG_API_BASE_URL")
        .orElse(providers.environmentVariable("FLOW_DEBUG_API_BASE_URL"))
        .orElse(providers.gradleProperty("FLOW_API_BASE_URL"))
        .orElse(providers.environmentVariable("FLOW_API_BASE_URL"))
        .orElse("https://flow-production-6d55181e.up.railway.app/api/")
        .get(),
    requireHttps = false,
    sourceName = "FLOW_DEBUG_API_BASE_URL"
)

val rawReleaseCandidate = providers.gradleProperty("FLOW_RELEASE_API_BASE_URL")
    .orElse(providers.environmentVariable("FLOW_RELEASE_API_BASE_URL"))
    .orNull
    ?.trim()
    ?.takeIf { it.isNotEmpty() }
    ?: providers.gradleProperty("FLOW_API_BASE_URL")
        .orElse(providers.environmentVariable("FLOW_API_BASE_URL"))
        .orNull
        ?.trim()
        ?.takeIf { it.startsWith("https://") }
    ?: releasePlaceholderUrl

val releaseApiBaseUrl = normalizeBaseUrl(
    raw = rawReleaseCandidate,
    requireHttps = true,
    sourceName = "FLOW_RELEASE_API_BASE_URL"
)

// Demo credentials are public in any APK that includes them.
val demoPassword = providers.gradleProperty("FLOW_DEMO_PASSWORD")
    .orElse(providers.environmentVariable("FLOW_DEMO_PASSWORD"))
    .orElse("")
    .get()

fun buildConfigString(value: String): String {
    require(value.none { it.isISOControl() }) { "Invalid control character in build configuration" }
    return "\"" + value.replace("\\", "\\\\").replace("\"", "\\\"") + "\""
}

val releaseDemoMode = providers.gradleProperty("FLOW_DEMO_MODE")
    .orElse(providers.environmentVariable("FLOW_DEMO_MODE"))
    .map { it.equals("true", ignoreCase = true) }
    .orElse(false)
    .get()

val keystorePropertiesText = providers
    .fileContents(rootProject.layout.projectDirectory.file("keystore.properties"))
    .asText
    .orNull

val keystoreProps = Properties().apply {
    if (!keystorePropertiesText.isNullOrBlank()) {
        load(StringReader(keystorePropertiesText))
    }
}

fun signingValue(propKey: String, envKey: String): String =
    providers.gradleProperty(envKey)
        .orElse(providers.environmentVariable(envKey))
        .orNull
        ?.trim()
        ?.takeIf { it.isNotEmpty() }
        ?: keystoreProps.getProperty(propKey)?.trim().orEmpty()

val releaseStoreFilePath = signingValue("storeFile", "FLOW_RELEASE_STORE_FILE")
val releaseStorePassword = signingValue("storePassword", "FLOW_RELEASE_STORE_PASSWORD")
val releaseKeyAlias = signingValue("keyAlias", "FLOW_RELEASE_KEY_ALIAS")
val releaseKeyPassword = signingValue("keyPassword", "FLOW_RELEASE_KEY_PASSWORD")

val releaseSigningFields = mapOf(
    "storeFile" to releaseStoreFilePath,
    "storePassword" to releaseStorePassword,
    "keyAlias" to releaseKeyAlias,
    "keyPassword" to releaseKeyPassword
)
val missingSigningFields = releaseSigningFields.filterValues { it.isEmpty() }.keys.toList()
val hasAnyReleaseSigning = missingSigningFields.size < releaseSigningFields.size
val hasCompleteReleaseSigning = missingSigningFields.isEmpty()

val requireReleaseSigning = providers.gradleProperty("FLOW_REQUIRE_RELEASE_SIGNING")
    .orElse(providers.environmentVariable("FLOW_REQUIRE_RELEASE_SIGNING"))
    .map { it.equals("true", ignoreCase = true) }
    .orElse(false)
    .get()

val resolvedReleaseStoreFile: File? = releaseStoreFilePath
    .takeIf { it.isNotEmpty() }
    ?.let { path ->
        val candidate = File(path)
        if (candidate.isAbsolute) candidate else rootProject.file(path)
    }

android {
    namespace = "com.aldxynnn.flow"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.aldxynnn.flow"
        minSdk = 26
        targetSdk = 37

        versionCode = 7
        versionName = "3.0.0"
    }

    signingConfigs {
        if (hasCompleteReleaseSigning && resolvedReleaseStoreFile != null) {
            create("release") {
                storeFile = resolvedReleaseStoreFile
                storePassword = releaseStorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword
                enableV1Signing = false
                enableV2Signing = true
                enableV3Signing = true
            }
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    buildTypes {
        debug {
            versionNameSuffix = "-debug"
            isMinifyEnabled = false
            buildConfigField("boolean", "DEMO_MODE", demoPassword.isNotBlank().toString())
            buildConfigField("String", "DEMO_PASSWORD", buildConfigString(demoPassword))
            buildConfigField("String", "API_BASE_URL", buildConfigString(debugApiBaseUrl))
        }

        release {
            isMinifyEnabled = true
            isShrinkResources = true
            if (hasCompleteReleaseSigning && resolvedReleaseStoreFile != null) {
                signingConfig = signingConfigs.getByName("release")
            }
            val enableDemo = releaseDemoMode && demoPassword.isNotBlank()
            buildConfigField("boolean", "DEMO_MODE", enableDemo.toString())
            buildConfigField("String", "DEMO_PASSWORD", buildConfigString(if (enableDemo) demoPassword else ""))
            buildConfigField("String", "API_BASE_URL", buildConfigString(releaseApiBaseUrl))

            proguardFiles(
                getDefaultProguardFile(
                    "proguard-android-optimize.txt"
                ),
                "proguard-rules.pro"
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
        unitTests.isIncludeAndroidResources = true
    }
}

abstract class VerifyReleaseConfigTask : org.gradle.api.DefaultTask() {
    @get:org.gradle.api.tasks.Input
    abstract val releaseUrl: org.gradle.api.provider.Property<String>

    @get:org.gradle.api.tasks.Input
    abstract val placeholderUrl: org.gradle.api.provider.Property<String>

    @get:org.gradle.api.tasks.Input
    abstract val requireSigning: org.gradle.api.provider.Property<Boolean>

    @get:org.gradle.api.tasks.Input
    abstract val hasAnySigning: org.gradle.api.provider.Property<Boolean>

    @get:org.gradle.api.tasks.Input
    abstract val missingFields: org.gradle.api.provider.ListProperty<String>

    @get:org.gradle.api.tasks.Input
    abstract val storeFileExists: org.gradle.api.provider.Property<Boolean>

    @org.gradle.api.tasks.TaskAction
    fun verify() {
        check(releaseUrl.get() != placeholderUrl.get()) {
            "FLOW_RELEASE_API_BASE_URL must be provided (https://...) when building release variants."
        }
        val missing = missingFields.get()
        if (hasAnySigning.get() && missing.isNotEmpty()) {
            error("Incomplete release signing configuration; missing: ${missing.joinToString(", ")}")
        }
        if (requireSigning.get() && missing.isNotEmpty()) {
            error(
                "Release signing is required (FLOW_REQUIRE_RELEASE_SIGNING=true). " +
                    "Configure android/keystore.properties or FLOW_RELEASE_* variables."
            )
        }
        if (missing.isEmpty()) {
            check(storeFileExists.get()) {
                "Configured release keystore file does not exist."
            }
        }
    }
}

val verifyReleaseApiBaseUrl = tasks.register<VerifyReleaseConfigTask>("verifyReleaseApiBaseUrl") {
    releaseUrl.set(releaseApiBaseUrl)
    placeholderUrl.set(releasePlaceholderUrl)
    requireSigning.set(requireReleaseSigning)
    hasAnySigning.set(hasAnyReleaseSigning)
    missingFields.set(missingSigningFields)
    storeFileExists.set(resolvedReleaseStoreFile?.isFile == true)
}

tasks.matching { it.name == "preReleaseBuild" }.configureEach {
    dependsOn(verifyReleaseApiBaseUrl)
}

dependencies {

    implementation(
        platform(
            "androidx.compose:compose-bom:2026.02.01"
        )
    )

    implementation(
        "androidx.activity:activity-compose:1.13.0"
    )

    implementation(
        "androidx.core:core-ktx:1.18.0"
    )

    // Android system SplashScreen API
    implementation(
        "androidx.core:core-splashscreen:1.2.0"
    )

    implementation(
        "androidx.compose.animation:animation"
    )

    implementation(
        "androidx.compose.foundation:foundation"
    )

    implementation(
        "androidx.compose.material3:material3"
    )

    implementation(
        "androidx.compose.material:material-icons-extended"
    )

    implementation(
        "androidx.compose.ui:ui"
    )

    implementation(
        "androidx.compose.ui:ui-tooling-preview"
    )

    implementation(
        "androidx.lifecycle:lifecycle-runtime-compose:2.11.1"
    )

    implementation(
        "androidx.lifecycle:lifecycle-viewmodel-compose:2.11.1"
    )

    implementation(
        "androidx.navigation:navigation-compose:2.9.6"
    )

    implementation(
        "com.squareup.retrofit2:retrofit:3.0.0"
    )

    implementation(
        "com.squareup.retrofit2:converter-gson:3.0.0"
    )

    implementation(
        "com.squareup.okhttp3:logging-interceptor:5.5.1"
    )

    implementation(
        "androidx.datastore:datastore-preferences:1.2.1"
    )

    implementation(
        "androidx.work:work-runtime-ktx:2.11.2"
    )

    implementation(
        "org.jetbrains.kotlinx:kotlinx-coroutines-android:1.11.0"
    )

    implementation(
        "com.google.android.gms:play-services-location:21.4.0"
    )

    implementation("com.google.dagger:hilt-android:2.60.1")
    ksp("com.google.dagger:hilt-android-compiler:2.60.1")
    implementation("androidx.hilt:hilt-work:1.4.0")
    implementation("androidx.hilt:hilt-navigation-compose:1.4.0")
    ksp("androidx.hilt:hilt-compiler:1.4.0")

    implementation("androidx.room:room-runtime:2.8.5")
    implementation("androidx.room:room-ktx:2.8.5")
    ksp("androidx.room:room-compiler:2.8.5")

    implementation("androidx.exifinterface:exifinterface:1.4.2")
    implementation("androidx.webkit:webkit:1.13.0")

    testImplementation(
        "junit:junit:4.13.2"
    )
    testImplementation("io.mockk:mockk:1.14.13")
    testImplementation("app.cash.turbine:turbine:1.2.1")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.11.0")
    testImplementation("com.squareup.okhttp3:mockwebserver:5.5.1")
    testImplementation("org.robolectric:robolectric:4.14.1")
    testImplementation("androidx.test:core:1.7.0")
    testImplementation("androidx.room:room-testing:2.8.5")

    debugImplementation(
        "androidx.compose.ui:ui-tooling"
    )
}