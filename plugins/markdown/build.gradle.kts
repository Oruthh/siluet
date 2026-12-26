plugins {
    kotlin("jvm")
    id("org.jetbrains.dokka")
    id("com.vanniktech.maven.publish")
}

dokka {
    moduleName.set("siluet-markdown")
    dokkaSourceSets.configureEach {
        includes.from("README.md")
    }
}

repositories {
    mavenCentral()
}

dependencies {
    api(project(":core"))
    implementation("org.jetbrains:markdown:0.7.18")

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
    coordinates(project.group.toString(), "siluet-markdown", project.version.toString())

    pom {
        name.set("Siluet Markdown")
        description.set("Markdown for Siluet - Templating Engine for Kotlin")
    }
}
