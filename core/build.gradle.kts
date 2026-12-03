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
    publishToMavenCentral(automaticRelease = true)
    signAllPublications()

    coordinates(project.group.toString(), "siluet-core", project.version.toString())

    pom {
        name.set("Siluet Core")
        description.set("Core module of Siluet - Templating Engine for Kotlin")
        inceptionYear.set("2026")
        url.set("https://siluet.dev/")

        licenses {
            license {
                name.set("Mozilla Public License 2.0")
                url.set("https://www.mozilla.org/en-US/MPL/2.0/")
                distribution.set("repo")
            }
            license {
                name.set("Unicode License V3")
                url.set("https://www.unicode.org/license.txt")
                distribution.set("repo")
                comments.set("CLDR plural rules data in dev/siluet/locale/plural/plurals.json")
            }
        }

        developers {
            developer {
                id.set("Oruthh")
                name.set("Oruthh")
                url.set("https://github.com/Oruthh")
            }
        }

        scm {
            url.set("https://github.com/Oruthh/siluet")
            connection.set("scm:git:git://github.com/Oruthh/siluet.git")
            developerConnection.set("scm:git:ssh://git@github.com/Oruthh/siluet.git")
        }
    }
}