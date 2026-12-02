plugins { id("org.jetbrains.kotlin.jvm") }
kotlin { jvmToolchain(17) }
dependencies { implementation("org.jsoup:jsoup:1.21.2"); implementation("org.json:json:20250107"); implementation("org.jspecify:jspecify:1.0.0"); testImplementation("junit:junit:4.13.2") }
