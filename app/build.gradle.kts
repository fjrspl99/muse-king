import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

// Permanent signing key (~/workspace/signing/museking-release.keystore).
// Debug builds are signed with it so every APK updates the previous one
// instead of failing with a signature mismatch: Gradle auto-generates a
// fresh debug keystore when ~/.android/debug.keystore is missing, and this
// VM's ~/.android was wiped by VM replacements — that is how 0.1.5 and
// 0.1.6 ended up with different debug certificates and the 0.1.5 -> 0.1.6
// update was refused on-device. The keystore + this properties file live
// OUTSIDE the repo and must never be committed.
val musekingSigningProps = Properties().apply {
    // NB: System.getProperty("user.home") is /root under the Gradle daemon,
    // so resolve from the project dir instead (project = workspace/muse-multi-account).
    val propsFile = File(rootProject.projectDir.parentFile, "signing/museking-signing.properties")
    if (!propsFile.exists()) {
        throw GradleException("Missing MuseKing signing properties: ${propsFile.absolutePath}. The permanent keystore lives at ~/workspace/signing/museking-release.keystore — recreate the properties file from it before building.")
    }
    propsFile.inputStream().use { load(it) }
}

android {
    namespace = "com.jarbi.musemulti"
    compileSdk = 35
    // Use the build-tools we installed (35.0.0) instead of AGP 8.7.3's
    // default 34.0.0, so the build never tries to download build-tools.
    buildToolsVersion = "35.0.0"

    signingConfigs {
        create("museking") {
            storeFile = file(musekingSigningProps.getProperty("storeFile"))
            storePassword = musekingSigningProps.getProperty("storePassword")
            keyAlias = musekingSigningProps.getProperty("keyAlias")
            keyPassword = musekingSigningProps.getProperty("keyPassword")
        }
    }

    defaultConfig {
        applicationId = "com.jarbi.musemulti"
        minSdk = 28
        targetSdk = 35
        versionCode = 36
        versionName = "0.1.35"
    }

    buildTypes {
        debug {
            // Signed with the permanent keystore above, so debug APKs
            // always update the previously installed one.
            signingConfig = signingConfigs.getByName("museking")
            // Keep the applicationId exactly com.jarbi.musemulti in debug
            // so the built APK matches the requested package.
        }
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        compose = true
        // Needed for BuildConfig.VERSION_NAME (shown in Settings).
        buildConfig = true
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.09.00")
    implementation(composeBom)
    androidTestImplementation(composeBom)

    implementation("androidx.core:core-ktx:1.13.1")
    // WebMessageListener (0.1.5, MEDIUM-1): origin-bound JS bridges.
    implementation("androidx.webkit:webkit:1.11.0")
    implementation("androidx.activity:activity-compose:1.9.2")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.5")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.5")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")

    debugImplementation("androidx.compose.ui:ui-tooling")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}
