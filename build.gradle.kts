import org.springframework.boot.gradle.tasks.bundling.BootJar

plugins {
    alias(libs.plugins.multiplatform)
    alias(libs.plugins.boot)
}

repositories {
    mavenCentral()
}

kotlin {
    jvm()
    wasmJs { nodejs() }
    // macosArm64()
    sourceSets {
        commonMain {
            kotlin.srcDir("src")
        }
        jvmMain {
            kotlin.srcDir("src@jvm")
            dependencies {
                implementation(libs.coroutines.core)
            }
        }
        commonTest {
            kotlin.srcDir("test")
            dependencies {
                implementation(kotlin("test"))
            }
        }
        jvmTest {
            kotlin.srcDir("test@jvm")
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
