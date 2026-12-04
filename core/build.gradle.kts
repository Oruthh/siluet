plugins {
    kotlin("jvm")
    kotlin("plugin.serialization") version "2.4.10"
    id("org.jetbrains.dokka")
    id("com.vanniktech.maven.publish")
}

dokka {
    dokkaSourceSets.configureEach {
        includes.from("README.md")
    }
}

repositories {
    mavenCentral()
}

dependencies {
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.13.0")

    testImplementation(kotlin("test"))
}

kotlin {
    jvmToolchain(21)
}

tasks.test {
    useJUnitPlatform()
}

tasks.withType<Jar>().configureEach {
    from(rootProject.files("LICENSE", "NOTICE")) {
        into("META-INF")
    }
}

mavenPublishing {
    coordinates(project.group.toString(), "siluet-core", project.version.toString())

    pom {
        name.set("Siluet Core")
        description.set("Core module of Siluet - Templating Engine for Kotlin")

        licenses {
            license {
                name.set("Unicode License V3")
                url.set("https://www.unicode.org/license.txt")
                distribution.set("repo")
                comments.set("CLDR plural rules data in dev/siluet/locale/plural/plurals.json")
            }
        }
    }
}
