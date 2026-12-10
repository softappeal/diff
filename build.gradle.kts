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
        linuxMain {
            kotlin.srcDir("src@linux")
            dependencies {
                implementation(libs.okio)
            }
        }
        macosArm64Main {
            kotlin.srcDir("src@macosArm64")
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
