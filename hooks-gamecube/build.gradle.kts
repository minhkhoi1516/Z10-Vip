plugins {
    alias(libs.plugins.androidLibrary)
}

android {
    namespace = "com.z10cam.hooks.gamecube"
    compileSdk {
        version = release(37) {
            minorApiLevel = 2
        }
    }

    defaultConfig {
        minSdk = 33
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    implementation(project(":core"))
    compileOnly(libs.libxposed.api)
    implementation(libs.kotlinx.serialization.json)
}
