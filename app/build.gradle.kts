import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("app.cash.paparazzi")
}

// The release keystore and its password live outside the repo: signing.properties (git-ignored) names the keystore, its alias and the
// file that holds the password (a .properties file with storePassword=..., or the bare password), or the environment does
// (HALLOW_NAS_STORE, HALLOW_NAS_STORE_PASSWORD).
val signing = Properties().apply {
    val f = rootProject.file("signing.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}
fun storePassword(): String? = signing.getProperty("storePasswordFile")?.let { path ->
    val text = file(path).readText()
    Properties().apply { load(text.reader()) }.getProperty("storePassword") ?: text.trim()
} ?: System.getenv("HALLOW_NAS_STORE_PASSWORD")

android {
    namespace = "com.hallow.nas"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.hallow.nas"
        minSdk = 28
        targetSdk = 35
        versionCode = 6
        versionName = "1.5"
    }

    signingConfigs {
        create("release") {
            val store = signing.getProperty("storeFile") ?: System.getenv("HALLOW_NAS_STORE")
            if (store != null) {
                storeFile = file(store)
                storePassword = storePassword()
                keyAlias = signing.getProperty("keyAlias") ?: "hallow-nas"
                keyPassword = storePassword
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            if (signingConfigs.getByName("release").storeFile != null) signingConfig = signingConfigs.getByName("release")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures { compose = true; buildConfig = true }
    packaging { resources.excludes += setOf("/META-INF/{AL2.0,LGPL2.1}", "/META-INF/*.version") }
    testOptions {
        unitTests.all {
            it.maxHeapSize = "3g"
            // the signing cross check: Node (the agent's own verify function when C:\Users\<you>\HallowNAS\agent has one, else a reference
            // verifier written to the contract). Skipped when Node isn't there.
            it.systemProperty("hallow.nas.node", System.getenv("HALLOW_NAS_TEST_NODE") ?: "node")
            it.systemProperty("hallow.nas.agent", System.getenv("HALLOW_NAS_TEST_AGENT") ?: rootProject.file("../HallowNAS/agent").absolutePath)
        }
    }
    dependenciesInfo { includeInApk = false; includeInBundle = false }
}

dependencies {
    val bom = platform("androidx.compose:compose-bom:2025.02.00")
    implementation(bom)
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.10.0")
    // unlock with fingerprint / face / the phone's PIN before anything is shown
    implementation("androidx.fragment:fragment-ktx:1.8.6")
    implementation("androidx.biometric:biometric:1.1.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.lifecycle:lifecycle-process:2.8.7")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    // the alerts check every 30 minutes (battery friendly) - no Google services
    implementation("androidx.work:work-runtime-ktx:2.10.0")
    // 1.3: installs the app's baseline profile (src/main/baseline-prof.txt) so Android compiles the startup code ahead of time after
    // every install or update - already in the build through Compose, named here so it stays
    implementation("androidx.profileinstaller:profileinstaller:1.4.0")
    debugImplementation("androidx.compose.ui:ui-tooling")
    testImplementation("junit:junit:4.13.2")
}
