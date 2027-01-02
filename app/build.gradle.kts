import java.nio.file.Files
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.nio.file.StandardCopyOption.REPLACE_EXISTING
import java.security.MessageDigest
import java.util.HexFormat
import java.util.Properties
import java.util.zip.ZipFile
import org.gradle.api.DefaultTask
import org.gradle.api.GradleException
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputDirectory
import org.gradle.api.tasks.OutputDirectory
import org.gradle.api.tasks.OutputFile
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction
import org.gradle.api.tasks.testing.Test

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("com.google.devtools.ksp")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.protobuf")
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

val localProperties = Properties().apply {
    val file = rootProject.file("local.properties")
    if (file.exists()) {
        file.inputStream().use { load(it) }
    }
}

val releaseSigningStoreFile = localProperties.getProperty("signing.storeFile")
    ?.takeIf { it.isNotBlank() }
    ?.let { rootProject.file(it) }
val hasReleaseSigningConfig = releaseSigningStoreFile?.isFile == true &&
    !localProperties.getProperty("signing.storePassword").isNullOrBlank() &&
    !localProperties.getProperty("signing.keyAlias").isNullOrBlank() &&
    !localProperties.getProperty("signing.keyPassword").isNullOrBlank()

val isFdroidBuild: Boolean = run {
    val raw = findProperty("fdroid")?.toString()?.trim()?.lowercase()
    raw != null && raw != "false" && raw != "0" && raw != "no"
}

if (isFdroidBuild) {
    configurations.configureEach {
        exclude(group = "com.google.android.gms")
        exclude(group = "com.google.firebase")
        exclude(group = "com.google.android.libraries.identity.googleid")
    }
}

android {

    signingConfigs {
        if (hasReleaseSigningConfig) {
            create("release") {
                storeFile = releaseSigningStoreFile
                storePassword = localProperties.getProperty("signing.storePassword")
                keyAlias = localProperties.getProperty("signing.keyAlias")
                keyPassword = localProperties.getProperty("signing.keyPassword")
                enableV1Signing = true
            }
        }
    }
    namespace = "com.webtoapp"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.webtoapp"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        minSdk = 24

        targetSdk = 36
        versionCode = 102
        versionName = "3.2.3"
        buildConfigField("boolean", "SHELL_RUNTIME_ONLY", "false")
        buildConfigField("boolean", "FDROID", isFdroidBuild.toString())

        vectorDrawables {
            useSupportLibrary = true
        }

        ndk {
            abiFilters += listOf("armeabi-v7a", "arm64-v8a", "x86", "x86_64")
        }

        externalNativeBuild {
            cmake {
                arguments += listOf("-DANDROID_STL=c++_shared", "-DWTA_HOST=ON")
            }
        }
    }

    flavorDimensions += "distribution"
    productFlavors {
        create("standard") {
            proguardFile("proguard-standard.pro")
        }
        create("gplay") {
            applicationId = "shiaho.webtoapp"
            versionCode = requireNotNull(defaultConfig.versionCode) + 1
        }
    }

    externalNativeBuild {
        cmake {
            path = file("src/main/cpp/CMakeLists.txt")
            version = "3.22.1"
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            signingConfig = when {
                isFdroidBuild -> null
                hasReleaseSigningConfig -> signingConfigs.getByName("release")
                (project.findProperty("allowDebugSignedRelease") as? String) == "true" ->
                    signingConfigs.getByName("debug")
                else -> throw GradleException(
                    "Release build has no valid signing config. Configure signing.storeFile / " +
                        "signing.storePassword / signing.keyAlias / signing.keyPassword in local.properties " +
                        "before assembling a release APK for distribution. Refusing to silently sign with " +
                        "the debug key — a debug-signed release breaks upgrades for existing users " +
                        "('signatures do not match'). For a throwaway debug-signed build (e.g. CI smoke " +
                        "build, never distribute it), pass -PallowDebugSignedRelease=true."
                )
            }
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
        if (providers.gradleProperty("uiBenchmark").orNull == "true") {
            create("benchmark") {
                initWith(getByName("release"))
                signingConfig = signingConfigs.getByName("debug")
                isProfileable = true
                if (providers.gradleProperty("collectUiProfile").orNull == "true") {
                    isMinifyEnabled = false
                    isShrinkResources = false
                }
                matchingFallbacks += "release"
            }
        }
    }

    splits {
        abi {
            isEnable = false
        }
    }

    bundle {
        language {
            enableSplit = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
        freeCompilerArgs += "-opt-in=androidx.compose.material3.ExperimentalMaterial3Api"
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    testOptions {
        unitTests {
            isIncludeAndroidResources = true
        }
    }

    lint {

        disable += "NullSafeMutableLiveData"

        disable += "ExpiredTargetSdkVersion"
        disable += "ExpiringTargetSdkVersion"
        disable += "OldTargetApi"

        abortOnError = false
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
            excludes += "assets/omni.ja"
            excludes += "**/omni.ja"
            excludes += "**/org/bouncycastle/pqc/**"
            excludes += "**/*.po"
        }

        jniLibs {
            useLegacyPackaging = true

            excludes += "**/libxul.so"
            excludes += "**/libmozglue.so"
            excludes += "**/libgeckoffi.so"
            excludes += "**/libmozavutil.so"
            excludes += "**/libmozavcodec.so"

            excludes += "**/libgkcodecs.so"
            excludes += "**/libminidump_analyzer.so"
            excludes += "**/libnss3.so"
            excludes += "**/libfreebl3.so"
            excludes += "**/libsoftokn3.so"
            excludes += "**/liblgpllibs.so"
            excludes += "**/libplugin-container.so"
            excludes += "**/libcrashhelper.so"

            excludes += "**/libcrypto_engine.so"

            if (!isFdroidBuild) excludes += "**/libcronet*.so"
        }
    }
    androidResources {
        ignoreAssetsPattern = "*.po:*.ja"

        localeFilters += listOf("zh", "zh-rCN", "en", "ar", "pt", "es", "fr", "de", "ru", "ja", "ko")
    }

    sourceSets {
        if (!isFdroidBuild) {
            getByName("test").java.srcDir("src/testGecko/java")
        }
        getByName("main") {
            if (isFdroidBuild) {
                java.srcDir("src/fdroid/java")
                jniLibs.setSrcDirs(emptyList<String>())
            } else {
                java.srcDir("src/google/java")
                assets.srcDir("src/google/assets")
            }
        }
    }
}

abstract class SyncShellTemplateApkTask : DefaultTask() {
    @get:InputFile
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val sourceApk: RegularFileProperty

    @get:OutputFile
    abstract val templateApk: RegularFileProperty

    @TaskAction
    fun sync() {
        sourceApk.get().asFile.copyTo(templateApk.get().asFile, overwrite = true)
    }
}

val shellTemplateOutput = project(":shell").layout.buildDirectory.file("outputs/apk/release/shell-release.apk")
val skipShellTemplateSync = providers.gradleProperty("skipShellTemplateSync").map(String::toBoolean).orElse(false)

tasks.register<SyncShellTemplateApkTask>("syncShellTemplateApk") {
    description = "Builds the dedicated shell template APK and copies it into the app assets."
    group = "build"
    dependsOn(":shell:assembleRelease")
    sourceApk.set(shellTemplateOutput)
    templateApk.set(layout.projectDirectory.file("src/main/assets/template/webview_shell.apk"))
}

tasks.matching { it.name == "preBuild" }.configureEach {
    if (!skipShellTemplateSync.get()) {
        dependsOn("syncShellTemplateApk")
    }
}

abstract class CompileEntryAssets : DefaultTask() {
    @get:InputDirectory
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val sources: DirectoryProperty

    @get:InputFile
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val icon: RegularFileProperty

    @get:InputFile
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val platform: RegularFileProperty

    @get:InputDirectory
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val tools: DirectoryProperty

    @get:OutputDirectory
    abstract val output: DirectoryProperty

    @TaskAction
    fun compile() {
        val src = sources.get().asFile
        val dest = output.dir("light_entry").get().asFile.apply { mkdirs() }
        val work = temporaryDir
        val sdk = platform.get().asFile
        val bin = tools.get().asFile
        val windows = System.getProperty("os.name").startsWith("Windows")
        fun execute(tool: File, vararg args: Any) {
            val command = listOf(tool.absolutePath) + args.map { it.toString() }
            val process = ProcessBuilder(command).redirectErrorStream(true).start()
            val message = process.inputStream.bufferedReader().use { it.readText() }
            if (process.waitFor() != 0) throw GradleException(message)
        }
        val classes = work.resolve("classes").apply { mkdirs() }
        val javac = File(System.getProperty("java.home"), if (windows) "bin/javac.exe" else "bin/javac")
        execute(javac, "--release", "8", "-classpath", sdk, "-d", classes, src.resolve("Launcher.java"))
        execute(bin.resolve(if (windows) "d8.bat" else "d8"), "--release", "--lib", sdk, "--min-api", "24",
            "--output", dest, classes.resolve("dev/webtoapp/entry/Launcher.class"))
        val aapt = bin.resolve(if (windows) "aapt2.exe" else "aapt2")
        val compiled = work.resolve("res.zip")
        val linked = work.resolve("entry.ap_")
        val resources = work.resolve("res")
        src.resolve("res").copyRecursively(resources, overwrite = true)
        icon.get().asFile.copyTo(resources.resolve("mipmap-mdpi/ic_launcher.png"), overwrite = true)
        execute(aapt, "compile", "--dir", resources, "-o", compiled)
        execute(aapt, "link", "-I", sdk, "--manifest", src.resolve("AndroidManifest.xml"), "-o", linked, compiled)
        ZipFile(linked).use { zip ->
            for (name in listOf("AndroidManifest.xml", "resources.arsc")) {
                zip.getInputStream(zip.getEntry(name)).use { input ->
                    dest.resolve("$name.bin").outputStream().use { input.copyTo(it) }
                }
            }
            checkNotNull(zip.getEntry("res/mipmap-mdpi-v4/ic_launcher.png"))
        }
    }
}

val entrySdk = android.sdkDirectory
val entryAssets = tasks.register<CompileEntryAssets>("compileEntryAssets") {
    sources.set(layout.projectDirectory.dir("light-entry"))
    icon.set(layout.projectDirectory.file("src/main/res/mipmap-mdpi/ic_launcher.png"))
    platform.set(entrySdk.resolve("platforms/android-36/android.jar"))
    tools.set(entrySdk.resolve("build-tools/36.0.0"))
    output.set(layout.buildDirectory.dir("generated/entryAssets"))
}

val cloneHostAar = project(":clone-host").layout.buildDirectory.file("outputs/aar/clone-host-release.aar")
val androidSdkDir = android.sdkDirectory

tasks.register<Copy>("syncCloneHostDex") {
    description = "Extracts classes.jar from clone-host AAR and converts it to a DEX asset for APK cloning."
    group = "build"
    dependsOn(":clone-host:assembleRelease")

    enabled = false

    val dexOutputDir = layout.projectDirectory.dir("src/main/assets/clone_host").asFile
    val intermediateDir = layout.buildDirectory.dir("intermediates/clone-host-extract")
    val sdkDir = androidSdkDir

    doFirst {
        intermediateDir.get().asFile.mkdirs()
        dexOutputDir.mkdirs()
    }

    from(cloneHostAar)
    into(intermediateDir)
    rename { "clone-host.aar" }

    doLast {
        val aarFile = intermediateDir.get().file("clone-host.aar").asFile
        if (!aarFile.exists()) {
            throw GradleException("clone-host AAR not found at ${aarFile.absolutePath}")
        }

        val classesJar = intermediateDir.get().file("classes.jar").asFile
        ZipFile(aarFile).use { zip ->
            val entry = zip.getEntry("classes.jar")
                ?: throw GradleException("classes.jar not found in clone-host AAR")
            zip.getInputStream(entry).use { input ->
                classesJar.outputStream().use { output -> input.copyTo(output) }
            }
        }

        val androidJar = sdkDir.resolve("platforms/android-36/android.jar")
        if (!androidJar.exists()) {
            throw GradleException("android.jar not found at ${androidJar.absolutePath}")
        }

        val d8 = sdkDir.resolve("build-tools")
            .listFiles()?.maxByOrNull { it.name }
            ?.resolve("d8")
            ?: throw GradleException("d8 not found in build-tools")

        dexOutputDir.mkdirs()

        val process = ProcessBuilder(
            d8.absolutePath,
            "--release",
            "--min-api", "23",
            "--lib", androidJar.absolutePath,
            "--output", dexOutputDir.absolutePath,
            classesJar.absolutePath
        ).redirectErrorStream(true).start()

        val output = process.inputStream.bufferedReader().readText()
        if (process.waitFor() != 0) {
            throw GradleException("d8 failed to dex clone-host: $output")
        }
    }
}

tasks.matching { it.name == "preBuild" }.configureEach {
    dependsOn("syncCloneHostDex")
}

tasks.register("testClasses") {
    group = "verification"
    description = "Compatibility alias for JVM-style test class compilation in the Android app module."
    dependsOn("compileDebugUnitTestSources")
}

tasks.register("unitTestClasses") {
    group = "verification"
    description = "Compatibility alias for Android unit test class compilation in the Android app module."
    dependsOn("compileDebugUnitTestSources")
}

abstract class SyncNativeExecutableJniLibsTask : DefaultTask() {
    @get:Input
    abstract val variantName: org.gradle.api.provider.Property<String>

    @get:Input
    abstract val buildTypeName: org.gradle.api.provider.Property<String>

    @get:Input
    abstract val executableName: org.gradle.api.provider.Property<String>

    @get:Input
    abstract val packagedLibraryName: org.gradle.api.provider.Property<String>

    @get:InputDirectory
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val cxxRoot: DirectoryProperty

    @get:OutputDirectory
    abstract val outputDir: DirectoryProperty

    @TaskAction
    fun sync() {
        val cxxRootDir = cxxRoot.asFile.get()
        if (!cxxRootDir.exists()) {
            throw GradleException("CXX output not found for ${variantName.get()}: ${cxxRootDir.absolutePath}")
        }

        val executableTargets = cxxRootDir.walkTopDown()
            .filter { file ->
                file.isFile &&
                    file.name == executableName.get() &&
                    file.parentFile?.parentFile?.name == "obj"
            }
            .toList()

        if (executableTargets.isEmpty()) {
            throw GradleException("${executableName.get()} artifacts not found for ${variantName.get()} under ${cxxRootDir.absolutePath}")
        }

        val outputRoot = outputDir.get().asFile
        outputRoot.deleteRecursively()
        outputRoot.mkdirs()

        executableTargets.forEach { binary ->
            val abi = binary.parentFile.name
            val destFile = outputRoot.resolve("$abi/${packagedLibraryName.get()}")
            destFile.parentFile.mkdirs()
            binary.copyTo(destFile, overwrite = true)
            destFile.setExecutable(true, false)
        }
    }
}

abstract class BuildMuslBridgeTask : DefaultTask() {
    @get:Input
    abstract val muslVersion: org.gradle.api.provider.Property<String>

    @get:Input
    abstract val muslSha256: org.gradle.api.provider.Property<String>

    @get:InputFiles
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val patches: ConfigurableFileCollection

    @get:InputFile
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val x80ShimFile: RegularFileProperty

    @get:InputDirectory
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val ndkToolchainDir: DirectoryProperty

    @get:Optional
    @get:InputFile
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val windowsMake: RegularFileProperty

    @get:Internal
    abstract val workDir: DirectoryProperty

    @get:OutputDirectory
    abstract val outputDir: DirectoryProperty

    private fun run(cmd: List<String>, cwd: File? = null, env: Map<String, String> = emptyMap()) {
        val proc = ProcessBuilder(cmd).apply {
            if (cwd != null) directory(cwd)
            environment().putAll(env)
            redirectErrorStream(true)
        }.start()
        val out = proc.inputStream.bufferedReader().readText()
        val code = proc.waitFor()
        if (code != 0) throw GradleException("command failed ($code): ${cmd.joinToString(" ")}\n$out")
    }

    private fun sha256(file: File): String =
        HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(file.readBytes()))

    private fun prepareMuslArchive(tarball: File) {
        val expectedSha256 = muslSha256.get()
        if (tarball.isFile && sha256(tarball) == expectedSha256) return
        val urls = listOf(
            "https://musl.libc.org/releases/${tarball.name}",
            "https://distfiles.alpinelinux.org/distfiles/v3.21/${tarball.name}"
        )
        val download = Files.createTempFile(tarball.parentFile.toPath(), "musl-", ".part")
        val failure = GradleException("Unable to download a verified ${tarball.name}")
        try {
            for (url in urls) {
                try {
                    run(listOf("curl", "-fsSL", "--connect-timeout", "10", "--max-time", "180", "-o", download.toString(), url))
                    if (sha256(download.toFile()) != expectedSha256) {
                        throw GradleException("SHA-256 mismatch for $url")
                    }
                } catch (error: GradleException) {
                    failure.addSuppressed(error)
                    continue
                }
                Files.move(download, tarball.toPath(), ATOMIC_MOVE, REPLACE_EXISTING)
                return
            }
            throw failure
        } finally {
            Files.deleteIfExists(download)
        }
    }

    @TaskAction
    fun build() {
        val tc = ndkToolchainDir.get().asFile
        val windows = windowsMake.isPresent
        val suffix = if (windows) ".exe" else ""
        val bin = File(tc, "bin")
        if (!File(bin, "clang$suffix").isFile) {
            throw GradleException("NDK toolchain not found at $tc (set NDKVersion or install the NDK)")
        }
        val libccDir = File(tc, "lib/clang")
            .listFiles { f -> f.isDirectory }?.map { File(it, "lib/linux") }.orEmpty()
        fun libcc(name: String): String =
            libccDir.firstOrNull { File(it, name).isFile }?.resolve(name)?.absolutePath
                ?: throw GradleException("compiler-rt $name not found under $tc")

        val unixTools = if (windows) {
            System.getenv("PATH").split(File.pathSeparatorChar)
                .flatMap { listOf(File(it), File(it, "../usr/bin")) }
                .firstOrNull { File(it, "sh.exe").isFile && File(it, "patch.exe").isFile }
                ?.canonicalFile ?: throw GradleException("Install Git for Windows and add its cmd directory to PATH to build musl.")
        } else null
        val path = listOfNotNull(bin.absolutePath, unixTools?.absolutePath, System.getenv("PATH")).joinToString(File.pathSeparator)
        val pathKey = System.getenv().keys.first { it.equals("PATH", ignoreCase = windows) }
        val toolsEnv = mapOf(pathKey to path)
        fun posixTool(name: String) = unixTools?.resolve("$name.exe")?.absolutePath ?: name
        val work = workDir.get().asFile.apply { mkdirs() }
        val version = muslVersion.get()
        val tarball = File(work, "musl-$version.tar.gz")
        prepareMuslArchive(tarball)
        val src = File(work, "musl-$version")
        src.deleteRecursively()
        run(listOf(posixTool("tar"), "xzf", tarball.name), cwd = work, env = toolsEnv)
        patches.forEach { patch ->
            run(listOf(posixTool("patch"), "-p1", "--input", patch.invariantSeparatorsPath), cwd = src, env = toolsEnv)
        }
        val shim = x80ShimFile.get().asFile
        for (arch in listOf("i386", "x86_64")) {
            val mathDir = File(src, "src/math/$arch").apply { mkdirs() }
            shim.copyTo(File(mathDir, shim.name), overwrite = true)
        }

        val strip = File(bin, "llvm-strip$suffix").absolutePath
        val jobs = Runtime.getRuntime().availableProcessors().toString()
        val targets = listOf(
            "arm64-v8a" to ("aarch64-linux-musl" to "libclang_rt.builtins-aarch64-android.a"),
            "armeabi-v7a" to ("armv7-linux-musleabihf" to "libclang_rt.builtins-arm-android.a"),
            "x86" to ("i686-linux-musl" to "libclang_rt.builtins-i686-android.a"),
            "x86_64" to ("x86_64-linux-musl" to "libclang_rt.builtins-x86_64-android.a")
        )
        val out = outputDir.get().asFile
        out.deleteRecursively()
        for ((abi, target) in targets) {
            val (triple, rt) = target
            val buildDir = File(work, "build-$abi").apply { deleteRecursively(); mkdirs() }
            val libccPath = File(libcc(rt))
            val configureEnv = toolsEnv + mapOf(
                "CC" to "clang --target=$triple",
                "CROSS_COMPILE" to "llvm-",
                "CFLAGS" to when (abi) {
                    "armeabi-v7a" -> "-O2 -mfpu=vfpv3-d16"
                    "x86" -> "-O2 -march=i686 -msse3 -mstackrealign"
                    else -> "-O2"
                },
                "LDFLAGS" to "-Wl,-z,max-page-size=16384"
            )
            run(listOf(posixTool("sh"), "../musl-$version/configure", "--target=$triple"), cwd = buildDir, env = configureEnv)
            libccPath.copyTo(File(buildDir, rt), overwrite = true)
            val make = windowsMake.orNull?.asFile?.absolutePath ?: "make"
            run(listOf(make, "-j$jobs", "LIBCC=$rt", "lib/libc.so"), cwd = buildDir, env = configureEnv)
            val dest = File(out, "$abi/libmusl-linker.so")
            dest.parentFile.mkdirs()
            run(listOf(strip, File(buildDir, "lib/libc.so").absolutePath, "-o", dest.absolutePath))
            dest.setExecutable(true, false)
        }
    }
}

abstract class BuildFdroidSigner : Exec() {
    @get:OutputDirectory
    abstract val output: DirectoryProperty
}

val fdroidSigner = if (isFdroidBuild) tasks.register<BuildFdroidSigner>("buildFdroidSigner") {
    val script = rootProject.file("scripts/desktop/build-fdroid-signer.sh")
    val signer = rootProject.file("desktop-shell/signer")
    inputs.file(signer.resolve("rust-toolchain.toml"))
    inputs.files(script, signer.resolve("Cargo.lock"), signer.resolve("Cargo.toml"), signer.resolve("src"))
    inputs.file(android.ndkDirectory.resolve("source.properties"))
    output.set(layout.buildDirectory.dir("generated/fdroidSigner"))
    commandLine("bash", script, android.ndkDirectory, output.get().asFile)
} else null

val muslBridgeTask = tasks.register<BuildMuslBridgeTask>("buildMuslBridge") {
    group = "build"
    description = "Builds the patched musl dynamic linker (libmusl-linker.so) with the W^X exec bridge into generated jniLibs."
    muslVersion.set("1.2.5")
    muslSha256.set("a9a118bbe84d8764da0ea0d28b3ab3fae8477fc7e4085d90102b8596fc7c75e4")
    patches.from(file("src/main/cpp/musl/musl-1.2.5-wta-exec-bridge.patch"))
    x80ShimFile.set(file("src/main/cpp/musl/wta_mulxc3.c"))
    val hostTag = when {
        File.separatorChar == '\\' -> "windows-x86_64"
        System.getProperty("os.name").lowercase().contains("mac") -> "darwin-x86_64"
        else -> "linux-x86_64"
    }
    if (hostTag == "windows-x86_64") {
        windowsMake.set(File(android.ndkDirectory, "prebuilt/$hostTag/bin/make.exe"))
        patches.from(file("src/main/cpp/musl/musl-1.2.5-windows-link.patch"))
    }
    ndkToolchainDir.set(File(android.ndkDirectory, "toolchains/llvm/prebuilt/$hostTag"))
    workDir.set(layout.buildDirectory.dir("musl-bridge"))
    outputDir.set(layout.buildDirectory.dir("generated/jniLibs/muslBridge"))
}

androidComponents {
    onVariants { variant ->
        val capName = variant.name.replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() }
        val variantBuildTypeName = variant.buildType ?: "release"
        if (!isFdroidBuild && variantBuildTypeName == "debug") {
            variant.packaging.dex.useLegacyPackaging.set(false)
        }
        val cxxBuildType = if (variantBuildTypeName.equals("debug", ignoreCase = true)) "Debug" else "RelWithDebInfo"
        val nativeBuildTaskName = "buildCMake$cxxBuildType"

        tasks.matching { it.name == "merge${capName}NativeLibs" }.configureEach {
            dependsOn(muslBridgeTask)
        }
        fdroidSigner?.let { variant.sources.jniLibs?.addGeneratedSourceDirectory(it, BuildFdroidSigner::output) }
        variant.sources.assets?.addGeneratedSourceDirectory(entryAssets, CompileEntryAssets::output)
        variant.sources.jniLibs?.addGeneratedSourceDirectory(
            muslBridgeTask,
            BuildMuslBridgeTask::outputDir
        )
        val syncNodeLauncherTask = tasks.register<SyncNativeExecutableJniLibsTask>("syncNodeLauncherJniLibs$capName") {
            group = "build"
            description = "Copies ABI-specific node launcher executables into generated jniLibs for ${variant.name}."
            variantName.set(variant.name)
            buildTypeName.set(variantBuildTypeName)
            executableName.set("node_launcher")
            packagedLibraryName.set("libnode_launcher.so")
            cxxRoot.set(layout.buildDirectory.dir("intermediates/cxx/$cxxBuildType"))
            outputDir.set(layout.buildDirectory.dir("generated/jniLibs/nodeLauncher/${variant.name}"))
            dependsOn(nativeBuildTaskName)
        }

        val syncGoLoaderTask = tasks.register<SyncNativeExecutableJniLibsTask>("syncGoExecLoaderJniLibs$capName") {
            group = "build"
            description = "Copies ABI-specific Go exec loader executables into generated jniLibs for ${variant.name}."
            variantName.set(variant.name)
            buildTypeName.set(variantBuildTypeName)
            executableName.set("go_exec_loader")
            packagedLibraryName.set("libgo_exec_loader.so")
            cxxRoot.set(layout.buildDirectory.dir("intermediates/cxx/$cxxBuildType"))
            outputDir.set(layout.buildDirectory.dir("generated/jniLibs/goExecLoader/${variant.name}"))
            dependsOn(nativeBuildTaskName)
        }

        tasks.matching { it.name == "merge${capName}NativeLibs" }.configureEach {
            dependsOn(syncNodeLauncherTask)
            dependsOn(syncGoLoaderTask)
        }

        variant.sources.jniLibs?.addGeneratedSourceDirectory(
            syncNodeLauncherTask,
            SyncNativeExecutableJniLibsTask::outputDir
        )
        variant.sources.jniLibs?.addGeneratedSourceDirectory(
            syncGoLoaderTask,
            SyncNativeExecutableJniLibsTask::outputDir
        )
    }
}

protobuf {
    protoc {
        artifact = "com.google.protobuf:protoc:3.25.5"
    }
    generateProtoTasks {
        all().forEach { task ->
            task.builtins {

                create("java") {
                    option("lite")
                }
            }
        }
    }
}

apply(from = rootProject.file("gradle/third-party-notices.gradle"))

dependencies {
    implementation("com.airbnb.android:lottie:6.7.1")

    implementation("androidx.core:core-ktx:1.16.0")
    implementation("androidx.appcompat:appcompat:1.6.1")
    implementation("androidx.swiperefreshlayout:swiperefreshlayout:1.1.0")
    implementation("androidx.documentfile:documentfile:1.0.1")

    implementation("com.google.protobuf:protobuf-javalite:3.25.5")

    implementation("com.google.android.material:material:1.14.0")
    implementation("androidx.activity:activity-compose:1.13.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.6.2")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.6.2")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.6.2")

    implementation(platform("androidx.compose:compose-bom:2026.06.01"))
    implementation("io.github.feice11:mochi-compose:0.8.8")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3:1.5.0-alpha17")

    implementation("androidx.compose.material:material-icons-extended:1.7.8")
    implementation("androidx.navigation:navigation-compose:2.9.7")
    implementation("androidx.navigationevent:navigationevent-compose:1.1.2")
    debugImplementation("androidx.compose.ui:ui-tooling")

    implementation("androidx.room:room-runtime:2.7.2")
    implementation("androidx.room:room-ktx:2.7.2")
    ksp("androidx.room:room-compiler:2.7.2")

    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.7.3")

    implementation("io.coil-kt:coil-compose:2.5.0")
    implementation("io.coil-kt:coil-video:2.5.0")

    implementation("com.google.code.gson:gson:2.10.1")

    implementation("org.unifiedpush.android:connector:3.3.6") {
        exclude(group = "com.google.crypto.tink", module = "tink")
    }
    implementation("com.google.crypto.tink:tink-android:1.24.0")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("org.jsoup:jsoup:1.18.3")
    implementation("com.caverock:androidsvg-aar:1.4")
    implementation("com.squareup.okhttp3:okhttp-dnsoverhttps:4.12.0")

    implementation("org.bouncycastle:bcpkix-jdk15to18:1.78.1")
    implementation("org.bouncycastle:bcprov-jdk15to18:1.78.1")

    implementation("io.insert-koin:koin-android:3.5.3")
    implementation("io.insert-koin:koin-androidx-compose:3.5.3")

    implementation("androidx.webkit:webkit:1.15.0")
    implementation("androidx.browser:browser:1.9.0")

    implementation("androidx.datastore:datastore-preferences:1.2.1")
    implementation("androidx.datastore:datastore-preferences-proto:1.2.1")

    implementation("org.apache.commons:commons-compress:1.26.1")
    implementation("org.tukaani:xz:1.9")

    implementation("com.android.tools.build:apksig:8.3.0")

    if (!isFdroidBuild) implementation("org.mozilla.geckoview:geckoview-arm64-v8a:142.0.20250827004350")

    implementation("org.chromium.net:cronet-embedded:143.7445.0")

    if (!isFdroidBuild) {
        implementation("androidx.credentials:credentials:1.5.0")
        implementation("androidx.credentials:credentials-play-services-auth:1.5.0")
        implementation("com.google.android.libraries.identity.googleid:googleid:1.1.1")
    }

    implementation("androidx.media:media:1.7.0")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.7.3")
    testImplementation("com.google.truth:truth:1.1.5")
    testImplementation("org.robolectric:robolectric:4.12.2")
    testImplementation("androidx.test:core:1.5.0")

    androidTestImplementation("androidx.test.ext:junit:1.1.5")
    androidTestImplementation("androidx.test.espresso:espresso-core:3.5.1")
}

fun resolvePython3Command(): List<String> {
    val isWindows = System.getProperty("os.name").lowercase().contains("windows")
    val candidates: List<List<String>> = if (isWindows) {
        listOf(listOf("python3"), listOf("python"), listOf("py", "-3"))
    } else {
        listOf(listOf("python3"), listOf("python"))
    }
    for (candidate in candidates) {
        try {
            val probe = ProcessBuilder(candidate + "--version").redirectErrorStream(true).start()
            val output = probe.inputStream.bufferedReader().readText()
            if (probe.waitFor() == 0 && output.contains("Python 3")) {
                return candidate
            }
        } catch (_: Exception) {
        }
    }
    return listOf("python3")
}

tasks.register("checkConfigFieldDrift") {
    group = "verification"
    description = "Detect field-name drift between ApkConfig payload keys and ShellConfig @SerializedName (static guard for preview/export config consistency)"
    val script = rootProject.file("scripts/check_config_field_drift.py")
    val payloadFile = file("src/main/java/com/webtoapp/core/apkbuilder/ApkConfigJsonFactory.kt")
    val apkConfigFile = file("src/main/java/com/webtoapp/core/apkbuilder/ApkConfig.kt")
    val shellConfigFile = file("src/main/java/com/webtoapp/core/shell/ShellModeManager.kt")
    val allowlist = rootProject.file("scripts/config_field_drift_allowlist.json")
    val rootDir = rootProject.projectDir
    inputs.files(script, payloadFile, apkConfigFile, shellConfigFile, allowlist)
    outputs.upToDateWhen { false }
    doLast {
        val isWindows = System.getProperty("os.name").lowercase().contains("windows")
        val candidates: List<List<String>> = if (isWindows) {
            listOf(listOf("python3"), listOf("python"), listOf("py", "-3"))
        } else {
            listOf(listOf("python3"), listOf("python"))
        }
        val python3Cmd = candidates.firstOrNull { candidate ->
            try {
                val probe = ProcessBuilder(candidate + "--version").redirectErrorStream(true).start()
                probe.waitFor() == 0 &&
                    probe.inputStream.bufferedReader().readText().contains("Python 3")
            } catch (_: Exception) {
                false
            }
        } ?: listOf("python3")
        val pb = ProcessBuilder(python3Cmd + script.absolutePath)
        pb.directory(rootDir)
        pb.redirectErrorStream(true)
        val proc = pb.start()
        val log = proc.inputStream.bufferedReader().readText()
        val code = proc.waitFor()
        logger.lifecycle(log.trim())
        if (code != 0) {
            throw GradleException("checkConfigFieldDrift failed ($code)")
        }
    }
}

val releaseVersionInputs = listOf(
    rootProject.file("app/build.gradle.kts"),
    rootProject.file("shell/build.gradle.kts"),
    rootProject.file("metadata/com.webtoapp.yml"),
    rootProject.file(".github/CONTRIBUTING.md")
)
val releaseChangelogDir = rootProject.file("fastlane/metadata/android/en-US/changelogs")

val desktopPageFixtures = layout.buildDirectory.dir("desktop-fixtures")
val desktopScripts = layout.projectDirectory.dir("src/main/assets/desktop")
tasks.withType<Test>().configureEach {
    if (name == "testStandardDebugUnitTest") {
        inputs.dir(desktopScripts)
        outputs.dir(desktopPageFixtures)
    }
    maxHeapSize = "1g"
    inputs.files(releaseVersionInputs)
    inputs.dir(releaseChangelogDir)
}
