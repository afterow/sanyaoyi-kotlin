package com.afterow.sanyaoyi.testing

/**
 * JUnit 类别标记：凡会启 Robolectric 渲染整页、把 PNG 落到 build/screenshots 的用例都标上它。
 *
 * 这类用例单个就要几百 MB 堆内存，4GB 机器上跑不动整套，因此和纯逻辑用例分开：
 *  - 平时：`./gradlew testReleaseUnitTest`（全跑）
 *  - 只跑逻辑：`./gradlew testReleaseUnitTest -PskipScreenshots`
 *  - 只跑截图：`./gradlew testReleaseUnitTest -PonlyScreenshots`
 */
interface ScreenshotTest
