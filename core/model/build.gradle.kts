import com.android.build.api.dsl.LibraryExtension
plugins {
    id("com.android.library")
}

extensions.configure<LibraryExtension> {
    namespace = "com.spatiumapps.exo.audiobooks.core.model"
    compileSdk = 37

    defaultConfig {
        minSdk = 31
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}
