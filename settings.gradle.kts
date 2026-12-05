pluginManagement {
    repositories {
        gradlePluginPortal()
        mavenCentral()
    }
}

dependencyResolutionManagement {
    repositories {
        mavenCentral()
        mavenLocal()
    }
}

rootProject.name = "prayer-timetable"

// Build the sibling adhan port from source when it is checked out next to this
// repository (local dev) or inside it (CI, where the workflow checks both
// repositories out). Gradle substitutes the published coordinate
// `io.github.prayer-timetable:adhan-kotlin` with the included build; consumers
// resolve the released artifact from Maven Central / GitHub Packages instead.
listOf(file("../adhan_kotlin"), file("adhan_kotlin"))
    .firstOrNull { it.isDirectory }
    ?.let { includeBuild(it) }
