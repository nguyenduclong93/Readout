plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

val vCode = (project.findProperty("versionCode") as String?)?.toInt() ?: 1

android {
    namespace = "vn.docto.app"
    compileSdk = 35
    defaultConfig {
        applicationId = "vn.docto.app"
        minSdk = 28
        targetSdk = 35
        versionCode = vCode
        versionName = "1.$vCode"
    }
    signingConfigs {
        create("release") {
            val ks = System.getenv("ST_KEYSTORE")
            if (ks != null) {
                storeFile = file(ks)
                storePassword = System.getenv("ST_PASS")
                keyAlias = "sotay"
                keyPassword = System.getenv("ST_PASS")
            }
        }
    }
    buildTypes {
        release {
            isMinifyEnabled = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.getByName("release")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}

dependencies {
    implementation("androidx.core:core-ktx:1.13.1")
    testImplementation("junit:junit:4.13.2")
}
