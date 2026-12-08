plugins {
    id("com.android.application") version "8.9.2" apply false
    id("org.jetbrains.kotlin.android") version "2.3.10" apply false
}
// Keep artifacts outside shared app/build autoship watch paths.
allprojects { layout.buildDirectory.set(rootProject.layout.projectDirectory.dir("out/${project.name}")) }
