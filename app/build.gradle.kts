plugins {
    id("com.android.application")
}

android {
    namespace = "com.workbuddy.yikeadblock"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.workbuddy.yikeadblock"
        minSdk = 29        // 覆盖 Android 10+，红米 K90 Pro Max（澎湃OS4）完全满足
        targetSdk = 34     // 不用 35，避免 Android 15+ 强制 edge-to-edge 对无关代码的干扰
        versionCode = 1
        versionName = "1.0.0"
    }

    buildTypes {
        release {
            isMinifyEnabled = false   // Xposed 模块不要混淆，避免 hook 入口被改名
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

// Xposed API 只参与编译，运行时由 LSPosed 框架提供，不会打包进 APK
dependencies {
    compileOnly("de.robv.android.xposed:api:82")
}
