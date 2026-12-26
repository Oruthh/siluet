plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}

rootProject.name = "siluet"

include("core")
include("plugins:money")
include("plugins:ktor")
include("plugins:markdown")
include("examples:quick-start")
include("examples:ktor-storefront")
include("benchmarks")

include("bom")
