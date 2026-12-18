plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

val monoCoreDir = rootProject.file("../core")
val monoCoreOut = layout.buildDirectory.dir("generated/monocore")

// Keep the same numeric ordering as the original TV builds (0.2.20 = 2020).
val tvVersion = providers.fileContents(rootProject.layout.projectDirectory.file("tv-version.txt")).asText.get().trim()
require(Regex("""(0|[1-9][0-9]{0,2})(\.(0|[1-9][0-9]{0,2})){2}""").matches(tvVersion)) {
    "tv-version.txt must contain MAJOR.MINOR.PATCH with each part in 0..999 and no leading zeros"
}
val tvVersionCode = tvVersion.split('.').fold(0) { code, part -> code * 1000 + part.toInt() }
require(tvVersionCode > 2020) { "The TV version must upgrade installations of 0.2.20" }

android {
    namespace = "st.monochrome.app"
    compileSdk {
        version = release(37) {
            minorApiLevel = 1
        }
    }

    defaultConfig {
        applicationId = "st.monochrome.tv"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        minSdk = 26
        targetSdk = 37
        versionCode = tvVersionCode
        versionName = tvVersion
        ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a", "x86_64") }
    }

    val signingDir = File(System.getProperty("user.home"), ".monochrome-signing")
    val releasePass = File(signingDir, "release.pass").takeIf { it.exists() }?.readText()?.trim()
    signingConfigs {
        if (releasePass != null) create("release") {
            storeFile = File(signingDir, "release.jks")
            storePassword = releasePass
            keyAlias = "monochrome"
            keyPassword = releasePass
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            vcsInfo.include = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.findByName("release")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    lint {
        disable += "UnsafeOptInUsageError"
    }

    androidResources {
        generateLocaleConfig = true
    }

    bundle {
        language { enableSplit = false }
    }

    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }
}

androidComponents.onVariants { variant ->
    val suffix = when {
        variant.buildType != "release" -> "-${variant.name}"
        android.buildTypes.getByName("release").signingConfig == null -> "-unsigned"
        else -> ""
    }
    variant.outputs.forEach { it.outputFileName.set("Monochrome-TV-$tvVersion$suffix.apk") }
    variant.sources.java?.addStaticSourceDirectory(monoCoreOut.get().dir("kotlin").asFile.path)
    variant.sources.jniLibs?.addStaticSourceDirectory(monoCoreOut.get().dir("jniLibs").asFile.path)
}

val buildMonoCore = tasks.register<Exec>("buildMonoCore") {
    workingDir = monoCoreDir
    val out = monoCoreOut.get().asFile
    if (File.separatorChar == '\\') {
        environment("ANDROID_HOME", androidComponents.sdkComponents.sdkDirectory.get().asFile.path)
        commandLine("cmd.exe", "/d", "/c", "build-android.cmd", out.path)
    } else {
        commandLine("bash", File(monoCoreDir, "build-android.sh").path, out.path)
    }
    inputs.dir(File(monoCoreDir, "src"))
    inputs.files(
        File(monoCoreDir, "Cargo.toml"),
        File(monoCoreDir, "Cargo.lock"),
        File(monoCoreDir, "uniffi.toml"),
        File(monoCoreDir, "build-android.sh"),
        File(monoCoreDir, "build-android.cmd"),
        File(monoCoreDir, "rust-toolchain.toml"),
        File(monoCoreDir, "uniffi-bindgen/src"),
        File(monoCoreDir, "uniffi-bindgen/Cargo.toml"),
    )
    outputs.dir(monoCoreOut)
}

tasks.named("preBuild") { dependsOn(buildMonoCore) }

dependencies {
    implementation(libs.androidx.core)
    implementation(libs.androidx.splash)
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.lifecycle.viewmodel)
    implementation(libs.androidx.lifecycle.runtime)
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.foundation)
    implementation(libs.compose.material3)
    implementation(libs.compose.icons)
    debugImplementation(libs.compose.tooling)
    debugImplementation("androidx.compose.ui:ui-test-manifest")
    androidTestImplementation(platform(libs.compose.bom))
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")
    androidTestImplementation("androidx.test:runner:1.7.0")
    implementation(libs.media3.exoplayer)
    implementation(libs.media3.session)
    implementation(libs.media3.okhttp)
    implementation(libs.coil.compose)
    implementation(libs.coil.okhttp)
    implementation(libs.okhttp)
    implementation(libs.serialization.json)
    implementation(libs.coroutines.guava)
    implementation(libs.palette)
    implementation(libs.webkit)
    implementation(libs.androidx.browser)
    implementation(libs.jna) { artifact { type = "aar" } }
}
