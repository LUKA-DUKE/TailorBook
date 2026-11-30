import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
    alias(libs.plugins.room)
}

android {
    namespace = "com.tailorbook.app"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.tailorbook.app"
        minSdk = 26
        targetSdk = 35
        // Each GitHub build gets a higher number so phones accept it as an update.
        val build = System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull() ?: 1
        versionCode = build
        versionName = "1.0.$build-beta"
        vectorDrawables { useSupportLibrary = true }
        // English only until translations are added (add "yo", "ig", "ha", "pcm" later). Keeps the APK small.
        resourceConfigurations += listOf("en")
    }

    signingConfigs {
        // Fill keystore.properties (see README). If it is missing, release builds use the debug key.
        val propsFile = rootProject.file("keystore.properties")
        if (propsFile.exists()) {
            val props = Properties().apply { propsFile.inputStream().use { load(it) } }
            create("release") {
                storeFile = rootProject.file(props.getProperty("storeFile"))
                storePassword = props.getProperty("storePassword")
                keyAlias = props.getProperty("keyAlias")
                keyPassword = props.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.findByName("release") ?: signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    packaging {
        resources.excludes += setOf("/META-INF/{AL2.0,LGPL2.1}", "DebugProbesKt.bin")
    }
}

// Room keeps a copy of each database version's layout here, for safe future migrations.
room {
    schemaDirectory("$projectDir/schemas")
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.fragment.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons)
    debugImplementation(libs.androidx.compose.ui.tooling)

    implementation(libs.androidx.navigation.compose)

    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
    implementation(libs.androidx.hilt.navigation.compose)
    implementation(libs.androidx.hilt.work)
    ksp(libs.androidx.hilt.compiler)

    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)

    implementation(libs.androidx.datastore.preferences)
    implementation(libs.androidx.work.runtime.ktx)
    implementation(libs.androidx.biometric)
    implementation(libs.androidx.documentfile)
    implementation(libs.androidx.exifinterface)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    // Real org.json for JVM tests (Android's copy is a stub in unit tests).
    testImplementation(libs.org.json)
}

// ---------------------------------------------------------------------------
// OFFLINE GUARD: fail the build if any library sneaks INTERNET into the app.
// ---------------------------------------------------------------------------
tasks.register("verifyNoInternetPermission") {
    doLast {
        val manifests = fileTree(layout.buildDirectory.dir("intermediates/merged_manifests")) {
            include("**/AndroidManifest.xml")
        }.files + fileTree(layout.buildDirectory.dir("intermediates/merged_manifest")) {
            include("**/AndroidManifest.xml")
        }.files
        if (manifests.isEmpty()) throw GradleException("No merged manifest found. Run a build first.")
        manifests.forEach { f ->
            if (f.readText().contains("android.permission.INTERNET")) {
                throw GradleException("INTERNET permission found in ${f.path}. The app must stay offline.")
            }
        }
        println("Offline check passed: no INTERNET permission in ${manifests.size} merged manifest(s).")
    }
}
afterEvaluate {
    listOf("processDebugMainManifest", "processReleaseMainManifest").forEach { name ->
        tasks.findByName(name)?.finalizedBy("verifyNoInternetPermission")
    }
}
