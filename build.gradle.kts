import com.sun.net.httpserver.SimpleFileServer
import java.awt.Desktop
import java.net.InetSocketAddress
import java.net.URI

plugins {
    kotlin("jvm") version "2.4.10" apply false
    id("org.jetbrains.dokka") version "2.2.0"
    id("com.github.node-gradle.node") version "7.0.2"
    id("com.vanniktech.maven.publish") version "0.37.0" apply false
}

val libVersion = "0.0.11"
val libGroup = "dev.siluet"

dependencies {
    dokka(project(":core"))
    dokka(project(":plugins:money"))
    dokka(project(":plugins:ktor"))
    dokka(project(":plugins:markdown"))
}

dokka {
    moduleName.set("Siluet")

    dokkaPublications.html {
        outputDirectory.set(rootProject.layout.projectDirectory.dir("build/docs/api"))
    }
    pluginsConfiguration.html {
        customAssets.from(file("docs/dokka/back-button.js"))
    }
}

node {
    version.set("20.12.0")
    download.set(true)
    nodeProjectDir.set(file("docs"))
}

allprojects {
    group = libGroup
    version = libVersion

    repositories {
        mavenCentral()
    }
}

subprojects {
    val isDocumentable = path == ":core" || path.startsWith(":plugins:")
    if (isDocumentable) {
        apply(plugin = "org.jetbrains.dokka")

        extensions.configure<org.jetbrains.dokka.gradle.DokkaExtension> {
            dokkaSourceSets.configureEach {
                jdkVersion.set(21)

                documentedVisibilities.set(
                    setOf(
                        org.jetbrains.dokka.gradle.engine.parameters.VisibilityModifier.Public,
                        org.jetbrains.dokka.gradle.engine.parameters.VisibilityModifier.Protected
                    )
                )

                perPackageOption {
                    matchingRegex.set(".*\\.internal.*")
                    suppress.set(true)
                }
            }
        }
    }

    plugins.withId("com.vanniktech.maven.publish") {
        extensions.configure<com.vanniktech.maven.publish.MavenPublishBaseExtension> {
            publishToMavenCentral(automaticRelease = true)

            // Sign only when a key is configured (in-memory key or a key ring), so that publishToMavenLocal works
            // without one. Maven Central rejects unsigned artifacts, so a release can't go out unsigned by accident.
            val hasSigningKey = providers.gradleProperty("signingInMemoryKey").isPresent ||
                providers.gradleProperty("signing.keyId").isPresent
            if (hasSigningKey) {
                signAllPublications()
            }

            pom {
                inceptionYear.set("2026")
                url.set("https://siluet.dev/")
                licenses {
                    license {
                        name.set("Mozilla Public License 2.0")
                        url.set("https://www.mozilla.org/en-US/MPL/2.0/")
                        distribution.set("repo")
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
    }
}

tasks.register("test") {
    group = "verification"
    description = "Runs tests for core and all plugin subprojects."

    val targetProjects = subprojects.filter { subproject ->
        subproject.path == ":core" || subproject.path.startsWith(":plugins:")
    }

    dependsOn(targetProjects.map { it.tasks.named("test") })
}

val buildVitepress = tasks.register<com.github.gradle.node.npm.task.NpmTask>("buildVitepress") {
    dependsOn(tasks.named("npmInstall"))
    args.set(listOf("run", "docs:build"))
    inputs.dir("docs")
    outputs.dir(layout.buildDirectory.dir("docs/vitepress"))
}

val assembleSite = tasks.register<Sync>("assembleSite") {
    group = "documentation"
    description = "Assembles full documentation site with Dokka API references."

    dependsOn(tasks.named("dokkaGenerateHtml"), buildVitepress)

    into(layout.buildDirectory.dir("site"))

    from(layout.buildDirectory.dir("docs/vitepress"))

    from(layout.buildDirectory.dir("docs/api")) {
        into("api")
    }

    from(layout.projectDirectory.file("logo.svg")) {
        into("images")
    }
}

val previewSite = tasks.register("previewSite") {
    group = "documentation"
    description = "Builds and serves the documentation using JDK SimpleFileServer."
    dependsOn(assembleSite)

    doLast {
        val sitePath = layout.buildDirectory.dir("site").get().asFile.toPath()
        val port = 3080
        val address = InetSocketAddress(port)
        val server = SimpleFileServer.createFileServer(
            address,
            sitePath,
            SimpleFileServer.OutputLevel.INFO
        )
        server.start()

        // Shutdown hook as fallback if the JVM terminates abruptly
        val shutdownHook = Thread { server.stop(0) }
        Runtime.getRuntime().addShutdownHook(shutdownHook)

        try {
            val url = "http://localhost:$port"
            println("\nDocumentation server running at: $url")

            if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.BROWSE)) {
                Desktop.getDesktop().browse(URI(url))
            }

            println("Press Enter in terminal or click Stop in IntelliJ to shut down...")

            // Wait loop responsive to both console input and IDE cancellation interrupts
            while (!Thread.currentThread().isInterrupted) {
                try {
                    if (System.`in`.available() > 0) {
                        System.`in`.read()
                        break
                    }
                    Thread.sleep(500)
                } catch (e: InterruptedException) {
                    Thread.currentThread().interrupt()
                    break
                }
            }
        } finally {
            println("\nStopping documentation server...")
            server.stop(0)
            try {
                Runtime.getRuntime().removeShutdownHook(shutdownHook)
            } catch (_: IllegalStateException) {
                // Ignore if JVM is already shutting down
            }
        }
    }
}
