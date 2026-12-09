import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.jvm)
    application
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

kotlin {
    compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
}

dependencies {
    testImplementation(libs.kotlin.test)
    testImplementation(libs.junit)
}

// ./gradlew :core:run --args="--seed 7 --ticks 3000 --watch"
application {
    mainClass.set("com.jaypetez.byrdman.core.CliKt")
}

tasks.named<JavaExec>("run") {
    standardInput = System.`in`
}
