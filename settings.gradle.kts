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

// Build the sibling adhan port from source; Gradle substitutes
// `io.github.prayer-timetable:adhan-kotlin` with this project.
includeBuild("../adhan_kotlin")
