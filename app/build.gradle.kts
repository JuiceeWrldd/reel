import java.net.URI
import java.security.MessageDigest
import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

/**
 * yt-dlp que se incluye en la app para el primer uso. La librería trae uno de 2025 que ya no
 * funciona con Instagram; este lo reemplaza (mismo nombre de recurso: raw/ytdlp).
 * Se baja SOLO del GitHub oficial de yt-dlp, con versión fija, y se comprueba su huella SHA-256
 * (publicada en el archivo SHA2-256SUMS de esa versión). Si no coincide, la compilación se detiene.
 * Para cambiar de versión: actualizar ambos valores.
 */
val ytdlpVersion = "2026.10.26"
val ytdlpSha256 = "e51e69e89489f199530f13d32a4342da3ddb2cf34842f364603a066db05afbf3"

abstract class BajarYtdlp : DefaultTask() {
    @get:Input abstract val version: Property<String>
    @get:Input abstract val sha256: Property<String>
    @get:OutputDirectory abstract val salida: DirectoryProperty

    @TaskAction
    fun bajar() {
        val url = "https://github.com/yt-dlp/yt-dlp/releases/download/${version.get()}/yt-dlp"
        val datos = URI(url).toURL().openStream().use { it.readBytes() }
        val huella = MessageDigest.getInstance("SHA-256").digest(datos).joinToString("") { "%02x".format(it) }
        if (huella != sha256.get()) {
            throw GradleException("yt-dlp ${version.get()}: la huella SHA-256 no coincide ($huella). Compilación detenida.")
        }
        val destino = salida.get().file("raw/ytdlp").asFile
        destino.parentFile.mkdirs()
        destino.writeBytes(datos)
    }
}

val bajarYtdlp = tasks.register<BajarYtdlp>("bajarYtdlp") {
    version.set(ytdlpVersion)
    sha256.set(ytdlpSha256)
    salida.set(layout.buildDirectory.dir("generated/ytdlp"))
}

androidComponents {
    onVariants { variante ->
        variante.sources.res?.addGeneratedSourceDirectory(bajarYtdlp, BajarYtdlp::salida)
    }
}

// La clave de firma y sus contraseñas viven fuera del código, en keystore.properties.
val firma = Properties().apply {
    val f = rootProject.file("keystore.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}

android {
    namespace = "com.reel.personal"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.reel.personal"
        minSdk = 29
        targetSdk = 37
        versionCode = 2
        versionName = "1.1"

        ndk {
            // El Galaxy S22 Ultra es arm64. Con -Pemulador se compila solo x86_64, para probar en el PC.
            abiFilters += if (project.hasProperty("emulador")) "x86_64" else "arm64-v8a"
        }
    }

    signingConfigs {
        if (firma.containsKey("storeFile")) {
            create("release") {
                storeFile = rootProject.file(firma.getProperty("storeFile"))
                storePassword = firma.getProperty("storePassword")
                keyAlias = firma.getProperty("keyAlias")
                keyPassword = firma.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            // R8: quita el código y los recursos que la app no usa. Las reglas para lo que se
            // usa por reflexión (motor de descarga, Jackson) están en proguard-rules.pro.
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.findByName("release")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
    }

    packaging {
        // El motor (Python y QuickJS) se ejecuta desde la carpeta de librerías nativas:
        // deben instalarse descomprimidas. (Reel ya no incluye FFmpeg.)
        jniLibs.useLegacyPackaging = true
    }
}

dependencies {
    // Interfaz (Google, oficial)
    implementation(platform("androidx.compose:compose-bom:2026.09.00"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.13.0")
    implementation("androidx.core:core-ktx:1.19.1")

    // Motor de descarga: yt-dlp dentro del celular (Maven Central).
    // Sin FFmpeg: video y audio se unen con MediaMuxer, que ya viene en Android.
    implementation("io.github.junkfood02.youtubedl-android:library:0.18.1")

    // El motor trae versiones antiguas de estas librerías auxiliares: se fuerzan las actuales.
    constraints {
        implementation("com.fasterxml.jackson.core:jackson-databind:2.23.0")
        implementation("com.fasterxml.jackson.core:jackson-annotations:2.23")
        implementation("commons-io:commons-io:2.22.0")
    }
}
