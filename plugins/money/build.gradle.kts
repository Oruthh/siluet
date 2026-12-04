plugins {
    kotlin("jvm")
    id("org.jetbrains.dokka")
    id("com.vanniktech.maven.publish")
}

dokka {
    moduleName.set("siluet-money")
    dokkaSourceSets.configureEach { includes.from("README.md") }
}

repositories {
    mavenCentral()
}

dependencies {
    api(project(":core"))

    testImplementation(kotlin("test"))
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
    coordinates(project.group.toString(), "siluet-money", project.version.toString())

    pom {
        name.set("Siluet Money")
        description.set("Money formatting plugin for Siluet - Templating Engine for Kotlin")
    }
}
