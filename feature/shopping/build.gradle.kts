plugins { id("org.jetbrains.kotlin.jvm") }
kotlin { jvmToolchain(17) }
dependencies {
    implementation(project(":core:geometry"))
    implementation(project(":core:math"))
    implementation(project(":feature:tiles"))
    implementation(project(":feature:flooring"))
    implementation(project(":feature:wallpaper"))
    implementation(project(":feature:painting"))
    implementation("org.locationtech.jts:jts-core:1.20.0")
    testImplementation("junit:junit:4.13.2")
}
