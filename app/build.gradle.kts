import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

// Chiave di firma vera: fuori dal repo, in ~/cantacard-keys/keystore.properties (oppure nel file
// indicato dalla variabile d'ambiente CANTACARD_SIGNING) con storeFile, storePassword, keyAlias e
// keyPassword; storeFile può essere relativo alla cartella del file. Senza, la release viene
// firmata con la chiave di debug (solo per provarla in locale, mai da distribuire).
val signingFile: File = providers.environmentVariable("CANTACARD_SIGNING").orNull?.let(::File)
    ?: File(System.getProperty("user.home"), "cantacard-keys/keystore.properties")
val signing: Properties? = signingFile.takeIf { it.isFile }?.let { file ->
    Properties().apply { file.inputStream().use(::load) }
}

android {
    namespace = "dev.cantacard"
    compileSdk = 37

    defaultConfig {
        // Definitivo (scelto dall'utente): dopo la pubblicazione non si può più cambiare.
        applicationId = "io.github.loller111.cantacard"
        minSdk = 26
        targetSdk = 36
        versionCode = 27
        versionName = "0.4.16"
        // Test sull'emulatore (src/androidTest, workflow "Test sull'emulatore").
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        if (signing != null) {
            create("release") {
                fun value(name: String) = signing.getProperty(name)?.trim()?.takeIf { it.isNotEmpty() }
                    ?: throw GradleException("Manca \"$name\" in $signingFile")
                storeFile = signingFile.parentFile.resolve(value("storeFile"))
                storePassword = value("storePassword")
                keyAlias = value("keyAlias")
                keyPassword = value("keyPassword")
            }
        }
    }

    // Due varianti con lo stesso applicationId e la stessa firma (si passa dall'una all'altra senza
    // perdere i dati): "github" (APK delle GitHub Releases, con il controllo aggiornamenti) e
    // "play" (AAB per Google Play, che vieta alle app di aggiornarsi fuori dal Play Store).
    flavorDimensions += "store"
    productFlavors {
        create("github") {
            dimension = "store"
            buildConfigField("boolean", "UPDATE_CHECK", "true")
            buildConfigField("boolean", "SOURCE_LINK", "true")
        }
        create("play") {
            dimension = "store"
            buildConfigField("boolean", "UPDATE_CHECK", "false")
            // Nelle impostazioni la riga "Versione" non porta al repo GitHub (scelta dell'utente).
            buildConfigField("boolean", "SOURCE_LINK", "false")
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
            signingConfig = signingConfigs.findByName("release")
                ?: signingConfigs.getByName("debug").also {
                    logger.warn("CantaCard: chiave di firma non trovata ($signingFile), release firmata con la chiave di debug")
                }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    sourceSets {
        // Il catalogo negozi ha una sola sorgente, catalog/stores.json alla radice del repo:
        // finisce negli asset dell'APK ed è lo stesso file servito raw da GitHub.
        getByName("main") {
            assets.srcDir(rootProject.file("catalog"))
        }
    }

    androidResources {
        // Solo le lingue dell'interfaccia: elimina le traduzioni delle librerie.
        // Aggiungere qui ogni nuova lingua tradotta.
        localeFilters += listOf("it", "en")
    }

    // Niente blocco dipendenze cifrato di Google nell'APK.
    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }

    packaging {
        resources {
            excludes += listOf(
                "/META-INF/{AL2.0,LGPL2.1}",
                "/META-INF/*.version",
                "/META-INF/*.kotlin_module",
                "/kotlin/**",
                "/kotlin-tooling-metadata.json",
                "/DebugProbesKt.bin",
            )
        }
    }
}

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.androidx.profileinstaller)
    implementation(libs.zxing.core)
    implementation(libs.androidx.camera.camera2)
    implementation(libs.androidx.camera.lifecycle)
    implementation(libs.androidx.camera.compose)
    debugImplementation(libs.androidx.compose.ui.tooling)

    testImplementation(libs.junit)
    testImplementation(libs.org.json)

    // Solo per i test sull'emulatore: il manifest di prova va nelle build di debug, mai in release.
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
}

// CatalogJsonTest legge ../catalog/stores.json, che Gradle non vede tra gli input dei test: senza
// questa riga, con un catalogo cambiato i test venivano presi dalla cache (successo del 14/12/2026
// su main, catalogo versione 14 con tre icone scartate e build comunque verde).
tasks.withType<Test>().configureEach {
    inputs.file(rootProject.file("catalog/stores.json"))
        .withPropertyName("catalog")
        .withPathSensitivity(PathSensitivity.RELATIVE)
}
