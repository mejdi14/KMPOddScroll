import org.jetbrains.kotlin.gradle.ExperimentalKotlinGradlePluginApi
import org.jetbrains.kotlin.gradle.ExperimentalWasmDsl
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.androidMultiplatformLibrary)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
    alias(libs.plugins.mavenPublish)
}

kotlin {
    iosArm64()
    iosSimulatorArm64()

    jvm()

    js {
        browser()
    }

    @OptIn(ExperimentalWasmDsl::class)
    wasmJs {
        browser()
    }

    android {
        namespace = "io.github.mejdi14.oddscroll"
        compileSdk = libs.versions.android.compileSdk.get().toInt()
        minSdk = libs.versions.android.minSdk.get().toInt()

        compilerOptions {
            jvmTarget = JvmTarget.JVM_11
        }
    }

    // Every target but Android draws through Skia, so a shader written for it
    // is shared once in skikoMain rather than copied into each.
    @OptIn(ExperimentalKotlinGradlePluginApi::class)
    applyDefaultHierarchyTemplate {
        common {
            group("skiko") {
                withJvm()
                group("web")
                group("ios")
            }
        }
    }

    sourceSets {
        commonMain.dependencies {
            api(libs.compose.runtime)
            api(libs.compose.foundation)
            api(libs.compose.ui)
        }
        commonTest.dependencies {
            implementation(libs.kotlin.test)
        }
    }
}

mavenPublishing {
    // Uploads to the Central Portal and stops there: the release is a button in it.
    publishToMavenCentral(automaticRelease = false)

    // Central refuses anything unsigned, but a build for this machine needs no key.
    val hasKey = listOf("signingInMemoryKey", "signing.secretKeyRingFile")
        .any { providers.gradleProperty(it).isPresent }
    if (hasKey) signAllPublications()

    coordinates("io.github.mejdi14", "kmp-odd-scroll", "0.1.0")

    pom {
        name.set("KMP Odd Scroll")
        description.set("Odd scrolling styles for Compose Multiplatform: carousels, 3D racks, a darkroom wheel and more, each a single composable.")
        inceptionYear.set("2026")
        url.set("https://github.com/mejdi14/KMPOddScroll")

        licenses {
            license {
                name.set("Apache-2.0")
                url.set("https://www.apache.org/licenses/LICENSE-2.0.txt")
                distribution.set("repo")
            }
        }
        scm {
            url.set("https://github.com/mejdi14/KMPOddScroll")
            connection.set("scm:git:git://github.com/mejdi14/KMPOddScroll.git")
            developerConnection.set("scm:git:ssh://git@github.com/mejdi14/KMPOddScroll.git")
        }
        developers {
            developer {
                id.set("mejdi14")
                name.set("Mejdi Hafiene")
                url.set("https://github.com/mejdi14/")
            }
        }
    }
}
