plugins {
    id("znova.jvm.library")
}

dependencies {
    implementation(project(":sim-core"))
    implementation(project(":pack-naruto"))
    implementation(project(":pack-znova"))

    testImplementation(kotlin("test"))
}

tasks.test {
    useJUnitPlatform()
}
