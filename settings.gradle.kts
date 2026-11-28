rootProject.name = "bweranyangi-platform"

pluginManagement {
    repositories {
        gradlePluginPortal()
        mavenCentral()
        google()
    }
}

dependencyResolutionManagement {
    repositories {
        mavenCentral()
        google()
    }
}

// ---------------------------------------------------------------------------
// Bweranyangi Girls' S.S platform - one Kotlin codebase
//   shared      : domain models, validation & API client (Android/iOS/Desktop/Web/Server)
//   server      : Ktor backend - public website, admissions API, PostgreSQL
//   composeApp  : Compose Multiplatform staff app (Desktop + Web now; Android/iOS next)
// Future modules (library, fees, results…) plug into the same server and shared core.
// ---------------------------------------------------------------------------
include(":shared")
include(":server")
include(":composeApp")
