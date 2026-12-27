import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

// 版本号三段数字，versionCode 用公式 major*10000 + minor*100 + patch（与客户端 parseVersionCode 一字不差）
val appVersionName = "0.6.36"
val appVersionCode = appVersionName
    .split(".")
    .map { it.toInt() }
    .let {
        it.getOrElse(0) { 0 } * 10000 +
            it.getOrElse(1) { 0 } * 100 +
            it.getOrElse(2) { 0 }
    }

// Release 签名：读取根目录 keystore.properties（不入 git）；缺文件时跳过签名
val keystorePropsFile = rootProject.file("keystore.properties")
val keystoreProps = Properties().apply {
    if (keystorePropsFile.exists()) keystorePropsFile.inputStream().use { load(it) }
}

// 内置喵喵输入法包同步：构建前把电视端工程的最新 debug 包拷进 assets。
// 之前靠手工拷贝，改完面板忘了再拷一次，手机上一点安装就把旧的白底版推回电视了。
// file() 在模块脚本里是相对模块目录（app/），所以用 rootProject.file 往上跳一级
val imeApkSrc = rootProject.file("../maomao-verify/ime/build/outputs/apk/debug/ime-debug.apk")
val syncImeApk = tasks.register<Copy>("syncImeApk") {
    description = "把电视端输入法最新构建拷进 assets"
    onlyIf { imeApkSrc.exists() }
    from(imeApkSrc)
    into(file("src/main/assets"))
    rename { "maomao-ime.apk" }
}
tasks.matching { it.name == "preBuild" }.configureEach { dependsOn(syncImeApk) }

android {
    namespace = "com.tvinstaller"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.tvinstaller"
        minSdk = 26
        targetSdk = 36
        versionCode = appVersionCode
        versionName = appVersionName
    }

    signingConfigs {
        create("release") {
            if (keystorePropsFile.exists()) {
                storeFile = rootProject.file(keystoreProps.getProperty("storeFile"))
                storePassword = keystoreProps.getProperty("storePassword")
                keyAlias = keystoreProps.getProperty("keyAlias")
                keyPassword = keystoreProps.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            // P13：原来 false，等于 proguard 规则挂着不用，包体积和内嵌 APK 都吃在这上面
            isMinifyEnabled = true
            // 资源压缩暂不一起开：assets 里的 maomao-ime.apk 是运行时读的，先只做代码侧，减小变量
            isShrinkResources = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            if (keystorePropsFile.exists()) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2025.06.00"))
    implementation("androidx.core:core-ktx:1.16.0")
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.9.1")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.9.1")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-core")
    implementation("dev.mobile:dadb:2.0.0")
    // 应用内在线更新：独立 HTTP 客户端访问 Gitee/GitHub Release 并下载 APK
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    debugImplementation("androidx.compose.ui:ui-tooling")
    testImplementation("junit:junit:4.13.2")
}

