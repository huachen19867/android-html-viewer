plugins {
    id("com.android.application")
}
android {
    namespace = "io.github.huachen19867.htmlviewer"
    compileSdk = 35

    defaultConfig {
        applicationId = namespace!!
        minSdk = 26
        targetSdk = 35
        versionCode = 2
        versionName = "1.0.1"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}
