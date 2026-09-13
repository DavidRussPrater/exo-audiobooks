import com.android.build.api.dsl.LibraryExtension
plugins {
    id("com.android.library")
}

extensions.configure<LibraryExtension> {
    namespace = "com.spatiumapps.exo.audiobooks.core.storage"
    compileSdk = 37

    defaultConfig {
        minSdk = 31
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    api(project(":core:model"))
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.documentfile)
    implementation(libs.androidx.media3.inspector)
    implementation(libs.kotlinx.coroutines.android)
    testImplementation(libs.junit)
    testImplementation(kotlin("test"))
}
