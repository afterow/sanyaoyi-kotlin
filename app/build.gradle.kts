plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.ksp)
}

android {
    namespace = "com.afterow.sanyaoyi"
    compileSdk = 35

    // 单元测试针对 release 变体运行，与 assembleRelease 共享编译产物，避免重复编译 debug 链
    testBuildType = "release"

    defaultConfig {
        applicationId = "com.afterow.sanyaoyi"
        minSdk = 30
        targetSdk = 35
        versionCode = 59
        versionName = "1.22.6-rc1"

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

    // 静态检查：Error 一律阻断（本地 lintRelease 与发布打包都会失败），Warning 只留档
    lint {
        abortOnError = true
        checkReleaseBuilds = true
        checkDependencies = false
        warningsAsErrors = false
        htmlReport = true
        xmlReport = true
        sarifReport = false
    }
    testOptions {
        unitTests.isIncludeAndroidResources = true
    }
}

// Room 把 schema 导出到 app/schemas（@Database exportSchema = true）：
// 每个版本一份 JSON，改动表结构时 diff 就能看出迁移是否漏写，也便于后续写迁移测试
ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

// 截图类用例（Robolectric 整页渲染）单跑很吃内存，可按需单独筛：
//   默认全跑；-PskipScreenshots 只跑逻辑；-PonlyScreenshots 只跑截图
// 样张数量再按 -PshotTier=core 收窄到 20 余张核心页（默认 full 全量），落盘统一走 testing/Shots
tasks.withType<Test>().configureEach {
    useJUnit {
        if (providers.gradleProperty("onlyScreenshots").isPresent) {
            includeCategories("com.afterow.sanyaoyi.testing.ScreenshotTest")
        }
        if (providers.gradleProperty("skipScreenshots").isPresent) {
            excludeCategories("com.afterow.sanyaoyi.testing.ScreenshotTest")
        }
    }
}

dependencies {

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.appcompat)
    implementation(libs.material)
    implementation(libs.androidx.lifecycle.viewmodel.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.kotlinx.coroutines.android)

    implementation(libs.tyme4j)
    implementation(libs.brotli.dec) // 学堂正文 Brotli 解压
    implementation(libs.zxing.core) // 卦例卡片二维码生成与识图导入（纯 Java，无相机权限）

    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)



    implementation(libs.androidx.activity)

    // 只对齐「传递依赖被解析成哪个版本」，不新增任何代码可用的库：
    //  - material 的主题/布局需要 constraintlayout，但它声明的是 2.2.1
    //  - appcompat 声明 fragment 1.5.4 / savedstate 1.4.0，比本项目其余依赖要求的更旧
    // 钉成实际使用且经过回归的版本，避免依赖图随上游 pom 漂移
    constraints {
        implementation(libs.androidx.constraintlayout)
        implementation(libs.androidx.fragment)
        implementation(libs.androidx.savedstate)
        implementation(libs.androidx.savedstate.android)
    }
    testImplementation(libs.junit)
    testImplementation("org.robolectric:robolectric:4.18.1")
    testImplementation("androidx.test:core:1.7.0")
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)
}

tasks.withType<Test>().configureEach {
    // android-all 统一从 Maven 官方源下载：镜像上的 jar 带损坏的 INDEX.LIST，
    // 在 Gradle 9 的 classloader 下会触发 InvalidJarIndexError。
    systemProperty("robolectric.dependency.repo.url", "https://repo1.maven.org/maven2")
    systemProperty("robolectric.dependency.repo.id", "mavenCentral")
    systemProperty(
        "screenshot.dir",
        (project.findProperty("screenshotDir") ?: "${layout.buildDirectory.get()}/screenshots").toString()
    )
    // 截图分级：full（默认，全量样张）| core（只写 20 余张核心样张，日常改动够用）
    systemProperty("shot.tier", (project.findProperty("shotTier") ?: "full").toString())
    // 31 个测试类并行跑（GitHub runner 2 核），截图文件名唯一、无 @BeforeClass 共享状态
    maxParallelForks = 2
    maxHeapSize = "1g"

    // 4G 小机器一次跑不完整个测试集：-PforkEvery=1 让每个测试类起一个 JVM，
    // 内存随类回收；-Pshard=1/3 只跑哈希分片里的三分之一（可多机/多次并行）
    (project.findProperty("forkEvery") as String?)?.toIntOrNull()?.let { forkEvery = it.toLong() }
    applyShardFilter(this)
}

/**
 * 测试分片：-Pshard=N/M（N 从 1 起）按测试类名的哈希取模，把用例切成 M 片跑第 N 片。
 * 只做过滤，不改变任何测试本身的执行方式；不带该参数时行为与原来完全一致。
 */
fun applyShardFilter(task: Test) {
    val spec = (task.project.findProperty("shard") as String?)?.split("/") ?: return
    if (spec.size != 2) return
    val index = spec[0].toIntOrNull() ?: return
    val total = spec[1].toIntOrNull() ?: return
    if (total <= 0 || index < 1 || index > total) return

    val testRoot = task.project.file("src/test/java")
    val nameRegex = Regex("""^\s*(?:@\w+(?:\([^)]*\))?\s*)*class\s+(\w+)""", RegexOption.MULTILINE)
    val classes = testRoot.walkTopDown()
        .filter { it.isFile && it.extension == "kt" }
        .mapNotNull { file ->
            val pkg = file.parentFile.relativeTo(testRoot).path.replace('/', '.').trim('.')
            nameRegex.find(file.readText())?.groupValues?.get(1)?.let { name ->
                if (pkg.isEmpty()) "com.afterow.sanyaoyi.$name" else "com.afterow.sanyaoyi.$pkg.$name"
            }
        }
        .sorted()
        .toList()

    val picked = classes.filterIndexed { i, name ->
        Math.floorMod(name.hashCode(), total) == index - 1
    }
    task.filter {
        isFailOnNoMatchingTests = false
        picked.forEach { includeTestsMatching(it) }
    }
    task.doFirst {
        println("测试分片 $index/$total：${picked.size}/${classes.size} 个测试类")
    }
}
