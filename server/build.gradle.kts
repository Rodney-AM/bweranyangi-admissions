plugins {
    alias(libs.plugins.kotlinJvm)
    alias(libs.plugins.kotlinSerialization)
    application
}

group = "ug.bweranyangi"
version = "0.1.0"

kotlin {
    jvmToolchain(21)
}

application {
    mainClass.set("ug.bweranyangi.server.MainKt")
}

dependencies {
    implementation(project(":shared"))

    implementation(libs.ktor.server.core)
    // Smaller downloads on mobile data: gzip responses (incl. the portal's .wasm)
    implementation("io.ktor:ktor-server-compression:${libs.versions.ktor.get()}")
    implementation(libs.ktor.server.netty)
    implementation(libs.ktor.server.content.negotiation)
    implementation(libs.ktor.server.html.builder)
    implementation(libs.ktor.server.status.pages)
    implementation(libs.ktor.server.call.logging)
    implementation(libs.ktor.server.cors)
    implementation(libs.ktor.serialization.kotlinx.json)
    implementation(libs.kotlinx.html)
    // QR code for setting up the Director of Studies' authenticator app (two-step sign-in)
    implementation("com.google.zxing:core:3.5.3")

    // Admission lists: PDF (OpenPDF), Word and Excel (Apache POI)
    implementation("com.github.librepdf:openpdf:1.3.43")
    implementation("org.apache.poi:poi-ooxml:5.2.5") { exclude(group = "org.apache.poi", module = "poi-ooxml-lite") }
    implementation("org.apache.poi:poi-ooxml-full:5.2.5")
    // Older Word (.doc) and PowerPoint (.ppt) files, for the office app's document preview
    implementation("org.apache.poi:poi-scratchpad:5.2.5")

    // Email to parents (SMTP)
    implementation("org.eclipse.angus:angus-mail:2.0.3")

    // Outgoing calls (Africa's Talking SMS)
    implementation(libs.ktor.client.core)
    implementation(libs.ktor.client.cio)
    implementation(libs.ktor.client.content.negotiation)

    implementation(libs.exposed.core)
    implementation(libs.exposed.jdbc)
    implementation(libs.flyway.core)
    implementation(libs.flyway.postgresql)
    implementation(libs.hikari)
    implementation(libs.postgresql)
    implementation(libs.h2)
    implementation(libs.logback)

    testImplementation(kotlin("test"))
    testImplementation(libs.ktor.server.test.host)
}

// ---------------------------------------------------------------------------
// Bundle the Compose Multiplatform web portal (composeApp, Kotlin/Wasm) into the server at /portal.
// -Pbweras.portalMode=production builds the smaller, optimised bundle (use for deployment).
// ---------------------------------------------------------------------------
val portalProduction = providers.gradleProperty("bweras.portalMode").orNull == "production"
val portalTask = if (portalProduction) ":composeApp:wasmJsBrowserDistribution" else ":composeApp:wasmJsBrowserDevelopmentExecutableDistribution"
val portalDist = project(":composeApp").layout.buildDirectory.dir(
    if (portalProduction) "dist/wasmJs/productionExecutable" else "dist/wasmJs/developmentExecutable",
)

tasks.named<ProcessResources>("processResources") {
    dependsOn(portalTask)
    from(portalDist) { into("portal") }
}

// Run from the project root so the dev database and uploads live in ./data
tasks.named<JavaExec>("run") {
    workingDir = rootProject.projectDir
}
