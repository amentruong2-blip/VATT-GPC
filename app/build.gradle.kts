import java.io.File
import java.net.URI
import java.security.MessageDigest

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

val sherpaOnnxAarFile = layout.projectDirectory
    .file("libs/sherpa-onnx-static-link-onnxruntime-2.0.4.aar")
    .asFile
val sherpaOnnxAarUrl =
    "https://github.com/k2-fsa/sherpa-onnx/releases/download/v2.0.4/sherpa-onnx-static-link-onnxruntime-2.0.4.aar"
val sherpaOnnxAarSha256 =
    "0a8a733aeec4da28f0a22375606ee1c7d8b9c7125babd707a9a0d4e3a3975087"

fun sha256(file: File): String {
    val digest = MessageDigest.getInstance("SHA-256")
    file.inputStream().use { input ->
        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
        while (true) {
            val read = input.read(buffer)
            if (read < 0) break
            if (read > 0) digest.update(buffer, 0, read)
        }
    }
    return digest.digest().joinToString("") { byte -> "%02x".format(byte) }
}

val downloadSherpaOnnxAar by tasks.registering {
    description = "Downloads and verifies the Sherpa-ONNX Android AAR."
    outputs.file(sherpaOnnxAarFile)
    outputs.upToDateWhen {
        sherpaOnnxAarFile.isFile && sha256(sherpaOnnxAarFile) == sherpaOnnxAarSha256
    }
    doLast {
        if (sherpaOnnxAarFile.isFile && sha256(sherpaOnnxAarFile) == sherpaOnnxAarSha256) {
            return@doLast
        }
        val parent = sherpaOnnxAarFile.parentFile
        if (!parent.exists() && !parent.mkdirs()) {
            throw GradleException("Could not create directory: ${parent.absolutePath}")
        }
        val temporaryFile = File(parent, sherpaOnnxAarFile.name + ".download")
        try {
            URI(sherpaOnnxAarUrl).toURL().openStream().use { input ->
                temporaryFile.outputStream().use { output -> input.copyTo(output) }
            }
            val actualSha256 = sha256(temporaryFile)
            if (actualSha256 != sherpaOnnxAarSha256) {
                throw GradleException(
                    "Sherpa-ONNX AAR SHA-256 mismatch. Expected " +
                        "$sherpaOnnxAarSha256 but got $actualSha256 from $sherpaOnnxAarUrl"
                )
            }
            if (sherpaOnnxAarFile.exists() && !sherpaOnnxAarFile.delete()) {
                throw GradleException("Could not replace: ${sherpaOnnxAarFile.absolutePath}")
            }
            if (!temporaryFile.renameTo(sherpaOnnxAarFile)) {
                temporaryFile.copyTo(sherpaOnnxAarFile, overwrite = true)
                temporaryFile.delete()
            }
        } catch (error: Exception) {
            temporaryFile.delete()
            if (error is GradleException) throw error
            throw GradleException(
                "Could not download Sherpa-ONNX AAR from $sherpaOnnxAarUrl: ${error.message}",
                error
            )
        }
    }
}

tasks.named("preBuild") {
    dependsOn(downloadSherpaOnnxAar)
}

android {
    namespace = "com.vatt.gpc"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.vatt.gpc"
        minSdk = 26
        targetSdk = 35
        versionCode = (findProperty("versionCode") as String?)?.toIntOrNull() ?: System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull() ?: 170
        versionName = (findProperty("versionName") as String?)?.takeIf { it.isNotBlank() } ?: "1.0.${System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull() ?: 170}"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        ndk {
            abiFilters.add("arm64-v8a")
        }
    }

    signingConfigs { create("release") { val ksPath = System.getenv("RELEASE_KEYSTORE_PATH"); if (!ksPath.isNullOrBlank()) { storeFile = file(ksPath); storePassword = System.getenv("RELEASE_STORE_PASSWORD"); keyAlias = System.getenv("RELEASE_KEY_ALIAS"); keyPassword = System.getenv("RELEASE_KEY_PASSWORD") } } }; buildTypes { getByName("release") { if (!System.getenv("RELEASE_KEYSTORE_PATH").isNullOrBlank()) signingConfig = signingConfigs.getByName("release") } }; buildFeatures {
        compose = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }
}

dependencies {
    implementation(files(sherpaOnnxAarFile))
    implementation("org.apache.commons:commons-compress:1.26.2")
    implementation("androidx.activity:activity-compose:1.9.2")
    implementation(platform("androidx.compose:compose-bom:2024.09.00"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.media3:media3-common:1.5.1")
    implementation("androidx.media3:media3-transformer:1.5.1")
    implementation("androidx.media3:media3-effect:1.5.1")
    testImplementation("junit:junit:4.13.2"); testImplementation("org.json:json:20240303"); androidTestImplementation("androidx.test:runner:1.6.2"); androidTestImplementation("androidx.test:core:1.6.1"); androidTestImplementation("androidx.test.ext:junit:1.2.1"); androidTestImplementation("androidx.test.espresso:espresso-core:3.6.1")
}
