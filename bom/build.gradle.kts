plugins {
    `java-platform`
    id("com.vanniktech.maven.publish")
}

dependencies {
    constraints {
        rootProject.subprojects
            .filter { it.path == ":core" || it.path.startsWith(":plugins:") }
            .forEach { api(it) }
    }
}

mavenPublishing {
    coordinates(project.group.toString(), "siluet-bom", project.version.toString())
    pom {
        name.set("Siluet BOM")
        description.set("Bill of materials aligning the versions of all Siluet modules")
    }
}
