plugins {
    kotlin("jvm") version "2.4.10"
    application
}

group = "org.example"
version = "unspecified"

val ktorVersion = "3.6.3"

repositories {
    mavenCentral()
}

dependencies {
    implementation(project(":core"))
    implementation(project(":plugins:ktor"))
    implementation(project(":plugins:money"))

    implementation("io.ktor:ktor-server-netty:$ktorVersion")
    implementation("io.ktor:ktor-server-status-pages:$ktorVersion")
    implementation("ch.qos.logback:logback-classic:1.5.18")
}

kotlin {
    jvmToolchain(21)
}

application {
    mainClass.set("dev.siluet.examples.ktor.ApplicationKt")
}

tasks.named<JavaExec>("run") {
    // Development mode: templates are read again on every call, and rendering errors show as a page.
    systemProperty("io.ktor.development", "true")
    // Where the theme sources are, so the application reads them from disk instead of the classpath.
    systemProperty("storefront.themes", layout.projectDirectory.dir("src/main/resources/themes").asFile.absolutePath)
}
