plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.devtools.ksp")
    id("com.google.dagger.hilt.android")
}
android {
    namespace = "app.muse.mobile"
    compileSdk = 35
    defaultConfig {
        applicationId = "app.tumbers.player"
        minSdk = 26
        targetSdk = 35
        versionCode = 40
        versionName = "4.0"
    }
    buildFeatures { compose = true }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
        isCoreLibraryDesugaringEnabled = true
    }
    signingConfigs.getByName("debug") {
        val existing = rootProject.file("../.tools/debug.jks")
        if (existing.isFile) {
            storeFile = existing
            storePassword = "android"
            keyAlias = "debug"
            keyPassword = "android"
        }
    }
    packaging.resources.excludes += setOf("META-INF/DEPENDENCIES","META-INF/INDEX.LIST")
    testOptions.unitTests.isIncludeAndroidResources = true
}
dependencies {
    coreLibraryDesugaring("com.android.tools:desugar_jdk_libs:2.1.5")
    implementation(platform("androidx.compose:compose-bom:2025.04.01"))
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material:material-icons-core")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-ktx:2.8.7")
    implementation("androidx.palette:palette-ktx:1.0.0")
    implementation("io.coil-kt:coil-compose:2.7.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")
    implementation("com.google.dagger:hilt-android:2.56.2")
    ksp("com.google.dagger:hilt-compiler:2.56.2")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("androidx.datastore:datastore-preferences:1.1.7")
    implementation(project(":pipe"))
    listOf("exoplayer", "exoplayer-hls", "exoplayer-dash", "session", "datasource-okhttp").forEach {
        implementation("androidx.media3:media3-$it:1.6.1")
    }
    testImplementation("junit:junit:4.13.2")
    // UI smoke tests: whole app rendered on JVM via Robolectric
    testImplementation(platform("androidx.compose:compose-bom:2025.04.01"))
    testImplementation("androidx.compose.ui:ui-test-junit4")
    testImplementation("org.robolectric:robolectric:4.14.1")
    testImplementation("androidx.test:core:1.6.1")
    debugImplementation(platform("androidx.compose:compose-bom:2025.04.01"))
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}



tasks.withType<Test>().configureEach {
    systemProperty("live", providers.gradleProperty("live").getOrElse("false"))
    testLogging { showStandardStreams=true }
}



