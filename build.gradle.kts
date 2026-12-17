import org.jetbrains.kotlin.gradle.ExperimentalKotlinGradlePluginApi
import org.jetbrains.kotlin.gradle.dsl.ReturnValueCheckerMode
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

val onlyJvm = false

@OptIn(ExperimentalKotlinGradlePluginApi::class)
kotlin {

    jvm()
    if (!onlyJvm) {
        macosArm64 { binaries() }
        linuxX64 { binaries() }
        linuxArm64 { binaries() }
        mingwX64 { binaries() }
    }

    applyDefaultHierarchyTemplate {
        common {
            group("native") {
                group("posix") {
                    withLinux()
                    withApple()
                }
                group("okioDigest") {
                    withLinux()
                    withMingw()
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
        if (!onlyJvm) {
            named("posixMain") {
                kotlin.srcDir("src@posix")
            }
            named("okioDigestMain") {
                kotlin.srcDir("src@okioDigest")
                dependencies {
                    implementation(libs.okio)
                }
            }
            macosArm64Main {
                kotlin.srcDir("src@macosArm64")
            }
            mingwMain {
                kotlin.srcDir("src@mingw")
            }
        }
        commonTest {
            kotlin.srcDir("test")
            dependencies {
                implementation(kotlin("test"))
            }
        }
    }

    returnValueCheckerMode = ReturnValueCheckerMode.Full // is also set for returnValueCheckerModeForTests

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
