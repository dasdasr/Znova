plugins {
    id("znova.jvm.library")
    alias(libs.plugins.kotlin.serialization)
}

dependencies {
    implementation(project(":sim-core"))
    implementation(libs.kotlinx.serialization.json)
}
