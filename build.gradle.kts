import org.jetbrains.kotlin.gradle.ExperimentalKotlinGradlePluginApi
import org.jetbrains.kotlin.gradle.plugin.mpp.KotlinNativeTarget
import org.springframework.boot.gradle.tasks.bundling.BootJar

plugins {
    alias(libs.plugins.multiplatform)
    alias(libs.plugins.boot)
}

repositories {
    mavenCentral()
}

fun KotlinNativeTarget.binaries() {
    binaries {
        executable(listOf(RELEASE)) {
            entryPoint = "ch.softappeal.diff.main"
        }
    }
}

kotlin {

    jvm()
    macosArm64 { binaries() }
    linuxX64 { binaries() }
    linuxArm64 { binaries() }
    mingwX64 { binaries() }

    @OptIn(ExperimentalKotlinGradlePluginApi::class)
    applyDefaultHierarchyTemplate {
        common {
            group("native") {
                group("nativeNonMingw") {
                    group("apple")
                    group("linux")
                }
            }
        }
    }

    sourceSets {
        commonMain {
            kotlin.srcDir("src")
            dependencies {
                implementation(libs.coroutines.core)
            }
        }
        jvmMain {
            kotlin.srcDir("src@jvm")
        }
        named("nativeNonMingwMain") {
            kotlin.srcDir("src@nativeNonMingw")
        }
        macosArm64Main {
            kotlin.srcDir("src@macosArm64")
        }
        linuxMain {
            kotlin.srcDir("src@linux")
            dependencies {
                implementation(libs.okio)
            }
        }
        mingwMain {
            kotlin.srcDir("src@mingw")
            dependencies {
                implementation(libs.okio)
            }
        }
        commonTest {
            kotlin.srcDir("test")
            dependencies {
                implementation(kotlin("test"))
            }
        }
    }

    compilerOptions {
        extraWarnings.set(true)
        freeCompilerArgs.add("-Xname-based-destructuring=complete")
        allWarningsAsErrors.set(true)
    }

}

val bootJar = tasks.register<BootJar>("bootJar") {
    group = "build"
    description = "Assembles an executable jar for the jvm target."
    mainClass.set("ch.softappeal.diff.MainKt")
    targetJavaVersion.set(JavaVersion.current())
    classpath(
        kotlin.jvm().compilations.getByName("main").output.allOutputs,
        configurations.named("jvmRuntimeClasspath"),
    )
}
tasks.named("assemble") {
    dependsOn(bootJar)
}
