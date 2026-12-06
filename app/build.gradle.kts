plugins { id("com.android.application"); id("org.jetbrains.kotlin.android") }
val vc = (project.findProperty("verCode") as String?)?.toIntOrNull() ?: 1
android {
    namespace = "com.me.overlay"
    compileSdk = 34
    defaultConfig { applicationId = "com.me.overlay"; minSdk = 26; targetSdk = 34; versionCode = vc; versionName = "1.$vc" }
    signingConfigs {
        create("rel") {
            val ks = System.getenv("KS_FILE")
            if (ks != null) { storeFile = file(ks); storeType = "pkcs12"; storePassword = System.getenv("KS_PASS"); keyAlias = System.getenv("KS_ALIAS"); keyPassword = System.getenv("KS_PASS") }
        }
    }
    buildTypes { release { signingConfig = signingConfigs.getByName("rel") } }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    kotlinOptions { jvmTarget = "17" }
}
dependencies { implementation("androidx.core:core-ktx:1.13.1") }
