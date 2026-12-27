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
        ndk { abiFilters += listOf("arm64-v8a") }
        externalNativeBuild { cmake { arguments += listOf("-DANDROID_STL=c++_shared") } }
    }
    // Cầu nối JNI cho giọng VieNeu (cpp/). NDK lấy theo bản cài trên máy build (GitHub Actions truyền -PndkVersion).
    (project.findProperty("ndkVersion") as String?)?.let { ndkVersion = it }
    externalNativeBuild { cmake { path = file("src/main/cpp/CMakeLists.txt"); version = "3.22.1" } }
    packaging { jniLibs { pickFirsts += listOf("**/libc++_shared.so") } }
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
    // Thư viện đọc giọng offline sherpa-onnx (Apache-2.0), tải lúc build: xem .github/workflows/android.yml
    implementation(files("libs/sherpa-onnx-2.0.4.aar"))
    implementation("org.apache.commons:commons-compress:1.27.1")
    testImplementation("junit:junit:4.13.2")
}

// In kết quả kiểm thử (vd tỉ lệ khớp chữ sang âm vị) ra nhật ký Actions
tasks.withType<Test> { testLogging { showStandardStreams = true } }
