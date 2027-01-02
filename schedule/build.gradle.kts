// SPDX-License-Identifier: Apache-2.0
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins { id("org.jetbrains.kotlin.jvm") }

kotlin {
    compilerOptions {
        jvmTarget = JvmTarget.JVM_11
        // Nothing here may need more than an older Android offers. The app checks that again.
        freeCompilerArgs.add("-Xjdk-release=11")
        allWarningsAsErrors = true
    }
}
java { sourceCompatibility = JavaVersion.VERSION_11; targetCompatibility = JavaVersion.VERSION_11 }

dependencies { testImplementation("junit:junit:4.13.2") }

tasks.test {
    testLogging { events("passed", "failed"); showStandardStreams = true; exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL }
}
