# Add project specific ProGuard rules here.
# You can control the set of applied configuration files using the
# proguardFiles setting in build.gradle.

# Kotlin 元数据与注解（R8 必需）
-keepattributes Annotation, Signature, Exceptions, InnerClasses, EnclosingMethod
-keepattributes *Annotation*
-keep class kotlin.Metadata { *; }
-dontwarn kotlin.**
-dontwarn org.jetbrains.annotations.**

# Room：保留实体、DAO、数据库类及其所有成员（Room 编译期生成 + 运行期反射）
-keep class * extends androidx.room.RoomDatabase { *; }
-keep @androidx.room.Entity class * { *; }
-keep @androidx.room.Dao class * { *; }
-keep class com.afterow.sanyaoyi.data.AppDatabase { *; }
-keep class com.afterow.sanyaoyi.data.DivinationRecord { *; }
-keep class com.afterow.sanyaoyi.data.DivinationRecordDao { *; }

# tyme4j 历法库：包名 com.tyme（旧版 cn.6tail.tyme），内部有枚举/反射，整体保留
-keep class com.tyme.** { *; }
-keep class cn.6tail.tyme.** { *; }
-dontwarn com.tyme.**
-dontwarn cn.6tail.tyme.**

# Brotli 解压库：保留全部
-keep class org.brotli.dec.** { *; }
-dontwarn org.brotli.dec.**

# 运行库告警抑制
-dontwarn androidx.**
-dontwarn com.google.android.material.**
-dontwarn android.support.**

# 保留源码行号便于崩溃排查
-keepattributes SourceFile, LineNumberTable
