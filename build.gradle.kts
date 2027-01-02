// SPDX-License-Identifier: Apache-2.0
// The Android plugin brings an older Kotlin. Both modules use this one.
buildscript {
    repositories { google(); mavenCentral() }
    dependencies { classpath("org.jetbrains.kotlin:kotlin-gradle-plugin:2.5.0") }
}
plugins { id("com.android.application") version "9.3.2" apply false }
