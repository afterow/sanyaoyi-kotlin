// 插件与依赖统一走 Google / Maven Central / Gradle 插件门户官方源。
// 不再叠加阿里云镜像：镜像未同步 KSP 插件 marker，且与官方源混用时版本解析行为不一致。
pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "sanyaoyi"
include(":app")
