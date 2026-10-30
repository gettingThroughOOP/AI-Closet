// Top-level build file
plugins {
    alias(libs.plugins.android.application) apply false

    id("com.google.gms.google-services") version "4.5.0" apply false

    id("com.google.devtools.ksp") version "2.3.6" apply false
}