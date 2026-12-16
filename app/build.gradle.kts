plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    // AGP 9.x: kotlin.android не нужен — Kotlin встроен
}

android {
    namespace = "org.example.navigator"
    compileSdk = 37

    defaultConfig {
        applicationId = "org.example.navigator"
        minSdk = 26
        targetSdk = 35
        versionCode = 2
        versionName = "2.0-elite"
    }

    buildTypes {
        debug {
            isMinifyEnabled = false
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            signingConfig = signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
        isCoreLibraryDesugaringEnabled = true
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    packaging {
        resources.excludes += setOf(
            "/META-INF/{AL2.0,LGPL2.1}",
            "/META-INF/DEPENDENCIES",
            "/META-INF/LICENSE*",
            "/META-INF/NOTICE*",
            "META-INF/versions/9/OSGI-INF/MANIFEST.MF"
        )
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
        freeCompilerArgs.addAll(
            "-opt-in=kotlin.RequiresOptIn",
            "-opt-in=androidx.compose.material3.ExperimentalMaterial3Api",
            "-opt-in=androidx.compose.material3.ExperimentalMaterial3ExpressiveApi",
        )
    }
}

dependencies {
    implementation("androidx.lifecycle:lifecycle-process:2.8.7")
    // Core
    implementation(libs.core.ktx)
    implementation(libs.activity.compose)
    implementation(libs.lifecycle.runtime.ktx)
    implementation(libs.lifecycle.runtime.compose)
    implementation(libs.lifecycle.viewmodel.compose)

    // Compose + M3E 1.5.0-beta01 (самый новый)
    implementation(platform(libs.compose.bom))
    // ═══ M3E 1.5.0-alpha10 ═══
    implementation("androidx.compose.material3:material3:1.5.0-alpha10")
    implementation("androidx.compose.ui:ui:1.12.0")
    implementation("androidx.compose.ui:ui-graphics:1.12.0")
    implementation("androidx.compose.material:material-icons-extended:1.7.8")

    debugImplementation(libs.compose.tooling)

    // Android Auto
    implementation(libs.car.app)
    implementation(libs.car.app.projected)

    // Карты
    implementation(libs.maplibre)

    // Сеть
    implementation(libs.ktor.client.core)
    implementation(libs.ktor.client.okhttp)
    implementation(libs.ktor.client.content.negotiation)
    implementation(libs.ktor.serialization.json)

    // Сериализация
    implementation(libs.kotlinx.serialization)
    implementation(libs.coroutines.android)

    // Картинки
    implementation(libs.coil.compose)
    implementation(libs.coil.network.okhttp)

    // Разрешения
    implementation(libs.accompanist.permissions)

    // Baseline Profile
    implementation(libs.profileinstaller)

    // Локальные JAR
    implementation(fileTree(mapOf("dir" to "libs", "include" to listOf("*.jar"))))

    // Desugaring
    coreLibraryDesugaring("com.android.tools:desugar_jdk_libs:2.1.4")
}