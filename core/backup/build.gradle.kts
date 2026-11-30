plugins { id("org.jetbrains.kotlin.jvm") }
kotlin { jvmToolchain(17) }
dependencies {
    implementation(project(":core:math"))
    implementation(project(":core:geometry"))
    implementation(project(":feature:tiles"))
    implementation(project(":feature:flooring"))
    implementation(project(":feature:wallpaper"))
    implementation(project(":feature:painting"))
    implementation(project(":feature:shopping"))
    testImplementation("junit:junit:4.13.2")
}
