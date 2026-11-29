plugins {
    id("znova.jvm.library")
    application
}

dependencies {
    implementation(project(":story"))
}

application {
    mainClass.set("com.znova.story_cli.SimCliKt")
}

tasks.named<JavaExec>("run") {
    standardInput = System.`in`
}
