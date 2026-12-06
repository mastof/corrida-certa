import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

/*
 * Endereço do servidor da versão de teste: fica fora do Git (o repositório é
 * público). Vem de -PapiTeste=https://... ou de "api.teste=https://..." no
 * android/local.properties.
 */
// no script do Gradle, "apply {}" é do Project e "java" é a extensão: por isso "also" e o import
val locais = Properties().also { p ->
    rootProject.file("local.properties").takeIf { it.exists() }?.inputStream()?.use { p.load(it) }
}
val apiTeste: String = (findProperty("apiTeste") as String?) ?: locais.getProperty("api.teste") ?: "https://api.exemplo.invalid"

android {
    namespace = "app.corridacerta"
    // Compose 2026.12 exige compilar contra 37.1 ou mais nova.
    compileSdk {
        version = release(37) { minorApiLevel = 2 }
    }

    defaultConfig {
        applicationId = "app.corridacerta"
        minSdk = 26
        targetSdk = 37
        versionCode = 1
        versionName = "0.1.0"
        // HTTP sem TLS só no build beta do emulador (-PbetaEmulador); o debug usa xml/rede_debug
        manifestPlaceholders["textoAberto"] = "false"
    }

    buildTypes {
        debug {
            // Emulador do Android enxerga o computador em 10.0.2.2 (backend local na porta 3000).
            buildConfigField("String", "API_URL", "\"http://10.0.2.2:3000\"")
            buildConfigField("boolean", "TESTE", "false")
        }
        release {
            // Definido quando a hospedagem for escolhida (ESCOPO.md, questão 2).
            buildConfigField("String", "API_URL", "\"https://api.exemplo.invalid\"")
            buildConfigField("boolean", "TESTE", "false")
            isMinifyEnabled = false
        }
        // APK para amigos validarem (instala ao lado da versão da loja): Pro
        // liberado, captura das telas ligada, simulador de oferta. Assinado com
        // a chave de debug: não serve para a Play Store.
        create("beta") {
            initWith(getByName("release"))
            applicationIdSuffix = ".teste"
            versionNameSuffix = "-teste"
            signingConfig = signingConfigs.getByName("debug")
            buildConfigField("String", "API_URL", "\"$apiTeste\"")
            buildConfigField("boolean", "TESTE", "true")
            // só processadores de celular (ARM): o APK cai de ~100 MB para ~55 MB.
            // -PbetaEmulador inclui o x86_64, para instalar no emulador.
            ndk {
                abiFilters += listOf("arm64-v8a", "armeabi-v7a")
                if (findProperty("betaEmulador") != null) abiFilters += "x86_64"
            }
            if (findProperty("betaEmulador") != null) manifestPlaceholders["textoAberto"] = "true"
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.foundation)
    implementation(libs.compose.ui.tooling.preview)
    debugImplementation(libs.compose.ui.tooling)

    implementation(libs.maplibre)
    implementation(libs.mlkit.texto)
    implementation(libs.billing)
    implementation(libs.androidx.work)
    implementation(libs.androidx.exifinterface)
    implementation(libs.okhttp)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.coroutines.android)

    testImplementation(libs.junit)
    testImplementation(libs.okhttp.mockwebserver)
    testImplementation(libs.kotlinx.coroutines.test)
}
