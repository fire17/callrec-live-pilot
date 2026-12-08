plugins { id("com.android.application"); id("org.jetbrains.kotlin.android") }
kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }
android {
    namespace = "com.fire17.callrec.livepilot"
    compileSdk = 35
    defaultConfig {
        applicationId = "com.fire17.callrec.livepilot"
        minSdk = 29; targetSdk = 35
        versionCode = 1; versionName = "0.1.0-probe"
    }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    buildTypes { getByName("release") { isMinifyEnabled = false } }
    testOptions { unitTests.isReturnDefaultValues = true }
}
tasks.withType<Test>().configureEach { systemProperty("pilot.project", projectDir.absolutePath) }
dependencies { testImplementation("junit:junit:4.13.2") }
