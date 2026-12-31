import java.util.Properties

plugins {
    alias(libs.plugins.androidApplication)
    alias(libs.plugins.composeCompiler)
}

// Identifiants Firebase de l'app Android (publics par nature, comme google-services.json).
// À remplir dans androidApp/firebase.local.properties, ignoré par git ; vides, l'app tourne sans notifications.
val firebase = Properties().apply {
    listOf("firebase.properties", "firebase.local.properties")
        .map { project.file(it) }
        .filter { it.exists() }
        .forEach { file -> file.inputStream().use { load(it) } }
}
// Les variables d'environnement FIREBASE_* (CI de publication) l'emportent sur les fichiers ; vide = absent.
fun firebaseValue(key: String): String {
    val fromEnv = providers.environmentVariable("FIREBASE_" + key.uppercase()).orNull
    val value = fromEnv?.takeIf(String::isNotBlank) ?: firebase.getProperty(key).orEmpty()
    return "\"${value.trim()}\""
}

// La version, partagée avec iOS : elle s'écrit seulement dans iosApp/Version.xcconfig.
val sharedVersion =
    providers.fileContents(rootProject.layout.projectDirectory.file("iosApp/Version.xcconfig")).asText.map { text ->
        requireNotNull(Regex("""(?m)^MARKETING_VERSION *= *(\S+)""").find(text)) {
            "MARKETING_VERSION manque dans iosApp/Version.xcconfig."
        }.groupValues[1]
    }

android {
    namespace = "app.kiko.android"
    compileSdk {
        version = release(libs.versions.android.compileSdk.get().toInt()) {
            minorApiLevel = libs.versions.android.compileSdkMinor.get().toInt()
        }
    }

    defaultConfig {
        applicationId = "com.nirmata.ziko"
        minSdk = libs.versions.android.minSdk.get().toInt()
        targetSdk = libs.versions.android.targetSdk.get().toInt()
        // La CI de publication passe -Pkiko.versionCode (numéro de run, toujours croissant) et -Pkiko.versionName (tag).
        versionCode = providers.gradleProperty("kiko.versionCode").map(String::toInt).getOrElse(1)
        versionName = providers.gradleProperty("kiko.versionName").orElse(sharedVersion).get()
        buildConfigField("String", "FIREBASE_APP_ID", firebaseValue("app_id"))
        buildConfigField("String", "FIREBASE_API_KEY", firebaseValue("api_key"))
        buildConfigField("String", "FIREBASE_PROJECT_ID", firebaseValue("project_id"))
        buildConfigField("String", "FIREBASE_SENDER_ID", firebaseValue("sender_id"))
    }
    // Clé d'envoi Play (upload key) : fournie par la CI depuis les secrets de l'environnement GitHub,
    // jamais versionnée. Google re-signe ensuite l'app avec la clé de Play App Signing.
    val uploadKeystore = providers.environmentVariable("KIKO_UPLOAD_KEYSTORE")
    signingConfigs {
        if (uploadKeystore.isPresent) {
            create("upload") {
                storeFile = file(uploadKeystore.get())
                storePassword = providers.environmentVariable("KIKO_UPLOAD_KEYSTORE_PASSWORD").get()
                keyAlias = providers.environmentVariable("KIKO_UPLOAD_KEY_ALIAS").get()
                keyPassword = providers.environmentVariable("KIKO_UPLOAD_KEY_PASSWORD").get()
            }
        }
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
    buildTypes {
        getByName("release") {
            // R8 : retire le code inutilisé et rend la rétro-ingénierie plus coûteuse.
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfigs.findByName("upload")?.let { signingConfig = it }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    implementation(projects.composeApp)
    implementation(libs.androidx.activity.compose)
    implementation(libs.compose.ui)
    implementation(libs.androidx.core)
    implementation(libs.kotlinx.coroutines.android)
    // Notifications : FCM ; widgets de l'écran d'accueil : Glance.
    implementation(project.dependencies.platform(libs.firebase.bom))
    implementation(libs.firebase.messaging)
    implementation(libs.glance.appwidget)
    // Appels audio : LiveKit pour le son, Telecom pour que le téléphone sache qu'un appel est en cours.
    implementation(libs.livekit.android)
    implementation(libs.androidx.core.telecom)
    // Ziko Plus : Google Play Billing (le serveur vérifie chaque achat auprès de Google).
    implementation(libs.play.billing)
    // Sous-titres d'appel transcrits sur le téléphone, quand il sait le faire (sinon : Speechmatics).
    implementation(libs.mlkit.speech)
    debugImplementation(libs.compose.ui.tooling)
}
