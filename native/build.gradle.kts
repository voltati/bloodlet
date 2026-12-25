plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

val emulator = providers.gradleProperty("benchX86").orNull == "true"
val tests = tasks.register<Sync>("copySharedTests") {
    from("../app/src/androidTest/java") {
        include("**/BenchmarkTest.kt","**/RecognizerTest.kt","**/AudioTest.kt","**/EditorFixture.java")
    }
    into(layout.buildDirectory.dir("sharedTests"))
}
android {
    namespace = "it.goccia.voce"
    compileSdk = 35
    defaultConfig {
        applicationId = "it.goccia.voce"
        minSdk = 28
        targetSdk = 35
        versionCode = 11
        versionName = "1.0.2"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        ndk { abiFilters += if (emulator) "x86_64" else "arm64-v8a" }
    }
    sourceSets["androidTest"].apply {
        manifest.srcFile("../app/src/androidTest/AndroidManifest.xml")
        java.srcDir(layout.buildDirectory.dir("sharedTests"))
        assets.srcDir("../app/src/androidTest/assets")
    }
    sourceSets["main"].apply {
        manifest.srcFile("../app/src/main/AndroidManifest.xml")
        res.srcDir("../app/src/main/res")
        res.srcDir("res")
        assets.srcDir("../app/src/main/assets")
        java.srcDir("platform")
    }
    for (variant in listOf("debug","release")) {
        sourceSets[variant].manifest.srcFile("themes-manifest.xml")
    }
    androidResources { noCompress += "onnx" }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}
val output = layout.buildDirectory.dir(if (emulator) "blood-x86" else "blood-arm")
val compileBlood = tasks.register<Exec>("compileBlood") {
    val pinned = File(System.getProperty("user.home"), ".blood/toolchains/v0.0.19/blood")
    val blood = providers.environmentVariable("BLOOD").orNull?.takeIf { it.isNotBlank() }
        ?: if (pinned.canExecute()) pinned.absolutePath else "blood"
    val target = if (emulator) "bench-x86" else "arm"
    workingDir(rootProject.file("audio/tool"))
    inputs.property("target", target)
    inputs.property("blood", blood)
    inputs.property("hostCompiler", providers.environmentVariable("BLOOD_CC").orElse(""))
    inputs.property("ndk", providers.environmentVariable("ANDROID_NDK_HOME").orElse(""))
    inputs.property("sdk", providers.environmentVariable("ANDROID_HOME").orElse(""))
    inputs.files(fileTree(rootProject.file("audio")) {
            include("*.blood", "tool/*.blood")
            if (emulator) include("retarget/*.blood", "vector/*.blood")
        },
        fileTree(project.file("src")) { include("*.blood") }, fileTree(project.file("bridge")) { include("*.blood") })
    outputs.dir(output.map { it.dir("jni") })
    outputs.files(output.map { it.file("audio.h") }, output.map { it.file("jni.h") })
    if (emulator) outputs.files(output.map { it.file("retarget") }, output.map { it.file("compat.o") })
    environment("BLOOD", blood)
    commandLine(blood, "run", "--release", "--", layout.buildDirectory.get().asFile.absolutePath, target)
}
android.sourceSets[if (emulator) "debug" else "main"].jniLibs.srcDir(output.map { it.dir("jni") })
tasks.named("preBuild").configure { dependsOn(compileBlood,tests) }
if (emulator) tasks.matching { it.name=="preReleaseBuild" }.configureEach { doFirst { error("x86_64 is for debug benchmarks only") } }
dependencies {
    implementation(files("../app/libs/sherpa.aar"))
    androidTestImplementation("androidx.test:runner:1.6.2")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
}
