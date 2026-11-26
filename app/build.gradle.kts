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
        versionCode = 1
        versionName = "1.0.0"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}
