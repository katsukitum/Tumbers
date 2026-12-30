plugins { `java-library` }
java { toolchain.languageVersion.set(JavaLanguageVersion.of(17)) }
dependencies {
    implementation("com.github.TeamNewPipe:NewPipeExtractor:v0.27.2") { exclude(group="org.jetbrains.kotlin",module="kotlin-stdlib") }
    implementation("org.jetbrains.kotlin:kotlin-stdlib:2.1.20")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    testImplementation("junit:junit:4.13.2")
}
tasks.test {
    systemProperty("live", providers.gradleProperty("live").getOrElse("false"))
    testLogging { showStandardStreams=true }
}

