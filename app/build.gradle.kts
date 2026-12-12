import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

// Release signing: the keystore lives outside the repo; paths/passwords come from local.properties.
val localProps = Properties().apply {
    val f = rootProject.file("local.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}
val releaseStoreFile: String? = localProps.getProperty("release.storeFile")

// Same monotonic X.Y.Z scheme as Life Points and Dice Roller; no release-please dependency.
val appVersion = rootProject.file("version.txt").readText().trim()
val versionParts = Regex("""(\d+)\.(\d+)\.(\d+)""").matchEntire(appVersion)
    ?.destructured?.toList()?.map(String::toInt) ?: error("version.txt must contain X.Y.Z")
require(versionParts[1] < 1000 && versionParts[2] < 1000) { "minor and patch must be below 1000" }
val appVersionCode = Math.addExact(Math.multiplyExact(versionParts[0], 1_000_000),
    versionParts[1] * 1000 + versionParts[2])


android {
    namespace = "dev.dkarski.unfurling"
    compileSdk = 35

    defaultConfig {
        applicationId = "dev.dkarski.unfurling"
        minSdk = 31 // Mudita Kompakt: MuditaOS K, AOSP 12 (API 31)
        targetSdk = 35
        versionCode = appVersionCode
        versionName = appVersion
        resourceConfigurations += listOf("en", "it", "pl", "cs", "pt", "es", "de", "fr", "nl", "in", "ms", "ca", "da", "et", "b+fil", "gl", "hr", "is", "sw", "lv", "lt", "hu", "nb", "ro", "rm", "sk", "sl", "fi", "sv", "vi", "tr", "el", "be", "bg", "kk", "ky", "mk", "mn", "ru", "sr", "uk", "ka", "iw", "ur", "fa", "ne", "mr", "hi", "pa", "gu", "ta", "te", "kn", "ml", "si", "th", "lo", "my", "km", "b+zh+Hans", "b+zh+Hant", "ja", "ko", "en-rXA", "ar-rXB") // maintained by scripts/translate.py (register)
    }

    bundle { language { enableSplit = false } }

    lint {
        // Every language must stay complete; scripts/i18n_check.py checks the same plus placeholders.
        error += listOf("MissingTranslation", "ExtraTranslation")
    }


    signingConfigs {
        if (releaseStoreFile != null) {
            create("release") {
                storeFile = file(releaseStoreFile)
                storePassword = localProps.getProperty("release.storePassword")
                keyAlias = localProps.getProperty("release.keyAlias")
                keyPassword = localProps.getProperty("release.keyPassword")
            }
        }
    }

    buildTypes {
        debug {
            // Separate package: the ADB debug build and the InkApps release build can coexist
            // even though they are signed with different keys.
            // -PtestInstall: a separate app for tests on the phone, so the journal in .debug stays untouched.
            applicationIdSuffix = if (project.hasProperty("testInstall")) ".test" else ".debug"
            versionNameSuffix = "-debug"
            // Pseudo-locales en-XA (accented, ~30% longer) and ar-XB (mirrored): a screen that survives them survives
            // the long and right-to-left languages. Select them in the system language settings; debug builds only.
            isPseudoLocalesEnabled = true
        }
        release {
            vcsInfo.include = false
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.findByName("release")
        }
        // Local release-mode validation: always the disposable .test app, never a production signing choice.
        create("minifiedTest") {
            initWith(getByName("release"))
            applicationIdSuffix = ".test"
            versionNameSuffix = "-minified-test"
            signingConfig = signingConfigs.getByName("debug")
            matchingFallbacks += "release"
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }

    buildFeatures {
        compose = true
        buildConfig = false
        aidl = false
        renderScript = false
        shaders = false
    }

    packaging {
        resources.excludes += setOf(
            "/META-INF/{AL2.0,LGPL2.1}",
            "DebugProbesKt.bin",
            "kotlin-tooling-metadata.json",
        )
    }
}

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.mudita.mmd)
    implementation(libs.androidx.profileinstaller)
    implementation(libs.zxing.core)
    implementation(libs.androidx.camera.core)
    implementation(libs.androidx.camera.camera2)
    implementation(libs.androidx.camera.lifecycle)
    testImplementation(libs.junit)
    testImplementation(libs.org.json) // tests only: Android's org.json is a stub on the JVM
    debugImplementation(libs.androidx.compose.ui.tooling)
}
