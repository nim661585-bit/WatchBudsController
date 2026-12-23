plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.huawei.budscontroller"
    compileSdk = 35
    ndkVersion = "27.0.12077973"

    externalNativeBuild {
        cmake {
            path = file("src/main/cpp/CMakeLists.txt")
            version = "3.22.1"
        }
    }

    defaultConfig {
        applicationId = "com.huawei.budscontroller"
        minSdk = 26
        targetSdk = 35
        versionCode = 16
        versionName = "5.3.0"
        val lanzouUrl = providers.gradleProperty("LANZOU_URL").getOrElse("")
        val lanzouExtractCode = providers.gradleProperty("LANZOU_EXTRACT_CODE").getOrElse("")
        buildConfigField("String", "LANZOU_URL", "\"${lanzouUrl.replace("\"", "\\\"")}\"")
        buildConfigField("String", "LANZOU_EXTRACT_CODE", "\"${lanzouExtractCode.replace("\"", "\\\"")}\"")
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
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
        buildConfig = true
    }
}

// 版本对齐原应用已验证的组合：Compose 1.9.0 + Wear Compose 1.6.2 + Kotlin 2.1.20
dependencies {
    val composeVersion = "1.9.0"
    val wearComposeVersion = "1.6.2"

    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.10.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.9.0")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.9.0")

    implementation("androidx.compose.ui:ui:$composeVersion")
    implementation("androidx.compose.ui:ui-tooling-preview:$composeVersion")
    implementation("androidx.compose.runtime:runtime:$composeVersion")
    implementation("androidx.compose.foundation:foundation:$composeVersion")

    implementation("androidx.wear.compose:compose-material3:$wearComposeVersion")
    implementation("androidx.wear.compose:compose-foundation:$wearComposeVersion")
    implementation("androidx.wear.compose:compose-navigation:$wearComposeVersion")

    debugImplementation("androidx.compose.ui:ui-tooling:$composeVersion")
    testImplementation("junit:junit:4.13.2")
}
