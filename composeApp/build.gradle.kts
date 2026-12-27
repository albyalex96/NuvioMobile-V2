import org.gradle.api.DefaultTask
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.Property
import org.gradle.api.provider.Provider
import org.gradle.jvm.toolchain.JavaLanguageVersion
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputDirectory
import org.gradle.api.tasks.InputFile
import org.gradle.api.tasks.Internal
import org.gradle.api.tasks.Optional
import org.gradle.api.tasks.OutputDirectory
import org.gradle.api.tasks.OutputFile
import org.gradle.api.tasks.TaskAction
import org.gradle.process.CommandLineArgumentProvider
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.ExperimentalWasmDsl
import org.jetbrains.kotlin.gradle.plugin.mpp.TestExecutable
import org.jetbrains.kotlin.gradle.targets.native.tasks.KotlinNativeSimulatorTest
import org.jetbrains.kotlin.gradle.tasks.KotlinCompilationTask
import java.net.URI
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import java.util.Properties
import java.util.UUID

/** See the packageNuvioMsi registration: Windows installer with Nuvio images, Italian/English by system language. */
abstract class NuvioMsiTask : DefaultTask() {
    @get:InputDirectory
    abstract val appImage: DirectoryProperty

    @get:InputDirectory
    abstract val installerDir: DirectoryProperty

    @get:Internal
    abstract val wixDir: DirectoryProperty

    @get:InputFile
    abstract val iconFile: RegularFileProperty

    @get:Input
    abstract val appVersion: Property<String>

    /** JDK 21 used for jpackage, found through the Gradle toolchains (whatever JDK Gradle itself runs on). */
    @get:Internal
    abstract val jdkHome: Property<String>

    @get:OutputDirectory
    abstract val outputDir: DirectoryProperty

    @TaskAction
    fun build() {
        val jpackageFile = File(jdkHome.get(), "bin/jpackage.exe")
        check(jpackageFile.isFile) { "jpackage not found in the JDK 21 toolchain: ${jpackageFile.absolutePath}" }
        logger.lifecycle("packageNuvioMsi: jpackage from ${jdkHome.get()}")
        val jpackage = jpackageFile.absolutePath
        val installer = installerDir.get().asFile
        val wix = wixDir.get().asFile
        val output = outputDir.get().asFile.apply { deleteRecursively(); mkdirs() }
        val work = File(temporaryDir, "work").apply { deleteRecursively(); mkdirs() }

        // One ProductCode for both languages (the Italian transform must not change it), new at every build.
        val productCode = UUID.randomUUID().toString().uppercase()
        val msiByLanguage = listOf("en" to 1033, "it" to 1040).associate { (language, lcid) ->
            val resources = File(work, "$language/resources").apply { mkdirs() }
            val dest = File(work, "$language/out")
            installer.resolve("main.wxs").copyTo(resources.resolve("main.wxs"))
            // Always saved as jpackage's own MsiInstallerStrings_en.wxl so it replaces the default texts: with an
            // extra file light.exe would see the jpackage strings twice and fail (LGHT0100).
            installer.resolve("MsiInstallerStrings_$language.wxl")
                .copyTo(resources.resolve("MsiInstallerStrings_en.wxl"))
            resources.resolve("overrides.wxi").writeText(
                """
                <?xml version="1.0" encoding="utf-8"?>
                <Include>
                  <?define JpProductLanguage=$lcid ?>
                  <?define NuvioProductCode="{$productCode}" ?>
                  <?define NuvioBannerBmp="${installer.resolve("banner.bmp").absolutePath}" ?>
                  <?define NuvioDialogBmp="${installer.resolve("dialog.bmp").absolutePath}" ?>
                </Include>
                """.trimIndent(),
            )
            run(
                wix,
                jpackage,
                "--type", "msi",
                "--app-image", appImage.get().asFile.absolutePath,
                "--resource-dir", resources.absolutePath,
                "--dest", dest.absolutePath,
                "--name", "Nuvio",
                "--app-version", appVersion.get(),
                "--vendor", "Nuvio Enhanced",
                "--description", "Nuvio Enhanced media center",
                "--icon", iconFile.get().asFile.absolutePath,
                "--win-upgrade-uuid", "8f0d6c1e-6a52-4c39-9a57-3c0e2b6d7f41",
                "--win-dir-chooser",
                "--win-per-user-install",
                "--win-shortcut",
                "--win-menu",
            )
            language to dest.listFiles { file -> file.extension == "msi" }!!.single()
        }
        val base = msiByLanguage.getValue("en")
        run(
            wix,
            "powershell", "-NoProfile", "-ExecutionPolicy", "Bypass",
            "-File", installer.resolve("merge-languages.ps1").absolutePath,
            "-BaseMsi", base.absolutePath,
            "-ItalianMsi", msiByLanguage.getValue("it").absolutePath,
            "-WixDir", wix.absolutePath,
            "-OutputMsi", File(output, base.name).absolutePath,
        )
    }

    private fun run(wix: File, vararg command: String) {
        val process = ProcessBuilder(*command).inheritIO().apply {
            environment()["PATH"] = wix.absolutePath + File.pathSeparator + System.getenv("PATH")
        }.start()
        check(process.waitFor() == 0) { "${command.first()} failed with exit code ${process.exitValue()}" }
    }
}

abstract class GenerateRuntimeConfigsTask : DefaultTask() {
    @get:OutputDirectory
    abstract val outputDir: DirectoryProperty

    @get:Optional
    @get:InputFile
    abstract val localPropertiesFile: RegularFileProperty

    @get:Input
    abstract val appVersionName: Property<String>

    @get:Input
    abstract val appVersionCode: Property<Int>

    @get:Input
    abstract val supabaseUrl: Property<String>

    @get:Input
    abstract val supabaseAnonKey: Property<String>

    @get:Input
    abstract val supabaseFallbackUrl: Property<String>

    @get:Input
    abstract val sentryDsn: Property<String>

    @get:Input
    abstract val sentryEnvironment: Property<String>

    @get:Input
    abstract val tmdbApiKey: Property<String>

    @TaskAction
    fun generate() {
        val props = Properties()
        localPropertiesFile.asFile.orNull?.takeIf { it.exists() }?.inputStream()?.use { props.load(it) }

        val outDir = outputDir.get().asFile
        outDir.resolve("com/nuvio/app/core/network").apply {
            mkdirs()
            resolve("SupabaseConfig.kt").writeText(
                """
                |package com.nuvio.app.core.network
                |
                |object SupabaseConfig {
                |    const val URL = "${supabaseUrl.get()}"
                |    const val ANON_KEY = "${supabaseAnonKey.get()}"
                |    const val FALLBACK_URL = "${supabaseFallbackUrl.get()}"
                |}
                """.trimMargin()
            )
        }

        outDir.resolve("com/nuvio/app/core/diagnostics").apply {
            mkdirs()
            resolve("SentryConfig.kt").writeText(
                """
                |package com.nuvio.app.core.diagnostics
                |
                |object SentryConfig {
                |    const val DSN = "${sentryDsn.get()}"
                |    const val ENVIRONMENT = "${sentryEnvironment.get()}"
                |}
                """.trimMargin()
            )
        }

        outDir.resolve("com/nuvio/app/features/tmdb").apply {
            mkdirs()
            resolve("TmdbConfig.kt").writeText(
                """
                |package com.nuvio.app.features.tmdb
                |
                |object TmdbConfig {
                |    const val API_KEY = "${tmdbApiKey.get()}"
                |}
                """.trimMargin()
            )
        }

        outDir.resolve("com/nuvio/app/features/trakt").apply {
            mkdirs()
            resolve("TraktConfig.kt").writeText(
                """
                |package com.nuvio.app.features.trakt
                |
                |object TraktConfig {
                |    const val CLIENT_ID = "${props.getProperty("TRAKT_CLIENT_ID", "")}" 
                |    const val CLIENT_SECRET = "${props.getProperty("TRAKT_CLIENT_SECRET", "")}" 
                |    const val REDIRECT_URI = "${props.getProperty("TRAKT_REDIRECT_URI", "nuvio://auth/trakt")}" 
                |}
                """.trimMargin()
            )
        }

        outDir.resolve("com/nuvio/app/features/simkl").apply {
            mkdirs()
            resolve("SimklConfig.kt").writeText(
                """
                |package com.nuvio.app.features.simkl
                |
                |object SimklConfig {
                |    const val CLIENT_ID = "${props.getProperty("SIMKL_CLIENT_ID", "")}"
                |    const val REDIRECT_URI = "${props.getProperty("SIMKL_REDIRECT_URI", "nuvio://auth/simkl")}"
                |    const val APP_NAME = "${props.getProperty("SIMKL_APP_NAME", "nuvio")}"
                |}
                """.trimMargin()
            )
        }

        outDir.resolve("com/nuvio/app/features/mal").apply {
            mkdirs()
            resolve("MalConfig.kt").writeText(
                """
                |package com.nuvio.app.features.mal
                |
                |object MalConfig {
                |    const val CLIENT_ID = "${props.getProperty("MAL_CLIENT_ID", "")}"
                |    const val CLIENT_SECRET = "${props.getProperty("MAL_CLIENT_SECRET", "")}"
                |    const val REDIRECT_URI = "${props.getProperty("MAL_REDIRECT_URI", "nuvio://auth/mal")}"
                |}
                """.trimMargin()
            )
        }

        outDir.resolve("com/nuvio/app/features/anilist").apply {
            mkdirs()
            resolve("AniListConfig.kt").writeText(
                """
                |package com.nuvio.app.features.anilist
                |
                |object AniListConfig {
                |    const val CLIENT_ID = "${props.getProperty("ANILIST_CLIENT_ID", "")}"
                |    const val REDIRECT_URI = "${props.getProperty("ANILIST_REDIRECT_URI", "nuvio://auth/anilist")}"
                |}
                """.trimMargin()
            )
        }

        outDir.resolve("com/nuvio/app/features/wetrakr").apply {
            mkdirs()
            resolve("WeTrakrConfig.kt").writeText(
                """
                |package com.nuvio.app.features.wetrakr
                |
                |object WeTrakrConfig {
                |    const val CLIENT_ID = "${props.getProperty("WETRAKR_CLIENT_ID", "").trim()}"
                |}
                """.trimMargin()
            )
        }

        outDir.resolve("com/nuvio/app/features/telegram").apply {
            mkdirs()
            val telegramApiId = props.getProperty("TELEGRAM_API_ID", "").trim().toIntOrNull() ?: 0
            val telegramApiHash = props.getProperty("TELEGRAM_API_HASH", "").trim()
            resolve("TelegramConfig.kt").writeText(
                """
                |package com.nuvio.app.features.telegram
                |
                |object TelegramConfig {
                |    const val API_ID = $telegramApiId
                |    const val API_HASH = "$telegramApiHash"
                |    val isConfigured: Boolean get() = API_ID != 0 && API_HASH.isNotBlank()
                |}
                """.trimMargin()
            )
        }

        outDir.resolve("com/nuvio/app/features/mdblist").apply {
            mkdirs()
            resolve("MdbListConfig.kt").writeText(
                """
                |package com.nuvio.app.features.mdblist
                |
                |object MdbListConfig {
                |    const val CLIENT_ID = "${props.getProperty("MDBLIST_CLIENT_ID", "")}"
                |}
                """.trimMargin()
            )
        }

        outDir.resolve("com/nuvio/app/features/player/skip").apply {
            mkdirs()
            resolve("IntroDbConfig.kt").writeText(
                """
                |package com.nuvio.app.features.player.skip
                |
                |object IntroDbConfig {
                |    const val URL = "${props.getProperty("INTRODB_API_URL", "")}" 
                |}
                """.trimMargin()
            )
        }

        outDir.resolve("com/nuvio/app/features/details").apply {
            mkdirs()
            resolve("ImdbEpisodeRatingsConfig.kt").writeText(
                """
                |package com.nuvio.app.features.details
                |
                |object ImdbEpisodeRatingsConfig {
                |    const val IMDB_RATINGS_API_BASE_URL = "${props.getProperty("IMDB_RATINGS_API_BASE_URL", "")}" 
                |    const val IMDB_TAPFRAME_API_BASE_URL = "${props.getProperty("IMDB_TAPFRAME_API_BASE_URL", "")}" 
                |}
                """.trimMargin()
            )
        }

        outDir.resolve("com/nuvio/app/features/discord").apply {
            mkdirs()
            resolve("DiscordRpcBuildConfig.kt").writeText(
                """
                |package com.nuvio.app.features.discord
                |
                |internal object DiscordRpcBuildConfig {
                |    const val IMAGE_PROXY_URL = "${props.getProperty("DISCORD_IMAGE_PROXY_URL", "")}"
                |}
                """.trimMargin()
            )
        }

        outDir.resolve("com/nuvio/app/features/debrid").apply {
            mkdirs()
            resolve("PremiumizeConfig.kt").writeText(
                """
                |package com.nuvio.app.features.debrid
                |
                |object PremiumizeConfig {
                |    const val CLIENT_ID = "${props.getProperty("PREMIUMIZE_CLIENT_ID", "")}"
                |}
                """.trimMargin()
            )
        }

        outDir.resolve("com/nuvio/app/core/build").apply {
            mkdirs()
            resolve("AppVersionConfig.kt").writeText(
                """
                |package com.nuvio.app.core.build
                |
                |object AppVersionConfig {
                |    const val VERSION_NAME = "${appVersionName.get()}"
                |    const val VERSION_CODE = ${appVersionCode.get()}
                |}
                """.trimMargin()
            )
        }

        outDir.resolve("com/nuvio/app/features/settings").apply {
            mkdirs()
            resolve("CommunityConfig.kt").writeText(
                """
                |package com.nuvio.app.features.settings
                |
                |object CommunityConfig {
                |    const val CONTRIBUTIONS_URL = "https://api.github.com/repos/albyalex96/NuvioMobile-V2/contributors?per_page=100" 
                |    const val SUPPORTERS_WALL_URL = "${props.getProperty("SUPPORTERS_WALL_URL", "https://nuvio.tv/api/supporters/wall")}"
                |    const val DONATIONS_BASE_URL = "${props.getProperty("DONATIONS_BASE_URL", "")}" 
                |    const val DONATIONS_DONATE_URL = "${props.getProperty("DONATIONS_DONATE_URL", "")}" 
                |}
                """.trimMargin()
            )
        }
    }
}

plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.androidKotlinMultiplatformLibrary)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
    alias(libs.plugins.kotlinxSerialization)
}

val supabaseProps = Properties().apply {
    val propsFile = rootProject.file("local.properties")
    if (propsFile.exists()) propsFile.inputStream().use { load(it) }
}
val releaseAppVersionName = providers.gradleProperty("nuvio.app.versionName").orNull
    ?: rootProject.extra["nuvio.app.versionName"] as String
val releaseAppVersionCode = rootProject.extra["nuvio.app.versionCode"] as Int
val iosDistribution = (
    providers.gradleProperty("nuvio.ios.distribution").orNull
        ?: System.getenv("NUVIO_IOS_DISTRIBUTION")
        ?: supabaseProps.getProperty("NUVIO_IOS_DISTRIBUTION")
        ?: "appstore"
    ).trim().lowercase()
require(iosDistribution == "appstore" || iosDistribution == "full") {
    "NUVIO_IOS_DISTRIBUTION must be 'appstore' or 'full'."
}
val iosDistributionSourceDir = if (iosDistribution == "full") {
    "src/iosFull/kotlin"
} else {
    "src/iosAppStore/kotlin"
}
val iosFrameworkBundleId = "com.nuvio.media"
val nuvioEngineAppleFramework = rootProject.file("../nuvio-engine/platform/apple/NuvioEngine.xcframework")
val fullCommonSourceDir = project.file("src/fullCommonMain/kotlin")
val desktopBootstrapDir = layout.buildDirectory.dir("generated/desktopBootstrap/kotlin")
val generatedRuntimeConfigDir = layout.buildDirectory.dir("generated/runtime-config/kotlin")
val requestedGradleTasks = gradle.startParameter.taskNames.map { taskName ->
    taskName.substringAfterLast(':').lowercase()
}
val requestedAndroidDistributions = requestedGradleTasks.mapNotNull { taskName ->
    when {
        "playstore" in taskName -> "playstore"
        "full" in taskName -> "full"
        else -> null
    }
}.toSet()
require(requestedAndroidDistributions.size <= 1) {
    "Build Android full and playstore distributions separately, or set -Pnuvio.android.distribution=full|playstore."
}
val configuredAndroidDistribution = providers.gradleProperty("nuvio.android.distribution").orNull
    ?: supabaseProps.getProperty("NUVIO_ANDROID_DISTRIBUTION")
val isAmbiguousAndroidPackageTask = requestedGradleTasks.any { taskName ->
    taskName == "build" ||
        taskName.startsWith("assemble") ||
        taskName.startsWith("bundle")
} && requestedAndroidDistributions.isEmpty()
require(configuredAndroidDistribution != null || !isAmbiguousAndroidPackageTask) {
    "Set -Pnuvio.android.distribution=full|playstore for aggregate Android assemble/bundle tasks."
}
val androidDistribution = (
    configuredAndroidDistribution
        ?: requestedAndroidDistributions.singleOrNull()
        ?: "playstore"
    ).trim().lowercase()
require(androidDistribution == "playstore" || androidDistribution == "full") {
    "nuvio.android.distribution must be 'playstore' or 'full'."
}
val androidDistributionSourceDir = if (androidDistribution == "full") {
    "src/androidFull/kotlin"
} else {
    "src/androidPlaystore/kotlin"
}
val runtimeLocalProperties = Properties().apply {
    val file = rootProject.file("local.properties")
    if (file.exists()) {
        file.inputStream().use(::load)
    }
}

fun runtimeConfigValue(key: String, fallback: String = ""): String =
    runtimeLocalProperties.getProperty(key)?.trim()?.takeIf { it.isNotBlank() }
        ?: providers.environmentVariable(key).orNull?.trim()?.takeIf { it.isNotBlank() }
        ?: fallback

fun runtimeConfigBoolean(key: String, default: Boolean): Boolean =
    when (runtimeConfigValue(key).lowercase()) {
        "1", "true", "yes", "y", "on" -> true
        "0", "false", "no", "n", "off" -> false
        else -> default
    }

val generateRuntimeConfigs = tasks.register<GenerateRuntimeConfigsTask>("generateRuntimeConfigs") {
    outputDir.set(generatedRuntimeConfigDir)
    localPropertiesFile.set(rootProject.layout.projectDirectory.file("local.properties"))
    appVersionName.set(releaseAppVersionName)
    appVersionCode.set(releaseAppVersionCode)
    supabaseUrl.set(runtimeConfigValue("NUVIO_SUPABASE_URL"))
    supabaseAnonKey.set(runtimeConfigValue("NUVIO_SUPABASE_ANON_KEY"))
    supabaseFallbackUrl.set(runtimeConfigValue("NUVIO_SUPABASE_FALLBACK_URL"))
    sentryDsn.set(runtimeConfigValue("SENTRY_DSN"))
    tmdbApiKey.set(runtimeConfigValue("TMDB_API_KEY"))
    sentryEnvironment.set(
        when {
            requestedGradleTasks.any { "benchmark" in it } -> "benchmark"
            requestedGradleTasks.any { "debug" in it } -> "debug"
            else -> "production"
        }
    )
}

tasks.withType<KotlinCompilationTask<*>>().configureEach {
    dependsOn(generateRuntimeConfigs)
}

// Immutable model classes compared by value (see compose_stability_config.conf).
composeCompiler {
    stabilityConfigurationFiles.add(rootProject.layout.projectDirectory.file("compose_stability_config.conf"))
}

abstract class DownloadAudioSyncRuntimeTask : DefaultTask() {
    @get:Input
    abstract val version: Property<String>

    @get:Input
    abstract val sha256: Property<String>

    @get:OutputFile
    abstract val outputFile: RegularFileProperty

    @TaskAction
    fun download() {
        val aar = outputFile.get().asFile
        aar.parentFile.mkdirs()
        val partial = File(aar.path + ".part")
        val url = URI("https://github.com/k2-fsa/sherpa-onnx/releases/download/v${version.get()}/sherpa-onnx-${version.get()}.aar")
        try {
            url.toURL().openConnection().apply {
                connectTimeout = 30_000
                readTimeout = 60_000
            }.getInputStream().use { input -> partial.outputStream().use { input.copyTo(it) } }
            val digest = MessageDigest.getInstance("SHA-256")
                .digest(partial.readBytes()).joinToString("") { "%02x".format(it) }
            check(digest == sha256.get()) { "Checksum mismatch for $url" }
            Files.move(partial.toPath(), aar.toPath(), StandardCopyOption.REPLACE_EXISTING)
        } finally {
            partial.delete()
        }
    }
}

// Same pinned speech runtime as NuvioTV. Download only during a build, never at
// configuration time, and verify the upstream release before adding it to the classpath.
val sherpaOnnxVersion = "1.13.8"
val sherpaOnnxSha256 = "633c24321e06b1fe79feafa03ea16cbc0f8a286641e2da3559bac91bdb13bd96"
val sherpaOnnxAar = layout.buildDirectory.file("audio-sync/sherpa-onnx-$sherpaOnnxVersion.aar")
val downloadAudioSyncRuntime = tasks.register<DownloadAudioSyncRuntimeTask>("downloadAudioSyncRuntime") {
    version.set(sherpaOnnxVersion)
    sha256.set(sherpaOnnxSha256)
    outputFile.set(sherpaOnnxAar)
}

kotlin {
    android {
        namespace = "com.nuvio.app"
        compileSdk {
            version = release(libs.versions.android.compileSdk.get().toInt()) {
                minorApiLevel = libs.versions.android.compileSdkMinor.get().toInt()
            }
        }
        minSdk = libs.versions.android.minSdk.get().toInt()
        androidResources.enable = true
        withHostTest { isIncludeAndroidResources = true }

        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_11)
        }
    }
    
    jvm("desktop") {
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_17)
        }
    }

    // Web version (browser, single page): published on GitHub Pages.
    @OptIn(ExperimentalWasmDsl::class)
    wasmJs {
        outputModuleName.set("nuvio")
        browser {
            commonWebpackConfig {
                outputFileName = "nuvio.js"
            }
        }
        binaries.executable()
    }

    val iosTargets = listOf(
        iosArm64(),
        iosSimulatorArm64()
    )

    iosTargets.forEach { iosTarget ->
        val nuvioEngineSlice = if (iosTarget.name == "iosArm64") {
            "ios-arm64"
        } else {
            "ios-arm64_x86_64-simulator"
        }
        val nuvioEngineSliceDirectory = nuvioEngineAppleFramework.resolve(nuvioEngineSlice)
        iosTarget.compilations.getByName("main") {
            cinterops {
                create("commoncrypto") {
                    defFile(project.file("src/nativeInterop/cinterop/commoncrypto.def"))
                    compilerOpts("-I${project.projectDir}/src/nativeInterop/cinterop")
                }
                create("appicon") {
                    defFile(project.file("src/nativeInterop/cinterop/appicon.def"))
                    compilerOpts("-I${project.projectDir}/src/nativeInterop/cinterop")
                }
                if (iosDistribution == "full") {
                    check(nuvioEngineSliceDirectory.resolve("libCNuvioEngine.a").isFile) {
                        "Build the local Nuvio Engine Apple XCFramework before compiling iOS Full."
                    }
                    create("nuvioengine") {
                        defFile(project.file("src/nativeInterop/cinterop/nuvioengine.def"))
                        compilerOpts("-I${nuvioEngineSliceDirectory.resolve("Headers").absolutePath}")
                        extraOpts("-libraryPath", nuvioEngineSliceDirectory.absolutePath)
                    }
                }
                configureEach {
                    extraOpts("-Xccall-mode", "direct")
                }
            }

            if (iosDistribution == "full") {
                defaultSourceSet.kotlin.srcDir(fullCommonSourceDir)
            }
            defaultSourceSet.kotlin.srcDir(project.file(iosDistributionSourceDir))
            defaultSourceSet.dependencies {
                implementation(libs.ktor.client.darwin)
                if (iosDistribution == "full") {
                    implementation(libs.quickjs.kt)
                    implementation(libs.ksoup)
                }
            }
        }

        iosTarget.binaries.framework {
            baseName = "ComposeApp"
            isStatic = true
            freeCompilerArgs += listOf("-Xbinary=bundleId=$iosFrameworkBundleId")
            if (iosDistribution == "full") {
                linkerOpts(
                    "-lc++",
                    "-framework", "Security",
                    "-framework", "SystemConfiguration",
                    "-framework", "CoreFoundation",
                )
            }
        }

        if (iosTarget.name == "iosSimulatorArm64") {
            val testEntitlements = project.file("src/iosTest/resources/keychain-test.entitlements")
            iosTarget.binaries.withType<TestExecutable>().configureEach {
                linkerOpts("-sectcreate", "__TEXT", "__entitlements", testEntitlements.absolutePath)
                linkTaskProvider.configure { inputs.file(testEntitlements) }
            }
        }
    }
    
    sourceSets {
        val commonMain by getting {
            kotlin.srcDir(generatedRuntimeConfigDir)
        }
        androidMain {
            kotlin.srcDir(project.file(androidDistributionSourceDir))
            if (androidDistribution == "full") {
                kotlin.srcDir(fullCommonSourceDir)
            }

            dependencies {
                implementation(files(sherpaOnnxAar).builtBy(downloadAudioSyncRuntime))
                implementation(libs.compose.uiToolingPreview)
                implementation(libs.androidx.appcompat)
                implementation(libs.androidx.activity.compose)
                implementation(libs.androidx.core.splashscreen)
                implementation(libs.androidx.work.runtime)
                implementation(libs.coil.gif)
                implementation("androidx.recyclerview:recyclerview:1.4.0")
                implementation("com.squareup.okhttp3:okhttp:4.12.0")
                // DNS over HTTPS (Settings → Advanced → Network); same version as the resolved OkHttp.
                implementation("com.squareup.okhttp3:okhttp-dnsoverhttps:5.3.2")
                // Bounded-time matching for the user-written rules of Usenet sorting profiles.
                implementation("com.google.re2j:re2j:1.8")
                implementation("com.google.code.gson:gson:2.11.0")
                // libass - atlas-based subtitle rendering (from NuvioMedia/nuvio-libass)
                implementation(files("libs/nuvio-libass-release.aar"))
                implementation(libs.ktor.client.okhttp)
                implementation(libs.sentry.android)
                implementation(libs.androidx.media3.exoplayer.hls)
                implementation(libs.androidx.media3.exoplayer.dash)
                implementation(libs.androidx.media3.exoplayer.smoothstreaming)
                implementation(libs.androidx.media3.exoplayer.rtsp)
                implementation(libs.androidx.media3.datasource)
                implementation(libs.androidx.media3.datasource.okhttp)
                implementation(libs.androidx.media3.decoder)
                implementation(libs.androidx.media3.session)
                implementation(libs.androidx.media3.common)
                implementation(libs.androidx.media3.container)
                implementation(libs.androidx.media3.extractor)
                implementation(libs.androidx.media3.muxer)
                implementation("com.google.guava:guava:33.3.1-android")
                implementation("androidx.media3:media3-database:1.8.0")
                implementation("androidx.annotation:annotation-experimental:1.3.1")
                implementation(libs.mpv.android.lib)
                implementation(project(":seekThumbNative"))
                implementation(libs.androidx.mediarouter)
                implementation(libs.play.services.cast.framework)
                implementation(fileTree(mapOf("dir" to "libs", "include" to listOf("lib-*.aar"))))
                if (androidDistribution == "full") {
                    implementation(files("libs/quickjs-kt-android-1.0.5-nuvio.aar"))
                    implementation(libs.ksoup)
                    // CloudStream .cs3 runtime: API surface plus the libraries dynamically loaded providers link against.
                    implementation(files("libs/cloudstream-runtime-api-4.8.0-3496e5f.aar"))
                    implementation("androidx.annotation:annotation:1.10.0")
                    implementation(libs.jackson.databind)
                    implementation(libs.jackson.module.kotlin)
                    implementation(libs.nicehttp)
                    implementation(libs.conscrypt.android)
                    implementation("com.uwetrottmann.tmdb2:tmdb-java:2.13.0")
                    // Telegram (TDLib): Java bindings; the native libtdjni.so lives in src/full/jniLibs (arm64-v8a, armeabi-v7a).
                    implementation(files("libs/tdlib.jar"))
                    // Local HTTP proxy that serves Telegram files to the player with range requests.
                    implementation(libs.ktor.server.core)
                    implementation(libs.ktor.server.cio)
                    // TV remote: QR scanner used to pair the phone with Nuvio on Android TV.
                    implementation("com.journeyapps:zxing-android-embedded:4.3.0")
                }
            }
        }
        val androidHostTest by getting {
            dependencies {
                implementation("org.robolectric:robolectric:4.16")
                implementation("androidx.compose.ui:ui-test-junit4:${libs.versions.composeMultiplatform.get()}")
                implementation("androidx.compose.ui:ui-test-manifest:${libs.versions.composeMultiplatform.get()}")
                implementation("androidx.work:work-testing:${libs.versions.androidx.work.get()}")
                implementation("com.squareup.okhttp3:mockwebserver:5.3.2")
                implementation("io.mockk:mockk:1.13.12")
            }
            if (androidDistribution == "full") {
                kotlin.srcDir(project.file("src/androidFullHostTest/kotlin"))
            }
        }
        commonMain.dependencies {
            implementation("io.coil-kt.coil3:coil-compose:${libs.versions.coil.get()}") {
                exclude(group = "org.jetbrains.skiko", module = "skiko")
            }
            implementation("io.coil-kt.coil3:coil-network-ktor3:${libs.versions.coil.get()}") {
                exclude(group = "org.jetbrains.skiko", module = "skiko")
            }
            implementation("io.coil-kt.coil3:coil-network-cache-control:${libs.versions.coil.get()}") {
                exclude(group = "org.jetbrains.skiko", module = "skiko")
            }
            implementation("io.coil-kt.coil3:coil-svg:${libs.versions.coil.get()}") {
                exclude(group = "org.jetbrains.skiko", module = "skiko")
            }
            implementation("dev.chrisbanes.haze:haze:1.7.2")
            implementation("io.github.kyant0:backdrop:2.0.1")
            implementation(libs.compose.runtime)
            implementation(libs.compose.foundation)
            implementation(libs.compose.material3)
            implementation(libs.compose.materialRipple)
            implementation(compose.materialIconsExtended)
            implementation(libs.compose.ui)
            implementation(libs.compose.components.resources)
            implementation(libs.compose.uiToolingPreview)
            implementation(libs.androidx.lifecycle.viewmodelCompose)
            implementation(libs.androidx.lifecycle.runtimeCompose)
            implementation(libs.androidx.savedstate)
            implementation(libs.androidx.savedstate.compose)
            implementation(libs.kotlinx.coroutines.core)
            implementation(libs.kotlinx.serialization.json)
            implementation(libs.kotlinx.atomicfu)
            implementation(libs.kmpalette.core)
            implementation(libs.androidx.navigation3.ui)
            implementation(libs.kermit)
            implementation(libs.supabase.postgrest)
            implementation(libs.supabase.auth)
            implementation(libs.supabase.functions)
            implementation(libs.supabase.storage)
            implementation(libs.supabase.realtime)
            implementation(libs.reorderable)
        }
        val desktopMain by getting {
            // Full flavour shared code: JS scraper plugins (QuickJS) and the in-app trailer resolver.
            kotlin.srcDir(fullCommonSourceDir)
            kotlin.srcDir(desktopBootstrapDir)
            dependencies {
                implementation(libs.quickjs.kt)
                // Nuvio Engine (P2P) JVM bindings; the native nuvio_engine.dll is in desktopNative/windows.
                implementation(files("libs/nuvio-engine-jvm-0.1.6.jar"))
                // FFmpeg (LGPL build) for the HLS download remux; Windows natives only for now.
                implementation("org.bytedeco:javacpp:1.5.11")
                implementation("org.bytedeco:javacpp:1.5.11:windows-x86_64")
                implementation("org.bytedeco:ffmpeg:7.1-1.5.11")
                implementation("org.bytedeco:ffmpeg:7.1-1.5.11:windows-x86_64")
                implementation(compose.desktop.currentOs)
                implementation("org.jetbrains.kotlinx:kotlinx-coroutines-swing:${libs.versions.kotlinx.coroutines.get()}")
                implementation(libs.ktor.client.okhttp)
                implementation("com.squareup.okhttp3:okhttp-dnsoverhttps:5.3.2")
                implementation("net.java.dev.jna:jna:5.17.0")
                implementation("net.java.dev.jna:jna-platform:5.17.0")
                // mDNS discovery of Chromecast receivers (Apache 2.0).
                implementation("org.jmdns:jmdns:3.5.9")
                implementation(libs.ksoup)
                implementation(libs.ktor.server.core)
                implementation(libs.ktor.server.cio)
            }
        }
        wasmJsMain.dependencies {
            implementation("io.ktor:ktor-client-js:${libs.versions.ktor.get()}")
            implementation("org.jetbrains.kotlinx:kotlinx-browser:0.5.0")
        }
        commonTest.dependencies {
            implementation(libs.kotlin.test)
            implementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:${libs.versions.kotlinx.coroutines.get()}")
            implementation("io.ktor:ktor-client-mock:${libs.versions.ktor.get()}")
        }
    }
}

val bootIosTestSimulator by tasks.registering(Exec::class) {
    val device = tasks.named<KotlinNativeSimulatorTest>("iosSimulatorArm64Test").flatMap { it.device }
    commandLine("xcrun", "simctl", "boot")
    argumentProviders.add(CommandLineArgumentProvider { listOf(device.get()) })
    isIgnoreExitValue = true
}

tasks.withType<KotlinNativeSimulatorTest>().configureEach {
    standalone.set(false)
    dependsOn(bootIosTestSimulator)
}

configurations.matching { it.name == "iosMainImplementation" }.configureEach {
    project.dependencies.add(name, libs.ktor.client.darwin)
}

configurations.all {
    exclude(group = "androidx.media3", module = "media3-exoplayer")
    exclude(group = "androidx.media3", module = "media3-exoplayer-hls")
    exclude(group = "androidx.media3", module = "media3-ui")
    exclude(group = "androidx.media3", module = "media3-common")
    exclude(group = "androidx.media3", module = "media3-datasource")
    exclude(group = "androidx.media3", module = "media3-datasource-okhttp")
    exclude(group = "androidx.media3", module = "media3-extractor")
}

// Desktop: every object in desktopMain with `fun initialize(context: Context)` (storages ported from
// Android) is initialised at startup by the generated DesktopStorageBootstrap, so none is forgotten.
val generateDesktopStorageBootstrap by tasks.registering {
    val sources = fileTree("src/desktopMain/kotlin") { include("**/*.kt") }
    inputs.files(sources)
    outputs.dir(desktopBootstrapDir)
    val outputDir = desktopBootstrapDir
    doLast {
        val objectRegex = Regex("""^(?:internal |public |private )?(?:actual )?object\s+(\w+)""")
        val targets = sortedSetOf<String>()
        sources.files.forEach { file ->
            val text = file.readText()
            if ("fun initialize(context: Context)" !in text) return@forEach
            val pkg = Regex("""^package\s+([\w.]+)""", RegexOption.MULTILINE).find(text)?.groupValues?.get(1)
                ?: return@forEach
            var current: String? = null
            text.lineSequence().forEach { line ->
                objectRegex.find(line)?.let { current = it.groupValues[1] }
                if (line.startsWith("    ") && "fun initialize(context: Context)" in line) {
                    current?.let { targets += "$pkg.$it" }
                }
            }
        }
        val dir = outputDir.get().asFile.resolve("com/nuvio/app/desktop").apply { mkdirs() }
        dir.resolve("DesktopStorageBootstrap.kt").writeText(
            buildString {
                appendLine("package com.nuvio.app.desktop")
                appendLine()
                appendLine("import com.nuvio.app.desktop.compat.DesktopContext")
                appendLine()
                appendLine("/** Generated by :composeApp:generateDesktopStorageBootstrap. Do not edit. */")
                appendLine("internal object DesktopStorageBootstrap {")
                appendLine("    fun initialize() {")
                targets.forEach { appendLine("        $it.initialize(DesktopContext)") }
                appendLine("    }")
                appendLine("}")
            },
        )
    }
}

tasks.matching { it.name == "compileKotlinDesktop" }.configureEach {
    dependsOn(generateDesktopStorageBootstrap)
}

// libmpv for the desktop player (Windows). 115 MB, over the GitHub file limit: downloaded at build
// time from the NuvioDesktop LFS storage and verified against its SHA-256.
val desktopLibmpvUrl =
    "https://media.githubusercontent.com/media/NuvioMedia/NuvioDesktop/Dev/composeApp/src/desktopMain/native/windows/runtime/libmpv-2.dll"
val desktopLibmpvSha256 = "07c68bb211f23a218ded0a36eb12207dc3aeb44e5318ffca6ce9dcc7c3173906"
val desktopLibmpvFile = layout.projectDirectory.file("desktopNative/windows/libmpv-2.dll")

val downloadDesktopLibmpv by tasks.registering {
    description = "Downloads libmpv-2.dll for the Windows desktop player."
    outputs.file(desktopLibmpvFile)
    val target = desktopLibmpvFile.asFile
    val url = desktopLibmpvUrl
    val expected = desktopLibmpvSha256
    doLast {
        fun sha256(file: File): String {
            val digest = MessageDigest.getInstance("SHA-256")
            file.inputStream().use { input ->
                val buffer = ByteArray(1 shl 16)
                while (true) {
                    val read = input.read(buffer)
                    if (read < 0) break
                    digest.update(buffer, 0, read)
                }
            }
            return digest.digest().joinToString("") { "%02x".format(it) }
        }
        if (target.isFile && sha256(target) == expected) return@doLast
        target.parentFile.mkdirs()
        val temp = File(target.parentFile, "${target.name}.download")
        URI(url).toURL().openStream().use { input -> temp.outputStream().use { input.copyTo(it) } }
        val actual = sha256(temp)
        check(actual == expected) {
            temp.delete()
            "libmpv-2.dll checksum mismatch: expected $expected, got $actual"
        }
        target.delete()
        check(temp.renameTo(target)) { "Cannot move ${temp.name} to ${target.name}" }
    }
}

tasks.matching { it.name == "prepareAppResources" }.configureEach {
    dependsOn(downloadDesktopLibmpv)
}

// JDK 21 for the Windows app: bundled runtime (createDistributable) and jpackage (packageNuvioMsi). Taken from the
// Gradle toolchains (installed JDKs or ~/.gradle/jdks), so it does not depend on JAVA_HOME (often Java 17 locally):
// packaging with Gradle's own Java 17 gave a Java 17 runtime that, installed over a Java 21 one, broke the app.
val nuvioDesktopJdkHome: Provider<String> = javaToolchains
    .launcherFor { languageVersion.set(JavaLanguageVersion.of(21)) }
    .map { it.metadata.installationPath.asFile.absolutePath }

compose.desktop {
    application {
        mainClass = "com.nuvio.app.MainKt"
        // Resolved only if a JDK 21 exists: builds without desktop packaging must not fail for it.
        runCatching { nuvioDesktopJdkHome.get() }.getOrNull()?.let { javaHome = it }
        jvmArgs += listOf(
            "--add-opens=java.desktop/java.awt=ALL-UNNAMED",
            "--add-opens=java.desktop/sun.awt.windows=ALL-UNNAMED",
            // JmDNS (Chromecast discovery) fails on Windows' IPv6 socket stack: setInterface6 EINVAL.
            "-Djava.net.preferIPv4Stack=true",
        )
        nativeDistributions {
            targetFormats(org.jetbrains.compose.desktop.application.dsl.TargetFormat.Msi)
            // desktopNative/windows/libmpv-2.dll -> resources dir of the packaged app.
            appResourcesRootDir.set(project.layout.projectDirectory.dir("desktopNative"))
            modules("java.naming", "java.net.http", "jdk.crypto.ec", "java.sql", "jdk.unsupported")
            packageName = "Nuvio"
            packageVersion = releaseAppVersionName.substringBefore('-')
            description = "Nuvio Enhanced media center"
            vendor = "Nuvio Enhanced"
            windows {
                menu = true
                shortcut = true
                upgradeUuid = "8f0d6c1e-6a52-4c39-9a57-3c0e2b6d7f41"
                iconFile.set(project.file("desktopIcons/nuvio.ico"))
                dirChooser = true
                perUserInstall = true
            }
        }
    }
}

// Windows installer with Nuvio images and texts that follow the system language (Italian or English):
// jpackage builds an English and an Italian MSI from the createDistributable app image, using the resources in
// desktopInstaller/, then merge-languages.ps1 embeds the Italian one as a language transform of the English one.
val packageNuvioMsi = tasks.register<NuvioMsiTask>("packageNuvioMsi") {
    group = "compose desktop"
    description = "Builds the Nuvio Windows installer (Nuvio images, Italian/English by system language)."
    dependsOn("createDistributable", ":unzipWix")
    appImage.set(layout.buildDirectory.dir("compose/binaries/main/app/Nuvio"))
    installerDir.set(layout.projectDirectory.dir("desktopInstaller"))
    wixDir.set(rootProject.layout.buildDirectory.dir("wix311"))
    iconFile.set(layout.projectDirectory.file("desktopIcons/nuvio.ico"))
    appVersion.set(releaseAppVersionName.substringBefore('-'))
    jdkHome.set(nuvioDesktopJdkHome)
    outputDir.set(layout.buildDirectory.dir("compose/binaries/main/msi"))
}

// Desktop render benchmark (MpvRenderBenchmarkTest): -Pnuvio.desktop.benchmark=true
tasks.matching { it.name == "desktopTest" }.configureEach {
    (this as Test).systemProperty(
        "nuvio.desktop.benchmark",
        providers.gradleProperty("nuvio.desktop.benchmark").orNull ?: "false",
    )
    testLogging.showStandardStreams = providers.gradleProperty("nuvio.desktop.benchmark").orNull == "true"
}
