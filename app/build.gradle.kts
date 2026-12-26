import java.util.Properties

plugins {
    id("com.android.application")
}

val keystoreProps = Properties()
val keystoreFile = rootProject.file("keystore.properties")
if (keystoreFile.exists()) keystoreFile.inputStream().use { keystoreProps.load(it) }

// Signing secrets: CI passes them as environment variables (GitHub secrets); a local build may still
// use an untracked keystore.properties. Neither the keystore nor its passwords are part of the repo.
fun signingValue(env: String, prop: String): String? =
    System.getenv(env)?.takeIf { it.isNotBlank() } ?: keystoreProps.getProperty(prop)

val ciRunNumber: Int? = System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull()
val ciVersionName: String? = System.getenv("APP_VERSION_NAME")?.takeIf { it.isNotBlank() }

android {
    namespace = "com.ast2012a.clinicalmaster"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.salman.myphizyo"
        minSdk = 24
        targetSdk = 34
        versionCode = ciRunNumber ?: 1
        versionName = ciVersionName ?: (if (ciRunNumber != null) "1.0.$ciRunNumber" else "1.0")
    }

    signingConfigs {
        val storePath = signingValue("MYPHIZYO_KEYSTORE_FILE", "storeFile")
        if (storePath != null) {
            create("release") {
                storeFile = file(storePath)
                storePassword = signingValue("MYPHIZYO_STORE_PASSWORD", "storePassword")
                keyAlias = signingValue("MYPHIZYO_KEY_ALIAS", "keyAlias")
                keyPassword = signingValue("MYPHIZYO_KEY_PASSWORD", "keyPassword")
            }
        }
    }

    buildFeatures {
        buildConfig = true
    }

    // only Arabic and English are shipped: drops the other languages' strings that AppCompat/Material bring
    androidResources {
        localeFilters += listOf("ar", "en", "fa", "tr")
    }

    splits {
        abi {
            isEnable = true
            reset()
            include("arm64-v8a", "armeabi-v7a")
            isUniversalApk = true
        }
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
            signingConfig = signingConfigs.findByName("release")
            // debug builds are debuggable by definition, so IntegrityGuard must not run there
            buildConfigField("boolean", "ENFORCE_INTEGRITY", "false")
        }
        release {
            buildConfigField("boolean", "ENFORCE_INTEGRITY", "true")
            isMinifyEnabled = true
            isShrinkResources = true
            signingConfig = signingConfigs.findByName("release")
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    packaging {
        jniLibs {
            useLegacyPackaging = true
        }
        resources {
            excludes += listOf(
                "/META-INF/{AL2.0,LGPL2.1}",
                "/META-INF/LICENSE*",
                "/META-INF/NOTICE*",
                "/META-INF/DEPENDENCIES",
                "/META-INF/INDEX.LIST",
                "/META-INF/*.version",
                "/META-INF/*.kotlin_module",
                "/META-INF/proguard/**",
                "/META-INF/com.android.tools/**",
                "/kotlin/**",
                "/DebugProbesKt.bin"
            )
        }
    }

    lint {
        abortOnError = false
        checkReleaseBuilds = true
    }
}

dependencies {
    implementation("androidx.appcompat:appcompat:1.7.1")
    implementation("com.google.android.material:material:1.14.0")
    implementation("androidx.recyclerview:recyclerview:1.4.0")
    implementation("androidx.cardview:cardview:1.0.0")
    implementation("androidx.constraintlayout:constraintlayout:2.2.2")
    implementation("androidx.swiperefreshlayout:swiperefreshlayout:1.2.0")
    implementation("androidx.coordinatorlayout:coordinatorlayout:1.3.0")
    implementation("androidx.core:core:1.18.0")
    implementation("androidx.activity:activity:1.13.0")
    implementation("androidx.dynamicanimation:dynamicanimation:1.0.0")

    // installs the baseline profile on first launch (also for sideloaded APKs)
    implementation("androidx.profileinstaller:profileinstaller:1.4.1")

    // local PDF text extraction (search and read aloud)
    implementation("com.tom-roush:pdfbox-android:2.0.27.0")

    implementation("cz.adaptech.tesseract4android:tesseract4android:4.9.0")
    implementation("com.google.mlkit:text-recognition:16.0.1")
    implementation("com.google.mlkit:translate:17.0.3")
    implementation("com.google.mlkit:language-id:17.0.6")

    testImplementation("junit:junit:4.13.2")
}
