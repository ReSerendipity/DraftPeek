import java.security.KeyStore
import java.security.MessageDigest
import java.util.Properties
import java.util.zip.CRC32
import java.util.zip.ZipFile
import org.gradle.api.DefaultTask
import org.gradle.api.file.ConfigurableFileCollection
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputFiles
import org.gradle.api.tasks.OutputDirectory
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction

plugins {
    id("com.android.application")
    id("com.google.dagger.hilt.android")
    id("com.google.devtools.ksp")
    id("org.jetbrains.kotlin.plugin.compose")
    jacoco
}

// REFACTOR: [H1] - 签名配置外置到 signing.gradle，避免凭据读取逻辑污染主构建脚本。
// 详见 app/signing.gradle（Fail Fast + 配置外置原则）。
apply(from = "signing.gradle")

android {
    namespace = "com.draftpeek"
    compileSdk = libs.versions.compileSdk.get().toInt()
    buildToolsVersion = libs.versions.buildTools.get()

    defaultConfig {
        applicationId = "com.draftpeek"
        minSdk = libs.versions.minSdk.get().toInt()
        targetSdk = libs.versions.targetSdk.get().toInt()

        // Version management: centralized in gradle.properties
        // versionCode: Integer, must increase monotonically with each release
        // versionName: Major.Minor.Patch format
        // Both versionCode and versionName must increment together
        // To bump: ./gradlew bumpVersion -Pbump=patch (or major/minor)
        val vMajor = (project.findProperty("draftpeek.version.major") as? String)?.toInt() ?: 1
        val vMinor = (project.findProperty("draftpeek.version.minor") as? String)?.toInt() ?: 0
        val vPatch = (project.findProperty("draftpeek.version.patch") as? String)?.toInt() ?: 0
        versionCode = vMajor * 10000 + vMinor * 100 + vPatch
        versionName = "$vMajor.$vMinor.$vPatch"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        // NDK ABI filters: ensure native libraries (SQLCipher, tree-sitter) are packaged
        // for the supported ABIs. Without this, R8/APK packaging may exclude native libs,
        // causing UnsatisfiedLinkError at runtime.
        // T7(P2): 裁剪 x86（32 位模拟器 ABI，真实设备占比可忽略），
        // 保留 x86_64 —— CI macrobenchmark 在 x86_64 模拟器上装 release APK
        // （android.yml / release.yml 的 benchmark 腿均依赖，裁剪会破坏性能门禁）。
        ndk {
            abiFilters += listOf("arm64-v8a", "armeabi-v7a", "x86_64")
        }

        // ===== AI 对抗：构建期基线注入（零误报核心机制） =====
        // 所有基线值绝不硬编码在源码中，通过 Gradle 构建期注入。
        // CI 无签名时返回空字符串/0占位，所有校验自动跳过，零误报。
        buildConfigField(
            "String",
            "OFFICIAL_SIGNATURE_SHA256",
            "\"${fetchOfficialSignatureSha256()}\""
        )
        // DEX_CRC_BASELINE 不再是 BuildConfig 字段：基线值写进 BuildConfig 会改 classes.dex 自身
        // 的字节，形成"基线依赖 dex / dex 依赖基线"的死循环，永远收敛不到第一次就正确的值。
        // 现在基线由 DexCrcBaselineTask 生成为 **assets/dex_crc_baseline.txt**（asset 不参与
        // dex 计算，因此没有循环），运行时由 AiDetector 从 assets 读回。
        buildConfigField(
            "String",
            "LEGAL_NOTICE_HASH",
            "\"${computeLegalNoticeHash()}\""
        )
        // AI 防护回滚开关
        buildConfigField(
            "boolean",
            "AI_PROTECTION_ENABLED",
            "${project.findProperty("draftpeek.aiProtection.enabled") ?: "true"}"
        )

        // SECURITY VULN-005: Native C-layer anti-detection
        // CMake builds native_security.so with anti-debugging checks that
        // are harder to hook with Frida than Java/Kotlin methods.
        externalNativeBuild {
            cmake {
                cppFlags("-std=c++17")
                cFlags("-Wall", "-Werror", "-O2")
                arguments("-DANDROID_STL=c++_static")
            }
        }
    }

    lint {
        disable += setOf("MissingTranslation", "ExtraTranslation")
        // 冻结存量 lint 债务（测试体系评估报告 P2-8）：基线中记录当前全部存量问题，
        // CI 的 lint 门禁此后只对新代码引入的问题报警——「存量冻结、增量收紧」。
        // 存量清偿后可用 ./gradlew :app:updateLintBaseline<Variant> 重新生成收窄基线。
        baseline = file("lint-baseline.xml")
    }

    // AGP 9 新 DSL 默认关闭 buildConfig / resValues；本项目通过 BuildConfig 字段注入
    // 构建期安全基线，并通过 resValue 定义多环境 app_name，须显式开启。
    buildFeatures {
        buildConfig = true
        resValues = true
    }

    buildTypes {
        debug {
            resValue("bool", "leak_canary_add_launcher_icon", "false")
            // 启用 debug 变体单元测试覆盖率采集（JaCoCo .exec），
            // 否则单元测试虽跑但通过，却不产出覆盖率数据，导致覆盖率门禁“无数据即绿”。
            enableUnitTestCoverage = true
            // T3: debug 变体也必须有 CRASH_REPORT_URL 字段（DraftPeekApp 统一引用），
            // 默认空 = 关闭远程上报；与 release 同一 gradle property 注入。
            buildConfigField(
                "String",
                "CRASH_REPORT_URL",
                "\"${project.findProperty("CRASH_REPORT_URL") ?: ""}\""
            )
        }
        release {
            signingConfig = signingConfigs.getByName("release")
            // SECURITY VULN-002: 启用 R8 代码收缩/优化/混淆。
            // proguard-rules.pro 已配置精细化的 keep 规则保护反射库
            // (Apache POI, JGit, sora-editor, tree-sitter) 和安全类。
            // -optimizations !field/marking/final 仅禁用导致 DirectAccessProps
            // IllegalAccessError 的特定优化，其他优化（内联、死代码删除）正常启用。
            isMinifyEnabled = true
            isShrinkResources = true
            buildConfigField("boolean", "IS_BETA", "false")
            buildConfigField("String", "BUILD_CHANNEL", "\"production\"")
            // T3: 崩溃上报端点。默认空 = 关闭（本地仅文件记录）；CI/发布时经
            // gradle property CRASH_REPORT_URL 注入（如自建 AppLogger 上报服务）。
            buildConfigField(
                "String",
                "CRASH_REPORT_URL",
                "\"${project.findProperty("CRASH_REPORT_URL") ?: ""}\""
            )
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
        create("beta") {
            // Pre-release build type for beta/rc testing.
            // Uses debug signing (no release keystore needed for QA builds).
            // Enables R8 minification to catch proguard issues before production release.
            initWith(buildTypes.getByName("release"))
            signingConfig = signingConfigs.getByName("debug")
            buildConfigField("boolean", "IS_BETA", "true")
            buildConfigField("String", "BUILD_CHANNEL", "\"beta\"")
        }
    }

    // ===== Multi-environment deployment via productFlavors =====
    // Supports three environments: dev (development), staging (QA/beta), production (release)
    // Each flavor has its own applicationId suffix and BuildConfig flags.
    // Usage: ./gradlew assembleDevDebug, assembleStagingRelease, assembleProductionRelease
    flavorDimensions += "environment"
    productFlavors {
        create("dev") {
            dimension = "environment"
            applicationIdSuffix = ".dev"
            versionNameSuffix = "-dev"
            // Enable extra debugging features in dev
            buildConfigField("boolean", "IS_DEBUG_BUILD", "true")
            buildConfigField("String", "ENVIRONMENT_NAME", "\"dev\"")
            resValue("string", "app_name", "DraftPeek Dev")
        }
        create("staging") {
            dimension = "environment"
            applicationIdSuffix = ".staging"
            versionNameSuffix = "-staging"
            buildConfigField("boolean", "IS_DEBUG_BUILD", "false")
            buildConfigField("String", "ENVIRONMENT_NAME", "\"staging\"")
            resValue("string", "app_name", "DraftPeek Staging")
        }
        create("production") {
            dimension = "environment"
            // No suffix — production uses the base applicationId
            buildConfigField("boolean", "IS_DEBUG_BUILD", "false")
            buildConfigField("String", "ENVIRONMENT_NAME", "\"production\"")
            resValue("string", "app_name", "撰码轻览")
        }
    }

    // Baseline Profile: pre-compile AOT rules for critical user journeys
    // The baseline-prof.txt file is generated by running macrobenchmark tests
    // and placed in src/main/baseline-prof.txt (or src/release/baseline-prof.txt).
    // R8 uses these rules to pre-compile hot paths, reducing app startup time.
    // To generate: ./gradlew :benchmark:connectedDebugAndroidTest
    // Then copy the generated baseline-prof.txt to src/main/baseline-prof.txt

    compileOptions {
        isCoreLibraryDesugaringEnabled = true
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlin {
        compilerOptions {
            jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
        }
    }

    testOptions {
        unitTests {
            isReturnDefaultValues = true
        }
    }

    // Compose Compiler metrics: generate stability configuration and recomposition
    // reports for performance optimization. Files are output to build/compose-metrics/.
    // Enabled by default in debug builds; disabled in release builds unless explicitly
    // requested. Override: -PcomposeMetrics=false to disable, -PcomposeMetrics=true to
    // force-enable (e.g. for release builds).
    // Output: build/compose-metrics/<module>-recomposition-report.txt
    kotlin {
        val isDebugBuild = gradle.startParameter.taskNames.any { it.contains("debug", ignoreCase = true) }
        val metricsEnabled = when (project.findProperty("composeMetrics")?.toString()) {
            "true" -> true
            "false" -> false
            else -> isDebugBuild // default: enabled for debug, disabled for release
        }
        if (metricsEnabled) {
            compilerOptions {
                val buildDir = project.layout.buildDirectory.asFile.get().absolutePath
                freeCompilerArgs.addAll(
                    listOf(
                        "-P",
                        "plugin:androidx.compose.compiler.plugins.kotlin:metricsDestination=" +
                            buildDir + "/compose-metrics",
                        "-P",
                        "plugin:androidx.compose.compiler.plugins.kotlin:reportsDestination=" +
                            buildDir + "/compose-reports"
                    )
                )
            }
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    // SECURITY VULN-005: Native C-layer anti-detection build configuration
    externalNativeBuild {
        cmake {
            path = file("src/main/cpp/CMakeLists.txt")
            version = "3.22.1"
        }
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
            // JUnit 5 各 artifact 均携带同名许可文件，MergeJavaRes 会因重名冲突失败
            excludes += "META-INF/LICENSE.md"
            excludes += "META-INF/LICENSE-notice.md"
            // jsch and jspecify both provide META-INF/versions/9/OSGI-INF/MANIFEST.MF
            excludes += "META-INF/versions/9/OSGI-INF/MANIFEST.MF"
            // Generic OSGI manifest duplicates from transitive dependencies
            excludes += "META-INF/OSGI-INF/MANIFEST.MF"
            // Additional common duplicate resources
            excludes += "META-INF/*.SF"
            excludes += "META-INF/*.DSA"
            excludes += "META-INF/*.RSA"
        }
    }
}

configurations.all {
    exclude(group = "org.jetbrains", module = "annotations-java5")
    // Exclude legacy Atlassian commonmark 0.13.0 — we use org.commonmark:0.24.0 directly
    exclude(group = "com.atlassian.commonmark")
}

dependencies {
    implementation(project(":core:common"))
    implementation(project(":core:ui"))
    implementation(project(":core:designsystem"))
    implementation(project(":core:data"))
    // 依赖倒置（T1）：MainActivity/DraftPeekApp 直接引用领域接口与 model
    implementation(project(":core:domain"))
    // 同步协调器装配层（阶段 B §6② T0）：app 需直接可见 core:sync / core:crdt 的类型
    // （SyncCoordinator / SyncTransport / LocalSnapshotSource / SyncMerger / CrdtSyncMerger）。
    // 此前仅经 core:data、feature:stats 以 implementation 形式传递，未暴露到 app 编译类路径。
    implementation(project(":core:sync"))
    implementation(project(":core:crdt"))
    implementation(project(":feature:browser"))
    implementation(project(":feature:editor"))
    implementation(project(":feature:settings"))
    implementation(project(":feature:stats"))
    implementation(project(":feature:terminal"))

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.appcompat)
    implementation(libs.datastore.preferences)
    // Global Coil ImageLoaderFactory implementation in DraftPeekApp.
    implementation(libs.coil)

    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.material3)
    implementation(libs.compose.material3.window.size)
    implementation(libs.compose.material.icons.extended)
    implementation(libs.navigation.compose)

    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
    implementation(libs.hilt.navigation.compose)

    implementation(libs.windowmanager)

    // SECURITY VULN-009: Google Play Integrity API for device integrity verification
    implementation(libs.play.integrity)

    // Java 8+ API desugaring (required by tree-sitter native bindings)
    coreLibraryDesugaring(libs.desugar)

    // Baseline Profile Installer — runtime library for on-device profile installation.
    // Required alongside baseline-prof.txt for AOT compilation of critical user journeys.
    implementation(libs.profileinstaller)

    // Glance AppWidget — home screen widget for recent files quick access
    implementation(libs.glance.appwidget)
    implementation(libs.glance.material3)

    // ===== 全功能实施指南 v1.0: 新功能依赖 =====
    // Note: These dependencies are defined in libs.versions.toml.
    // Uncomment when the corresponding feature modules are integrated into Gradle.
    //
    // CRDT (real-time collaborative editing) — decided not to implement (see ADR-001); scaffold removed 2026-09-12.
    //
    // Cloud Sync (choose one or both storage backends):
    // implementation(libs.aws.java.sdk.s3)
    // implementation(libs.dropbox.core.sdk)

    debugImplementation(libs.leakcanary.android)
    debugImplementation(libs.compose.ui.tooling)

    // Logging: Timber 统一日志门面（debug 输出到 Logcat，release 输出到文件）
    implementation(libs.timber)

    // Unit test dependencies
    testImplementation(libs.junit5.api)
    testRuntimeOnly(libs.junit5.engine)
    testImplementation(libs.junit5.params)
    testImplementation(libs.mockk)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.turbine)
    testImplementation(libs.robolectric)
    // AndroidX test core for ApplicationProvider (Robolectric tests)
    testImplementation(libs.androidx.test.core)
    testImplementation(libs.androidx.test.ext.junit)
    // JUnit Vintage engine for JUnit 4 tests (Robolectric @RunWith)
    testRuntimeOnly("org.junit.vintage:junit-vintage-engine:5.11.3")

    // Android instrumented test dependencies (Compose UI Test)。:app 带 dev/production
    // flavor，根级聚合任务 connectedDebugAndroidTest 匹配不到它，所以这 4 个测试文件
    // （23 个 @Test）此前既没编译过也没执行过——补齐依赖后才谈得上跑。
    androidTestImplementation(platform(libs.compose.bom))
    androidTestImplementation(libs.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.test.ext.junit)
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()

    // WHY：本模块的 Robolectric 测试（RouteTest / AntiDebug*Test）之前对 JaCoCo 完全不可见 ——
    // Robolectric 用自己的 SandboxClassLoader 重新加载被测类，绕过了默认按「类路径位置」匹配的
    // 插桩，于是「明明被测到」的类在报告里 covered=0。isIncludeNoLocationClasses 让 agent 不再
    // 按位置过滤；excludes 掉 jdk.internal.* 是 JDK 9+ 上的标准配套（否则 agent 会在模块化 JDK
    // 内部类上崩）。与 feature/settings 同一处理，详见 GOTCHAS #DP-09。
    configure<org.gradle.testing.jacoco.plugins.JacocoTaskExtension> {
        isIncludeNoLocationClasses = true
        excludes = listOf("jdk.internal.*")
    }
}

// ===== JaCoCo 单元测试覆盖率报告 =====
// 注册 jacocoTestReport 任务，汇总所有变体单元测试产生的 .exec 执行数据，
// 生成 app/build/reports/jacoco/jacocoTestReport/jacocoTestReport.xml，
// 供「Check Coverage Threshold」门禁读取。
// 修复前：未启用 enableUnitTestCoverage 且未注册该任务，报告从不生成，
// 覆盖率门禁因「无数据即绿」被绕过（exit 0）。
tasks.register<JacocoReport>("jacocoTestReport") {
    group = "Verification"
    // 依赖全部单元测试任务，确保覆盖率执行数据已落盘
    dependsOn(tasks.withType<Test>())

    reports {
        xml.required.set(true)
        xml.outputLocation.set(
            layout.buildDirectory.file("reports/jacoco/jacocoTestReport/jacocoTestReport.xml")
        )
        html.required.set(true)
    }

    // 采集所有变体单元测试产生的 JaCoCo .exec 执行数据。
    // Gradle 9 隐式依赖校验会拒绝以整个 build/ 为根的文件树（会扫到无关 Task 产物），
    // 因此限定到覆盖率输出子目录。
    executionData.setFrom(
        fileTree(layout.buildDirectory.dir("outputs/unit_test_code_coverage")) {
            include("**/*.exec")
        }
    )

    // 源码目录（主源集 + 各 flavor 源集）
    sourceDirectories.setFrom(
        files(
            "src/main/java",
            "src/main/kotlin",
            "src/debug/java",
            "src/debug/kotlin",
            "src/dev/java",
            "src/dev/kotlin",
            "src/devDebug/java",
            "src/devDebug/kotlin"
        )
    )

    // 编译后的 class 文件：必须限定到单一变体（devDebug），否则多 flavor 同名类
    // 会让 JaCoCo 报 "Can't add different class with same name"。
    // AGP 9 下单元测试实际执行的是 ASM 变换后的 classes（与 exec 的 CRC64 匹配）；
    // 旧 tmp/kotlin-classes/devDebug 是 AGP 8 遗留目录，读到它会造成覆盖率 0%。
    val appClassDirs = listOf(
        layout.buildDirectory.dir("intermediates/classes/devDebug/transformDevDebugClassesWithAsm/dirs"),
        layout.buildDirectory.dir("intermediates/built_in_kotlinc/devDebug/compileDevDebugKotlin/classes"),
        layout.buildDirectory.dir("tmp/kotlin-classes/devDebug")
    )
    val appClassDirProvider = appClassDirs[0].map { _ ->
        appClassDirs.firstNotNullOfOrNull { provider ->
            val f = provider.get().asFile
            if (f.isDirectory && f.list()?.isNotEmpty() == true) f else null
        } ?: appClassDirs.last().get().asFile
    }
    classDirectories.setFrom(
        project.files(
            appClassDirProvider.map { root ->
                fileTree(root) { include("**/*.class") }
            }
        )
    )
}

// ===== AI 对抗：构建期基线计算函数 =====

/**
 * 计算 Release 签名证书 SHA-256（从 release keystore 读取）。
 * 读取 local.properties 中 RELEASE_STORE_FILE / RELEASE_STORE_PASSWORD /
 * RELEASE_KEY_ALIAS / RELEASE_KEY_PASSWORD 四要素。
 * CI 环境未配置时返回空字符串，所有校验自动跳过。
 */
fun fetchOfficialSignatureSha256(): String {
    val localProps = project.rootProject.file("local.properties")
    val props = Properties()
    if (localProps.exists()) {
        localProps.inputStream().use { props.load(it) }
    }
    val storeFile = (project.findProperty("RELEASE_STORE_FILE") as? String)
        ?: props.getProperty("RELEASE_STORE_FILE") ?: ""
    val storePass = (project.findProperty("RELEASE_STORE_PASSWORD") as? String)
        ?: props.getProperty("RELEASE_STORE_PASSWORD") ?: ""
    val keyAlias = (project.findProperty("RELEASE_KEY_ALIAS") as? String)
        ?: props.getProperty("RELEASE_KEY_ALIAS") ?: ""
    val keyPass = (project.findProperty("RELEASE_KEY_PASSWORD") as? String)
        ?: props.getProperty("RELEASE_KEY_PASSWORD") ?: ""
    if (storeFile.isEmpty() || !file(storeFile).exists()) return ""
    return try {
        val ks = KeyStore.getInstance("JKS")
        ks.load(file(storeFile).inputStream(), storePass.toCharArray())
        // keyPass is validated here to ensure signing config is complete
        require(keyPass.isNotEmpty()) { "RELEASE_KEY_PASSWORD must not be empty" }
        val cert = ks.getCertificate(keyAlias) ?: return ""
        val md = MessageDigest.getInstance("SHA-256")
        val hash = md.digest(cert.encoded)
        hash.joinToString("") { byte -> "%02x".format(byte) }
    } catch (_: Exception) {
        ""
    }
}

/** 计算 legal_notice_zh.txt 的 SHA-256 哈希（用于运行时校验资源完整性） */
fun computeLegalNoticeHash(): String {
    val legalFile = file("src/main/res/raw/legal_notice_zh.txt")
    if (!legalFile.exists()) return ""
    return try {
        val md = MessageDigest.getInstance("SHA-256")
        val hash = md.digest(legalFile.readBytes())
        hash.joinToString("") { byte -> "%02x".format(byte) }
    } catch (_: Exception) {
        ""
    }
}

// ===== DEX 完整性基线：构建期真正接线（此前 DEX_CRC_BASELINE 恒为 0，运行时校验被跳过）=====
//
// 为什么不放进 BuildConfig：BuildConfig 常量编译进 classes.dex，基线值一变 dex 字节就变，
// 而基线又要描述 dex —— 循环依赖，永远算不准。assets 不参与 dex 计算，所以能把基线写进
// 同一个 APK 且不改变被测量的 dex。
//
// 实测（2026-11-07，devDebug）：APK 里的 35 个 classes*.dex 全部来自三处中间产物 ——
//   build/intermediates/dex/<variant>/                       33 个
//   build/intermediates/global_synthetics_dex/<variant>/      1 个
//   build/intermediates/desugar_lib_dex/<variant>/            1 个
// 三处的和与 APK 内 zip 条目 CRC 之和逐位一致（69279869714）。任一处变化都会被
// verifyDexCrc 抓出来，所以这三条路径不是猜的，是被校验过的。

abstract class DexCrcBaselineTask : DefaultTask() {
    /** 该变体的 dex 中间产物目录（三处：dex / global_synthetics_dex / desugar_lib_dex）。 */
    @get:InputFiles
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val dexFiles: ConfigurableFileCollection

    /** 变体名，仅用于日志（配置缓存下不能在执行期读 project）。 */
    @get:Input
    abstract val variantLabel: Property<String>

    /** 输出到 assets 源集目录（内容即 dex_crc_baseline.txt）。 */
    @get:OutputDirectory
    abstract val outputDir: DirectoryProperty

    @TaskAction
    fun generate() {
        val crcs = dexFiles.files
            .filter { it.isFile && it.name.endsWith(".dex") }
            .sortedBy { it.absolutePath }
            .map { f ->
                val crc = CRC32()
                f.inputStream().use { crc.update(it.readBytes()) }
                crc.value
            }
        val out = outputDir.get().asFile
        out.mkdirs()
        val asset = File(out, "dex_crc_baseline.txt")
        asset.writeText(
            buildString {
                appendLine("# DraftPeek 构建期生成的 DEX CRC32 基线，请勿手工编辑。")
                appendLine("# 与 APK 内 classes*.dex 全部 zip 条目 CRC 之和逐位一致。")
                appendLine("sum=${crcs.sum()}")
                appendLine("entries=${crcs.size}")
            }
        )
        logger.lifecycle(
            "[dex-baseline] ${variantLabel.get()}: ${crcs.size} 个 dex，sum=${crcs.sum()} -> ${asset.path}"
        )
    }
}

androidComponents {
    onVariants { variant ->
        val cap = variant.name.replaceFirstChar { it.uppercase() }
        val taskName = "generate${cap}DexCrcBaseline"
        val dexTrees = listOf(
            "intermediates/dex/${variant.name}",
            "intermediates/global_synthetics_dex/${variant.name}",
            "intermediates/desugar_lib_dex/${variant.name}"
        )
        val genTask = tasks.register<DexCrcBaselineTask>(taskName) {
            dexTrees.forEach { rel ->
                dexFiles.from(fileTree(layout.buildDirectory.dir(rel).get().asFile) { include("**/*.dex") })
            }
            variantLabel.set(variant.name)
            outputDir.set(layout.buildDirectory.dir("generated/dexCrcBaseline/${variant.name}/assets"))
            // 必须先有 dex 才有基线；只依赖本变体的 dex 相关任务，避免跨变体串台。
            dependsOn(
                tasks.matching { t ->
                    t.name != taskName &&
                        t.name.contains(cap) &&
                        (t.name.contains("Dex") || t.name.contains("GlobalSynthetics"))
                }
            )
        }
        variant.sources.assets?.addGeneratedSourceDirectory(genTask, DexCrcBaselineTask::outputDir)
    }
}

/**
 * 校验构建出的 APK：assets 里写的基线 == APK 内 classes*.dex 的 CRC 之和。
 * 用法：`./gradlew :app:verifyDexCrc`（依赖 assembleDebug）。
 */
tasks.register("verifyDexCrc") {
    group = "verification"
    description = "校验 APK 内 classes*.dex 的 CRC 之和与 assets/dex_crc_baseline.txt 一致"
    dependsOn("assembleDebug")
    val apkRoot = layout.buildDirectory.dir("outputs/apk").get().asFile
    doLast {
        val dexEntry = Regex("""classes(\d*)\.dex""")
        var checked = 0
        var failures = 0
        apkRoot.walkTopDown().filter { it.isFile && it.extension == "apk" }.forEach { apk ->
            ZipFile(apk).use { zip ->
                val crcs = zip.entries().asSequence()
                    .filter { dexEntry.matches(it.name) }
                    .map { it.crc }
                    .toList()
                val baselineText = zip.getEntry("assets/dex_crc_baseline.txt")?.let { e ->
                    zip.getInputStream(e).bufferedReader().readText()
                }
                val declaredSum = baselineText?.lineSequence()
                    ?.firstOrNull { it.startsWith("sum=") }?.removePrefix("sum=")?.toLongOrNull()
                val declaredCount = baselineText?.lineSequence()
                    ?.firstOrNull { it.startsWith("entries=") }?.removePrefix("entries=")?.toIntOrNull()
                checked++
                val actualSum = crcs.sum()
                when {
                    declaredSum == null -> {
                        failures++
                        logger.error("[verifyDexCrc] ${apk.name}: assets/dex_crc_baseline.txt 缺失或无法解析")
                    }
                    declaredSum != actualSum || declaredCount != crcs.size -> {
                        failures++
                        logger.error(
                            "[verifyDexCrc] ${apk.name}: 基线 $declaredSum/$declaredCount 条 " +
                                "!= APK 实际 $actualSum/${crcs.size} 条"
                        )
                    }
                    else -> logger.lifecycle(
                        "[verifyDexCrc] ${apk.name}: OK sum=$actualSum entries=${crcs.size}"
                    )
                }
            }
        }
        require(checked > 0) { "verifyDexCrc 没找到任何 APK，先跑 assembleDebug" }
        require(failures == 0) { "verifyDexCrc: $failures/$checked 个 APK 的 DEX 基线与实际不符" }
    }
}
