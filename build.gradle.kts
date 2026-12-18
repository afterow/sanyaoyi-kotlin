// Top-level build file where you can add configuration options common to all sub-projects/modules.
// AGP 9.6 起内置 Kotlin（built-in Kotlin）默认开启，默认 KGP 为 2.5.0。
// 这里显式声明 KGP/KSP 版本，锁定到项目期望的版本，避免随 AGP 默认值漂移。
buildscript {
    dependencies {
        classpath("org.jetbrains.kotlin:kotlin-gradle-plugin:2.5.0")
        classpath("com.google.devtools.ksp:symbol-processing-gradle-plugin:2.3.15")
    }
}

plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.ksp) apply false
}
