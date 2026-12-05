plugins {
    alias(libs.plugins.kotlin.multiplatform)
    `maven-publish`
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
            api(libs.adhan.kotlin)
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
        }
    }
}

publishing {
    publications.withType<MavenPublication>().configureEach {
        pom {
            name.set("Prayer Timetable Kotlin")
            description.set(
                "Kotlin Multiplatform port of prayer_timetable_dart: prayer timetables from " +
                    "pre-calculated maps or lists, or from astronomical calculation (adhan).",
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
            }
        }
    }

    val ghActor = System.getenv("GITHUB_ACTOR")
    val ghToken = System.getenv("GITHUB_TOKEN")
    if (!ghActor.isNullOrBlank() && !ghToken.isNullOrBlank()) {
        repositories {
            maven {
                name = "GitHubPackages"
                url = uri("https://maven.pkg.github.com/prayer-timetable/prayer_timetable_kotlin")
                credentials {
                    username = ghActor
                    password = ghToken
                }
            }
        }
    }
}
