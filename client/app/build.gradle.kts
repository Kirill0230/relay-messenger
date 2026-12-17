import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("com.android.application") version "8.7.2"
    kotlin("multiplatform") version "2.2.21"
    kotlin("plugin.compose") version "2.2.21"
    kotlin("plugin.serialization") version "2.2.21"
    id("org.jetbrains.compose") version "1.8.2"
}

val calfUi = "com.mohamedrejeb.calf:calf-ui:0.8.0"

kotlin {
    jvmToolchain(21)
    androidTarget {
        compilerOptions.jvmTarget.set(JvmTarget.JVM_17)
    }
    listOf(iosArm64(), iosSimulatorArm64(), iosX64()).forEach {
        it.binaries.framework {
            baseName = "RelayClient"
            isStatic = true
            export(calfUi)
        }
    }

    sourceSets {
        commonMain.dependencies {
            api(calfUi)
            implementation(compose.foundation)
            implementation(compose.material3)
            implementation(compose.ui)
            implementation("org.jetbrains.kotlinx:kotlinx-datetime:0.6.0")
            implementation("io.ktor:ktor-client-core:3.1.3")
            implementation("io.ktor:ktor-client-content-negotiation:3.1.3")
            implementation("io.ktor:ktor-serialization-kotlinx-json:3.1.3")
        }
        androidMain.dependencies {
            implementation("androidx.activity:activity-compose:1.10.1")
            implementation("io.ktor:ktor-client-okhttp:3.1.3")
        }
        iosMain.dependencies {
            implementation("io.ktor:ktor-client-darwin:3.1.3")
        }
    }
}

android {
    namespace = "relay.mobile"
    compileSdk = 35

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    defaultConfig {
        applicationId = "relay.mobile"
        minSdk = 24
        targetSdk = 35
        manifestPlaceholders["relayUsersUrl"] = providers.gradleProperty("relayUsersUrl").getOrElse("http://10.0.2.2:8081")
        manifestPlaceholders["relayChatsUrl"] = providers.gradleProperty("relayChatsUrl").getOrElse("http://10.0.2.2:8080")
    }
}
