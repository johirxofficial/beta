plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

// CI provides a stable release keystore through these environment variables. When they are
// absent (local builds and pull requests), the release build falls back to debug signing.
val releaseStorePath = providers.environmentVariable("BETA_KEYSTORE_FILE").orNull
val releaseStorePassword = providers.environmentVariable("BETA_KEYSTORE_PASSWORD").orNull
val releaseKeyAlias = providers.environmentVariable("BETA_KEY_ALIAS").orNull
val releaseKeyPassword = providers.environmentVariable("BETA_KEY_PASSWORD").orNull
val hasReleaseSigning = releaseStorePath != null && releaseStorePath.isNotBlank() &&
    releaseStorePassword != null && releaseStorePassword.isNotBlank() &&
    releaseKeyAlias != null && releaseKeyAlias.isNotBlank() &&
    releaseKeyPassword != null && releaseKeyPassword.isNotBlank()

android {
    namespace = "com.johirxofficial.beta"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.johirxofficial.beta"
        minSdk = 21
        targetSdk = 35
        versionCode = 530
        versionName = "5.3.0"

        buildConfigField("String", "DEVELOPER", "\"johirxofficial\"")
        buildConfigField("String", "PROJECT_URL", "\"https://github.com/johirxofficial/beta\"")
        buildConfigField(
            "String",
            "RELEASE_API_URL",
            "\"https://api.github.com/repos/johirxofficial/beta/releases/latest\"",
        )

        // The data endpoint is intentionally not shown anywhere in the UI. It can still be
        // changed for a private build with -Pbeta.apiUrl=... or by editing this value.
        val apiUrl = providers.gradleProperty("beta.apiUrl").orNull
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?: "https://raw.githubusercontent.com/johirxofficial/beta/main/docs/api/categories.json"
        buildConfigField(
            "String",
            "DEFAULT_API_URL",
            "\"${apiUrl.replace("\\", "\\\\").replace("\"", "\\\"")}\"",
        )

        // Used by the "data service is down" dialog. Override with
        // -Pbeta.telegramUsername=@your_handle, or set support.telegram in the catalog.
        val telegramHandle = providers.gradleProperty("beta.telegramUsername").orNull
            ?.trim()
            ?.removePrefix("https://t.me/")
            ?.removePrefix("http://t.me/")
            ?.removePrefix("t.me/")
            ?.trimStart('@')
            ?.takeIf { it.isNotEmpty() }
            ?: "johirxofficial"
        buildConfigField(
            "String",
            "TELEGRAM_USERNAME",
            "\"@${telegramHandle.replace("\\", "\\\\").replace("\"", "\\\"")}\"",
        )

        resourceConfigurations += listOf("en")

        vectorDrawables { useSupportLibrary = true }
    }

    signingConfigs {
        if (hasReleaseSigning) {
            create("release") {
                storeFile = file(releaseStorePath!!)
                storePassword = releaseStorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword
                storeType = "PKCS12"
            }
        }
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
        }
        release {
            // Unminified so sideloaded builds stay debuggable; see README for R8.
            isMinifyEnabled = false
            isShrinkResources = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = if (hasReleaseSigning) {
                signingConfigs.getByName("release")
            } else {
                signingConfigs.getByName("debug")
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
        freeCompilerArgs += listOf(
            "-opt-in=kotlin.RequiresOptIn",
        )
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    lint {
        abortOnError = false
        checkReleaseBuilds = false
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.activity.compose)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.navigation.compose)

    implementation(libs.androidx.media3.exoplayer)
    implementation(libs.androidx.media3.exoplayer.hls)
    implementation(libs.androidx.media3.datasource.okhttp)
    implementation(libs.androidx.media3.ui)

    implementation(libs.okhttp)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.coil.compose)

    debugImplementation(libs.androidx.compose.ui.tooling)
    testImplementation(libs.junit)
}
