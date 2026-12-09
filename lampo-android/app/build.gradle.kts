import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

// Jar di Android per Robolectric, scaricati da Gradle (un configuration per versione,
// altrimenti Gradle ne terrebbe solo una).
val robolectricSdks = listOf("14-robolectric-10818077-i7", "15-robolectric-12650502-i7")
val robolectricConfigs = robolectricSdks.map { v ->
    configurations.create("robolectric_" + v.substringBefore('-')) { isTransitive = false }.also {
        dependencies.add(it.name, "org.robolectric:android-all-instrumented:$v")
    }
}
val robolectricDir = layout.buildDirectory.dir("robolectric-jars")
val robolectricJars = tasks.register<Copy>("robolectricJars") {
    robolectricConfigs.forEach { from(it) }
    into(robolectricDir)
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

android {
    namespace = "app.lampo"
    compileSdk = 36

    defaultConfig {
        applicationId = "app.lampo.reader"
        minSdk = 26
        targetSdk = 36
        versionCode = 2
        versionName = "1.1.0"
    }

    // Lingue dell'interfaccia (inglese predefinito + italiano).
    androidResources {
        localeFilters += listOf("en", "it")
        generateLocaleConfig = true
    }

    signingConfigs {
        // La chiave di caricamento per Google Play è letta da keystore.properties
        // (non versionato). Senza quel file la release usa la chiave di debug.
        val props = rootProject.file("keystore.properties")
        if (props.exists()) {
            val p = Properties().apply { props.inputStream().use { load(it) } }
            create("upload") {
                storeFile = rootProject.file(p.getProperty("storeFile"))
                storePassword = p.getProperty("storePassword")
                keyAlias = p.getProperty("keyAlias")
                keyPassword = p.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            signingConfig = signingConfigs.findByName("upload") ?: signingConfigs.getByName("debug")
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
    testOptions {
        unitTests.isIncludeAndroidResources = true
        unitTests.all { test ->
            // Robolectric usa il jar di Android scaricato da Gradle (funziona anche dietro proxy).
            test.dependsOn(robolectricJars)
            // Ogni classe in una JVM nuova: le finestre Compose di Robolectric non trapelano tra i test.
            test.forkEvery = 1
            // Screenshot per lo store: ./gradlew testDebugUnitTest -Pstore --tests 'app.lampo.store.*'
            if (project.hasProperty("store")) test.systemProperty("lampo.store", "true")
            test.systemProperty("robolectric.offline", "true")
            test.systemProperty("robolectric.dependency.dir", robolectricDir.get().asFile.absolutePath)
        }
    }
    packaging {
        resources.excludes += "/META-INF/{AL2.0,LGPL2.1}"
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2025.10.01")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.compose.ui:ui-tooling-preview")
    debugImplementation("androidx.compose.ui:ui-tooling")

    implementation("androidx.core:core-ktx:1.17.0")
    implementation("androidx.activity:activity-compose:1.11.0")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.9.4")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.9.4")
    implementation("androidx.navigation:navigation-compose:2.9.5")
    implementation("androidx.core:core-splashscreen:1.0.1")

    // Acquisto "Lampo Pro" (Google Play Billing)
    implementation("com.android.billingclient:billing-ktx:8.3.0")
    // Riconoscimento del testo nei PDF scansionati, sul dispositivo
    implementation("com.google.mlkit:text-recognition:16.0.1")

    // Estrazione testo da PDF ed EPUB
    implementation("com.tom-roush:pdfbox-android:2.0.27.0")
    implementation("org.jsoup:jsoup:1.18.3")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.14.1")
    testImplementation("androidx.test:core:1.6.1")
    testImplementation(composeBom)
    testImplementation("androidx.compose.ui:ui-test-junit4")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}
