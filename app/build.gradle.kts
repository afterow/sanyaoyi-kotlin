plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.ksp)
}

android {
    viewBinding {
        enable =true
    }
    namespace = "com.afterow.sanyaoyi"
    compileSdk = 37

    // 单元测试针对 release 变体运行，与 assembleRelease 共享编译产物，避免重复编译 debug 链
    testBuildType = "release"

    defaultConfig {
        applicationId = "com.afterow.sanyaoyi"
        minSdk = 30
        targetSdk = 35
        versionCode = 29
        versionName = "1.17.7"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    // 正文已是 Brotli 压缩，避免打包时二次 deflate（否则省不下体积）
    androidResources {
        noCompress += "br"
    }
    
    signingConfigs {
            create("release") {
                storeFile = file(".././key.keystore")
                storePassword = System.getenv("KEYSTORE_PASSWORD")
                keyAlias = System.getenv("KEY_ALIAS")
                keyPassword = System.getenv("KEY_ALIAS_PASSWORD")
            }
        }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            signingConfig = signingConfigs.getByName("release") // 关联签名配置
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlin {
        compilerOptions {
            jvmTarget = org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17
        }
    }
    buildFeatures {
        viewBinding = true
    }
    testOptions {
        unitTests.isIncludeAndroidResources = true
    }
}

dependencies {

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.appcompat)
    implementation(libs.material)
    implementation(libs.androidx.constraintlayout)
    implementation(libs.androidx.lifecycle.livedata.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.androidx.navigation.fragment.ktx)
    implementation(libs.androidx.navigation.ui.ktx)

    implementation(libs.tyme4j)
    implementation(libs.brotli.dec) // 学堂正文 Brotli 解压

    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)



    implementation(libs.androidx.activity)
    testImplementation(libs.junit)
    testImplementation("org.robolectric:robolectric:4.18.1")
    testImplementation("androidx.test:core:1.7.0")
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)
}

tasks.withType<Test>().configureEach {
    // CI 用 Maven 官方源下载 android-all：阿里云镜像的 jar 带损坏的 INDEX.LIST，
    // 在 Gradle 9 的 classloader 下会触发 InvalidJarIndexError。本地仍走阿里云加速。
    if (System.getenv("CI") == "true") {
        systemProperty("robolectric.dependency.repo.url", "https://repo1.maven.org/maven2")
        systemProperty("robolectric.dependency.repo.id", "mavenCentral")
    } else {
        systemProperty("robolectric.dependency.repo.url", "https://maven.aliyun.com/repository/public")
        systemProperty("robolectric.dependency.repo.id", "aliyun")
    }
    systemProperty(
        "screenshot.dir",
        (project.findProperty("screenshotDir") ?: "${layout.buildDirectory.get()}/screenshots").toString()
    )
    // 31 个测试类并行跑（GitHub runner 2 核），截图文件名唯一、无 @BeforeClass 共享状态
    maxParallelForks = 2
    maxHeapSize = "1g"
}
