plugins { id("com.android.application"); id("org.jetbrains.kotlin.android") }
kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }
android {
    namespace = "com.fire17.callrec.livepilot"
    compileSdk = 35
    defaultConfig {
        applicationId = "com.fire17.callrec.livepilot"
        minSdk = 29; targetSdk = 35
        versionCode = 3; versionName = "0.2.1-live11"
        ndk { abiFilters += "arm64-v8a" }
    }
    buildFeatures { buildConfig = true }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    val pilotStore = System.getenv("PILOT_SIGNING_STORE_FILE")
    val pilotPassword = System.getenv("PILOT_SIGNING_PASSWORD")
    signingConfigs {
        if (!pilotStore.isNullOrBlank() && !pilotPassword.isNullOrBlank()) create("pilot") {
            storeFile = file(pilotStore); storePassword = pilotPassword
            keyAlias = "pilot"; keyPassword = pilotPassword; storeType = "PKCS12"
        }
    }
    buildTypes {
        getByName("release") {
            isMinifyEnabled = false
            signingConfigs.findByName("pilot")?.let { signingConfig = it }
        }
    }
    testOptions { unitTests.isReturnDefaultValues = true }
    packaging.resources.excludes += setOf("/META-INF/{AL2.0,LGPL2.1}", "/win32-x86-64/**", "/win32-x86/**", "/darwin-aarch64/**", "/darwin-x86-64/**", "/darwin/**", "/linux-x86-64/**", "/linux-aarch64/**", "/linux-arm/**")
}
tasks.withType<Test>().configureEach { systemProperty("pilot.project", projectDir.absolutePath) }
dependencies {
    implementation("computer.iroh:iroh-android:1.1.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    testImplementation("junit:junit:4.13.2")
}
