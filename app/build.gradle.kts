import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.spotless)
}

/** 读取 local.properties（不进入 Git），用于 SDK 路径与高德 Key。 */
val localProperties: Properties =
    Properties().apply {
        val file = rootProject.file("local.properties")
        if (file.exists()) {
            file.inputStream().use { load(it) }
        }
    }

/** 读取 keystore.properties（不进入 Git），用于 Release 签名。 */
val keystoreProperties: Properties =
    Properties().apply {
        val file = rootProject.file("keystore.properties")
        if (file.exists()) {
            file.inputStream().use { load(it) }
        }
    }

/**
 * 高德 Key 按 buildType 注入。缺失时退回空串，让工程先能构建，
 * 运行时地图会显示空白网格而不是崩溃。
 */
fun amapKey(propertyName: String): String = localProperties.getProperty(propertyName, "").trim()

/**
 * 在线更新的 Release 仓库（`OWNER/REPO`）。
 *
 * 放在 gradle.properties 而不是写死在代码里：这是 fork 用户唯一需要改的地方，
 * 而且改了之后 `UpdateChecker` 的主源与页面链接会一起跟着走。
 */
fun updateRepo(): String = providers.gradleProperty("app.updateRepo").getOrElse("").trim()

/**
 * 应用包名（applicationId）。
 *
 * 高德 Key 绑定「包名 + 签名 SHA1」，所以每个自己编译的人都必须换成自己的包名，
 * 否则会和本项目发布的安装包互相覆盖，调用量也会记到同一把 Key 上。
 * 唯一来源是 gradle.properties 的 `app.applicationId`，默认值保持原包名，
 * 让 CI 与已有发布通道行为不变。
 */
fun appApplicationId(): String =
    providers
        .gradleProperty("app.applicationId")
        .getOrElse("")
        .trim()
        .ifEmpty { "com.hmilyld.daytrail" }

/**
 * 把仓库根目录的 CHANGELOG.md 打包进 APK 的 assets，供「关于 → 版本」离线读取。
 *
 * 不在 app/src/main/assets 里手抄一份：版本说明必须与发布说明同源，
 * 手抄的那份迟早会和根目录分叉。生成目录通过 Variant API 注册成 assets 源，
 * 不依赖约定目录，Release 的资源裁剪也不会漏掉它。
 */
abstract class CopyChangelogAsset : DefaultTask() {
    @get:InputFile
    abstract val changelog: RegularFileProperty

    @get:OutputDirectory
    abstract val outputDirectory: DirectoryProperty

    @TaskAction
    fun copyChangelog() {
        val target = outputDirectory.file("CHANGELOG.md").get().asFile
        target.parentFile?.mkdirs()
        changelog.get().asFile.copyTo(target, overwrite = true)
    }
}

/** 生成 changelog 的 assets 目录。每个变体都挂上，见下面的 `androidComponents`。 */
val generateChangelogAsset =
    tasks.register<CopyChangelogAsset>("generateChangelogAsset") {
        changelog.set(rootProject.layout.projectDirectory.file("CHANGELOG.md"))
        outputDirectory.set(layout.buildDirectory.dir("generated/changelogAssets"))
    }

android {
    namespace = "com.hmilyld.daytrail"
    compileSdk = 37

    defaultConfig {
        applicationId = appApplicationId()
        minSdk = 31
        targetSdk = 37
        versionCode = providers.gradleProperty("app.versionCode").get().toInt()
        versionName = providers.gradleProperty("app.versionName").get()
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        vectorDrawables { useSupportLibrary = true }

        // 轨迹纠偏走 Web 服务 API，用的是「Web 服务」类型的 Key，
        // 和地图 SDK 的 Android Key 不是一回事。缺失时为空串，
        // 界面会把「补全路线」按钮禁用。
        buildConfigField("String", "AMAP_WEB_KEY", "\"${amapKey("AMAP_WEB_KEY")}\"")

        // 在线更新源。默认从 gradle.properties 的 app.updateRepo 读（OWNER/REPO），
        // fork 的用户改成自己的仓库即可；留空则「检查更新」入口显示未配置，
        // 不会去请求一个不存在的仓库。
        buildConfigField("String", "UPDATE_REPO", "\"${updateRepo()}\"")
        buildConfigField("String", "UPDATE_FEED_URL", "\"${providers.gradleProperty("app.updateFeedUrl").getOrElse("")}\"")
    }

    signingConfigs {
        // 覆盖 AGP 自动生成的 debug 签名，指向仓库内固定的 debug.jks，
        // 保证任何机器上 debug SHA1 一致，不用重复申请高德 Key。
        getByName("debug") {
            storeFile = file("keystore/debug.jks")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
        create("release") {
            if (keystoreProperties.isNotEmpty()) {
                storeFile = rootProject.file(keystoreProperties.getProperty("storeFile"))
                storePassword = keystoreProperties.getProperty("storePassword")
                keyAlias = keystoreProperties.getProperty("keyAlias")
                keyPassword = keystoreProperties.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
            signingConfig = signingConfigs.getByName("debug")
            manifestPlaceholders["amapApiKey"] = amapKey("AMAP_KEY_DEBUG")
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
            manifestPlaceholders["amapApiKey"] = amapKey("AMAP_KEY_RELEASE")
            if (keystoreProperties.isNotEmpty()) {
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
        buildConfig = true
    }
    packaging {
        resources.excludes +=
            setOf(
                "/META-INF/{AL2.0,LGPL2.1}",
                "META-INF/DEPENDENCIES",
            )
    }
    lint {
        abortOnError = true
        checkReleaseBuilds = true
        warningsAsErrors = false
    }
    testOptions {
        unitTests.isReturnDefaultValues = true
        // Compose 的 @Preview 与资源相关的单测需要编译后的 Android 资源
        unitTests.isIncludeAndroidResources = true
    }
    sourceSets {
        // MigrationTestHelper 从 assets 里读导出的 schema，路径必须与 ksp 的
        // room.schemaLocation 一致，否则运行时找不到 5.json 这类历史版本。
        getByName("androidTest").assets.srcDirs(files("$projectDir/schemas"))
    }
}

/**
 * Kotlin 2.3 已移除 android.kotlinOptions，统一用 compilerOptions DSL。
 * jvmTarget 默认取 compileOptions.targetCompatibility，这里显式声明以免隐式行为。
 */
kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

/**
 * AGP 9 默认只给 debug 变体创建 host test（本地单元测试）。
 * Release 变体也跑一遍单测，确保 R8 开启后逻辑没有差异。
 * 同时 Compose Preview 的布局渲染需要 host test 打包资源，缺了会直接构建失败。
 */
androidComponents {
    // 每个变体的 assets 都加上「根目录 CHANGELOG.md」的生成目录。
    onVariants { variant ->
        variant.sources.assets?.addGeneratedSourceDirectory(
            generateChangelogAsset,
            { it.outputDirectory },
        )
    }
    beforeVariants { variantBuilder ->
        variantBuilder.hostTests[com.android.build.api.variant.HostTestBuilder.UNIT_TEST_TYPE]
            ?.enable = true
    }
}

/**
 * ktlint 官方风格（与 kotlin.code.style=official 一致）+ Google 的 100 列限制。
 * Compose 的 PascalCase 可组合函数名通过注解豁免。
 */
spotless {
    kotlin {
        target("src/**/*.kt")
        targetExclude("build/**/*.kt")
        ktlint("1.5.0").editorConfigOverride(
            mapOf(
                "ktlint_code_style" to "ktlint_official",
                "ktlint_function_naming_ignore_when_annotated_with" to "Composable",
                "max_line_length" to "100",
            ),
        )
    }
    kotlinGradle {
        target("*.kts")
        ktlint("1.5.0")
    }
}

/**
 * Room 的 schema 导出位置。
 *
 * 必须导出：轨迹是用户长期积累的数据，后续任何表结构变更都需要基于
 * schema 历史写 Migration，没有历史就只能猜。
 */
ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
    arg("room.generateKotlin", "true")
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)

    implementation(libs.androidx.navigation3.runtime)
    implementation(libs.androidx.navigation3.ui)

    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.androidx.work.runtime)

    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.serialization.json)

    // 高德地图 SDK。10.0.x 起已内置定位 SDK（AMapLocationClient 等），
    // 因此不能再单独引入 com.amap.api:location，否则会出现重复类。
    implementation(libs.amap.map)

    // 底部导航的液态玻璃：背景模糊、折射与高光。minSdk 31（Android 12）起可用。
    implementation(libs.haze)
    implementation(libs.haze.glass)

    debugImplementation(libs.androidx.compose.ui.tooling)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)

    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.room.testing)
    androidTestImplementation(platform(libs.androidx.compose.bom))
}
