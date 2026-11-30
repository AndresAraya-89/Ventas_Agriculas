import org.jetbrains.kotlin.gradle.dsl.JvmTarget

// Módulo de cálculo en Kotlin puro: sin dependencias de Android,
// para poder compartirlo con iPhone (Kotlin Multiplatform) más adelante.
plugins {
    kotlin("jvm")
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

kotlin {
    compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
}

dependencies {
    testImplementation(kotlin("test"))
}

tasks.test {
    useJUnitPlatform()
}
