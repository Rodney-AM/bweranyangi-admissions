import org.jetbrains.compose.desktop.application.dsl.TargetFormat
import org.jetbrains.kotlin.gradle.ExperimentalWasmDsl
import org.jetbrains.kotlin.gradle.targets.js.webpack.KotlinWebpackConfig

plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
}

val enableIos = providers.gradleProperty("bweras.enableIos").orNull == "true"

kotlin {
    jvmToolchain(21)

    jvm("desktop")

    @OptIn(ExperimentalWasmDsl::class)
    wasmJs {
        browser {
            commonWebpackConfig {
                outputFileName = "portal.js"
                // The Ktor server already uses 8080 (normally the server hosts this app at /portal)
                devServer = (devServer ?: KotlinWebpackConfig.DevServer()).apply { port = 8081 }
            }
        }
        binaries.executable()
    }

    if (enableIos) {
        listOf(iosX64(), iosArm64(), iosSimulatorArm64()).forEach {
            it.binaries.framework {
                baseName = "BwerasPortal"
                isStatic = true
            }
        }
    }

    sourceSets {
        commonMain.dependencies {
            implementation(project(":shared"))
            implementation(compose.runtime)
            implementation(compose.foundation)
            implementation(compose.material3)
            implementation(compose.ui)
            // The school fonts (composeResources/font), the same as the phone app
            implementation(compose.components.resources)
            // Standard Material icons for the staff portal menu and buttons (only the icons used are bundled)
            implementation("org.jetbrains.compose.material:material-icons-core:1.7.3")
            implementation(libs.kotlinx.coroutines.core)
        }
        val desktopMain by getting {
            dependencies {
                implementation(compose.desktop.currentOs)
                // Office app: shows admission lists as PDF pages in its own print preview and prints them
                implementation("org.apache.pdfbox:pdfbox:3.0.3")
                implementation(libs.kotlinx.coroutines.swing)
            }
        }
    }
}

// Office (desktop) app version: raise it for every installer you publish (deploy\publish-desktop-app.bat)
val desktopAppVersion = "1.1.0"

compose.resources {
    packageOfResClass = "ug.bweranyangi.portal.res"
    publicResClass = false
}

compose.desktop {
    application {
        mainClass = "ug.bweranyangi.portal.MainKt"
        jvmArgs += listOf("-Dbweras.version=$desktopAppVersion")
        // Server the installed app talks to: -Pbweras.serverUrl=https://portal.bweranyangigirls.sc.ug when making the installer
        providers.gradleProperty("bweras.serverUrl").orNull?.let { jvmArgs += listOf("-Dbweras.serverUrl=$it") }
        nativeDistributions {
            targetFormats(TargetFormat.Msi, TargetFormat.Dmg, TargetFormat.Deb)
            packageName = "Bweranyangi Staff Portal"
            packageVersion = desktopAppVersion
            description = "Bweranyangi Girls' S.S - staff portal (admissions and website)"
            // HTTPS to the live site needs the elliptic-curve crypto module; the rest is for the HTTP client
            modules("java.naming", "java.net.http", "jdk.crypto.ec", "jdk.unsupported")
            vendor = "Bweranyangi Girls' Secondary School"
            windows {
                menuGroup = "Bweranyangi"
                shortcut = true
                dirChooser = true
                perUserInstall = true
                iconFile.set(project.file("icons/badge.ico"))
                upgradeUuid = "8f1d2c74-3b6a-4f0e-9a51-6c2b7e0d4a19"
            }
        }
    }
}
