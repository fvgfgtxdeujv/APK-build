plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "qeruiop.dsh.token"
    compileSdk = 34

    defaultConfig {
        applicationId = "qeruiop.dsh.token"
        minSdk = 26
        targetSdk = 34
        versionCode = 1
        versionName = "1.0"
    }

    buildTypes {
        release {
            // 启用 R8：使用自带默认行为（压缩 + 混淆，类名会变成 a/b/c/d 等），不额外加自定义指令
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

    // Kotlin 源码放在 src/main/kotlin
    sourceSets["main"].java.srcDirs("src/main/kotlin")
}

dependencies {
    // 纯 Android Framework 实现，无需任何第三方/AndroidX 依赖。
}
