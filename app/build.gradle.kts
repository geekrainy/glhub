import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

val keystoreProps = Properties().apply {
    val f = rootProject.file("keystore.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}

/** 版本号集中在这里，供 defaultConfig 与产物命名共用 */
val appVersionName = "1.5.10"
val appVersionCode = 22

android {
    namespace = "com.geekrainy.glhub"
    compileSdk = 36
    buildToolsVersion = "36.0.0"

    defaultConfig {
        applicationId = "com.geekrainy.glhub"
        minSdk = 24
        targetSdk = 36
        versionCode = appVersionCode
        versionName = appVersionName

        // 更新检测的地址（fork 后改成自己的仓库 / 官网即可）
        //  - SITE_API：Cloudflare 官网的静态清单，国内访问更稳，默认优先走它
        //  - SITE_URL：官网首页，下载失败时打开用
        //  - RELEASE_API：GitHub Releases 接口，官网不可用时兜底
        buildConfigField("String", "SITE_API", "\"https://glhub.geekrainy.com/update.json\"")
        buildConfigField("String", "SITE_URL", "\"https://glhub.geekrainy.com/\"")
        buildConfigField(
            "String",
            "RELEASE_API",
            "\"https://api.github.com/repos/geekrainy/glhub/releases/latest\""
        )
    }

    signingConfigs {
        create("release") {
            if (keystoreProps.isNotEmpty()) {
                storeFile = rootProject.file(keystoreProps.getProperty("storeFile"))
                storePassword = keystoreProps.getProperty("storePassword")
                keyAlias = keystoreProps.getProperty("keyAlias")
                keyPassword = keystoreProps.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("release")
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }

    /**
     * 按 ABI 拆分安装包：每个架构只带自己的 so，另外保留一个 universal 包
     * 给不知道架构的用户、以及模拟器/特殊设备兜底。
     * AGP 会自动为拆分包分配 versionCode（base + 1000×序号），保证同一个
     * 架构上的升级链单调递增；通用包沿用 base versionCode。
     */
    splits {
        abi {
            isEnable = true
            reset()
            include("armeabi-v7a", "arm64-v8a", "x86", "x86_64")
            isUniversalApk = true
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
        resources.excludes += setOf("/META-INF/{AL2.0,LGPL2.1}", "META-INF/DEPENDENCIES")
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.navigation:navigation-compose:2.8.9")

    val composeBom = platform("androidx.compose:compose-bom:2025.04.00")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    debugImplementation("androidx.compose.ui:ui-tooling")

    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("org.jsoup:jsoup:1.18.3")
    implementation("io.coil-kt:coil-compose:2.7.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    // 底栏的背景模糊（Android 12+ 走 RenderNode，低版本自动降级为半透明遮罩）
    implementation("dev.chrisbanes.haze:haze:1.6.10")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.jsoup:jsoup:1.18.3")
    // Android 自带的 org.json 只是 stub，单测里要真实实现来验证更新清单解析
    testImplementation("org.json:json:20240303")
}

/**
 * 汇总 release 产物到 dist/：各 ABI 拆分包 + universal 包 + AAB，
 * 文件名统一成 glhub-<版本>-<abi>.apk / glhub-<版本>.aab。
 *
 * 用法：./gradlew collectDist
 */
tasks.register<Copy>("collectDist") {
    group = "distribution"
    description = "把 release 产物（各 ABI 拆分包、universal 包、AAB）整理到 dist/"

    dependsOn("assembleRelease", "bundleRelease")

    from(layout.buildDirectory.dir("outputs/apk/release")) {
        include("*.apk")
        eachFile {
            val parts = name.removeSuffix(".apk").split("-")
            // app-arm64-v8a-release.apk → arm64-v8a；app-universal-release.apk → universal
            val abi = if (parts.size > 2) parts.subList(1, parts.size - 1).joinToString("-") else "universal"
            name = "glhub-$appVersionName-$abi.apk"
        }
    }
    from(layout.buildDirectory.dir("outputs/bundle/release")) {
        include("*.aab")
        rename { "glhub-$appVersionName.aab" }
    }
    into(rootProject.layout.projectDirectory.dir("dist"))
}
