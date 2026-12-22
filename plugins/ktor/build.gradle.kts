plugins {
    kotlin("jvm")
    id("org.jetbrains.dokka")
    id("com.vanniktech.maven.publish")
}

val ktorVersion = "3.6.3"

dokka {
    moduleName.set("siluet-ktor")
    dokkaSourceSets.configureEach {
        includes.from("README.md")
    }
}

repositories {
    mavenCentral()
}

dependencies {
    api(project(":core"))
    api("io.ktor:ktor-server-core:$ktorVersion")

    testImplementation(kotlin("test"))
    testImplementation("io.ktor:ktor-server-test-host:$ktorVersion")
    testImplementation("io.ktor:ktor-server-status-pages:$ktorVersion")
}

kotlin {
    jvmToolchain(21)
}

tasks.test {
    useJUnitPlatform()
}

tasks.withType<Jar>().configureEach {
    from(rootProject.files("LICENSE")) {
        into("META-INF")
    }
}

mavenPublishing {
    coordinates(project.group.toString(), "siluet-ktor", project.version.toString())

    pom {
        name.set("Siluet Ktor")
        description.set("Ktor integration for Siluet - Templating Engine for Kotlin")
    }
}
