import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

val keystorePropsFile = rootProject.file("keystore.properties")
val keystoreProps = Properties().apply {
    if (keystorePropsFile.exists()) {
        keystorePropsFile.inputStream().use { load(it) }
    }
}

android {
    namespace = "com.lvdong.fit"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.lvdong.fit"
        minSdk = 26
        targetSdk = 35
        versionCode = 10
        versionName = "1.9.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        vectorDrawables { useSupportLibrary = true }
        buildConfigField(
            "String",
            "UPDATE_MANIFEST_URL",
            "\"https://github.com/CarryPOi/lvdong/releases/latest/download/update.json\""
        )
    }

    signingConfigs {
        create("lvdong") {
            storeFile = rootProject.file(keystoreProps.getProperty("storeFile", "keystore/lvdong.jks"))
            storePassword = keystoreProps.getProperty("storePassword", "lvdong123")
            keyAlias = keystoreProps.getProperty("keyAlias", "lvdong")
            keyPassword = keystoreProps.getProperty("keyPassword", "lvdong123")
        }
    }

    buildTypes {
        debug {
            signingConfig = signingConfigs.getByName("lvdong")
        }
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("lvdong")
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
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
        buildConfig = true
    }

    packaging {
        resources {
            excludes += setOf(
                "/META-INF/{AL2.0,LGPL2.1}",
                "META-INF/DEPENDENCIES",
                "META-INF/LICENSE*",
                "META-INF/NOTICE*"
            )
        }
    }

    testOptions {
        unitTests.isIncludeAndroidResources = true
    }
}

dependencies {
    // 灏忕背绌挎埓绗笁鏂?APP 鑳藉姏寮€鏀?SDK锛堝畼鏂?interconnect demo 鍐呴檮锛?
    implementation(files("libs/xms-wearable-lib_1.4_release.aar"))

    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")

    val composeBom = platform("androidx.compose:compose-bom:2024.10.01")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-core")
    debugImplementation("androidx.compose.ui:ui-tooling")

    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")
    implementation("com.google.code.gson:gson:2.11.0")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.8.1")
}

