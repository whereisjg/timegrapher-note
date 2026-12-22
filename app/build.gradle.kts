plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

// Closed-test builds unlock Pro for every tester (gradle.properties: proFreeTesting=true). Anything else keeps Pro locked.
// BEFORE A PRODUCTION RELEASE set it to false (or delete the line); the version name shows "-test" while it is on.
val proFree = (project.findProperty("proFreeTesting") as String?) == "true"

android {
    namespace = "app.tgnote.timegrapher"
    compileSdk = 36

    defaultConfig {
        applicationId = "app.tgnote.timegrapher"   // 첫 업로드 후에는 바꿀 수 없음
        minSdk = 24
        targetSdk = 36
        versionCode = 14                           // 업로드할 때마다 1씩 올리기
        versionName = if (proFree) "2.0.1-test" else "2.0.1"
        resValue("bool", "pro_free", proFree.toString())
    }

    buildFeatures {
        compose = true
        resValues = true
    }

    buildTypes {
        // Android Studio ▶ builds install beside the Play app as a separate app, so they never wipe its data
        // (2026-12-02: a ▶ install replaced the Play app and its watch list was lost). Name: app/src/debug/res
        debug {
            applicationIdSuffix = ".debug"
        }
        release {
            isMinifyEnabled = true; isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

kotlin {
    compilerOptions { jvmTarget = org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17 }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2025.06.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.core:core-ktx:1.16.0")
    implementation("com.android.billingclient:billing:8.0.0")
    constraints { implementation("androidx.fragment:fragment:1.8.8") { because("Billing brings 1.1.0, with which a release build is refused (activity results need 1.3+)") } }

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")   // the one in android.jar is an empty shell
}
