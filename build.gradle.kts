plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.vanniktech.maven.publish)
}

group = "io.github.prayer-timetable"
version = "2.3.3"

kotlin {
    // Android unit tests and the JVM target run on 17 (same as the Farend CMP apps).
    jvmToolchain(17)

    jvm()

    iosX64()
    iosArm64()
    iosSimulatorArm64()

    macosArm64()

    linuxX64()
    linuxArm64()

    mingwX64()

    js {
        nodejs()
    }

    @OptIn(org.jetbrains.kotlin.gradle.ExperimentalWasmDsl::class)
    wasmJs {
        nodejs()
    }

    compilerOptions {
        optIn.add("kotlin.time.ExperimentalTime")
    }

    sourceSets {
        commonMain.dependencies {
            api(libs.kotlinx.datetime)
            // Resolved from Maven Central / GitHub Packages for consumers; built
            // from ../adhan_kotlin by the composite build during development.
            api(libs.adhan.kotlin)
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
        }
    }
}

mavenPublishing {
    publishToMavenCentral(automaticRelease = true)
    coordinates("io.github.prayer-timetable", "prayer-timetable", version.toString())

    pom {
        name.set("Prayer Timetable Kotlin")
        description.set(
            "Kotlin Multiplatform port of prayer_timetable_dart: prayer timetables from " +
                "pre-calculated maps or lists, or from astronomical calculation (adhan-kotlin).",
        )
        url.set("https://github.com/prayer-timetable/prayer_timetable_kotlin")
        licenses {
            license {
                name.set("MIT")
                url.set("https://opensource.org/licenses/MIT")
            }
        }
        scm {
            url.set("https://github.com/prayer-timetable/prayer_timetable_kotlin")
            connection.set("scm:git:git://github.com/prayer-timetable/prayer_timetable_kotlin.git")
            developerConnection.set(
                "scm:git:ssh://git@github.com/prayer-timetable/prayer_timetable_kotlin.git",
            )
        }
        developers {
            developer {
                id.set("prayer-timetable")
                name.set("Prayer Timetable")
                url.set("https://github.com/prayer-timetable")
            }
        }
    }
}

val signingKey: String? = System.getenv("SIGNING_KEY")
    ?: providers.gradleProperty("signingInMemoryKey").orNull
if (!signingKey.isNullOrBlank()) {
    mavenPublishing {
        signAllPublications()
    }
}

publishing {
    repositories {
        maven {
            name = "GitHubPackages"
            url = uri("https://maven.pkg.github.com/prayer-timetable/prayer_timetable_kotlin")
            credentials {
                username = System.getenv("GITHUB_ACTOR") ?: System.getenv("GITHUB_USER")
                password = System.getenv("GITHUB_TOKEN") ?: System.getenv("GITHUB_PAT")
            }
        }
    }
}
