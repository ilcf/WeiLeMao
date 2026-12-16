plugins {
    alias(libs.plugins.android.application)
    // AGP 9 起 Kotlin 支持是内置的，不再需要 org.jetbrains.kotlin.android 插件
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.room)
}

// —— 正式签名 ——
// 签名文件和密码不进代码仓库，由 GitHub Actions 从 Secrets 里取出来、通过环境变量传进来。
// 固定签名的意义：每次编译出来的 APK 签名都一样，手机上才能直接覆盖升级，数据不丢。
val signingKeystorePath: String? = System.getenv("SIGNING_KEYSTORE_PATH")

// 版本号：在 GitHub Actions 上用"第几次编译"自动递增，保证新包永远能覆盖旧包
val buildNumber: Int = System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull() ?: 1

android {
    namespace = "com.ilcf.weilemao"

    // 编译用的 SDK：37.1（Android 17 的季度更新版）。Compose BOM 2026.11.01 要求至少这个版本。
    // 只影响"编译时能用哪些 API"，不影响 App 能装在哪些手机上（那个看 minSdk）。
    compileSdk {
        version = release(37) {
            minorApiLevel = 1
        }
    }

    defaultConfig {
        applicationId = "com.ilcf.weilemao"
        minSdk = 26
        targetSdk = 37
        versionCode = buildNumber
        versionName = "0.1.$buildNumber"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        if (signingKeystorePath != null) {
            create("release") {
                storeFile = file(signingKeystorePath)
                storePassword = System.getenv("SIGNING_STORE_PASSWORD")
                keyAlias = System.getenv("SIGNING_KEY_ALIAS")
                keyPassword = System.getenv("SIGNING_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            // 有正式签名就用正式签名；本地没配时退回 debug 签名，只能自己测试用，别发给朋友
            signingConfig = if (signingKeystorePath != null) {
                signingConfigs.getByName("release")
            } else {
                signingConfigs.getByName("debug")
            }
            // 先不开混淆。Room 和序列化开混淆要额外配规则，等功能稳定后再考虑
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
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

// Room 每次编译都会把表结构导出成 JSON 放到 app/schemas。
// 这个目录要提交进 git：以后升级数据库写 Migration、测试迁移都要对照它。
room {
    schemaDirectory("$projectDir/schemas")
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)

    // Compose：用 BOM 统一版本
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    debugImplementation(libs.androidx.compose.ui.tooling)

    // 图片加载（显示猫咪照片、缩略图）
    implementation(libs.coil.compose)

    // 日历月视图
    implementation(libs.calendar.compose)

    // 水印相机（CameraX）
    implementation(libs.androidx.camera.core)
    implementation(libs.androidx.camera.camera2)
    implementation(libs.androidx.camera.lifecycle)
    implementation(libs.androidx.camera.view)

    // 导航（类型安全路由需要 kotlinx.serialization）
    implementation(libs.androidx.navigation.compose)
    implementation(libs.kotlinx.serialization.json)

    // Room 数据库
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)

    // 测试
    testImplementation(libs.junit)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.room.testing)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
}
