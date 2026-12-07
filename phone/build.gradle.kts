import org.jetbrains.kotlin.gradle.dsl.JvmTarget

// Clairine pour téléphone et tablette : mêmes sources, même Claire, même Gaming Hub que la TV,
// avec une interface tactile et un mode lanceur (écran d'accueil Android).
plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "com.lionne.clairine.phone"
    compileSdk = libs.versions.compileSdk.get().toInt()

    defaultConfig {
        applicationId = "com.lionne.clairine.phone"
        minSdk = libs.versions.minSdk.get().toInt()
        targetSdk = libs.versions.targetSdk.get().toInt()
        versionCode = 1
        versionName = "1.0.0-alpha"
    }

    // Même catalogue de démonstration et même sources.json que la TV : un seul exemplaire dans le dépôt.
    sourceSets["main"].assets.srcDir(rootProject.file("app/src/main/assets"))

    // Signature : même clé que la TV et la télécommande quand elle est fournie (secrets GitHub).
    val keystoreFile = System.getenv("LIONNE_KEYSTORE_FILE")
    if (keystoreFile != null) {
        signingConfigs {
            create("release") {
                storeFile = file(keystoreFile)
                storePassword = System.getenv("LIONNE_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("LIONNE_KEY_ALIAS")
                keyPassword = System.getenv("LIONNE_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        debug {
            if (keystoreFile != null) signingConfig = signingConfigs.getByName("release")
        }
        release {
            if (keystoreFile != null) signingConfig = signingConfigs.getByName("release")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
    }

    lint {
        checkDependencies = true
        abortOnError = true
        warningsAsErrors = false
        disable += setOf("GradleDependency", "AndroidGradlePluginVersion", "NewerVersionAvailable", "OldTargetApi")
        textReport = true
        textOutput = file("stdout")
    }
}

kotlin {
    compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
}

dependencies {
    // Socle partagé avec la TV
    implementation(project(":core:data"))
    implementation(project(":core:storage"))
    implementation(project(":core:playback"))
    implementation(project(":core:designsystem"))
    implementation(project(":core:apps"))
    implementation(project(":core:assistant"))

    // Sources de contenu : les mêmes formats que la TV (voir PhoneContainer).
    implementation(project(":source:jsoncatalog"))
    implementation(project(":source:m3u"))
    implementation(project(":source:xmltv"))

    // Moteur de l'interface V4 (espaces, cartes, Claire, réglages), présenté ici au doigt.
    implementation(project(":feature:hub"))

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.kotlinx.coroutines.android)

    // Images (logos, affiches) : chargement réseau et cache disque borné.
    implementation(libs.coil.compose)
    implementation(libs.coil.network.okhttp)

    testImplementation(libs.junit)
}
