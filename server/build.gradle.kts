plugins {
    java
    id("com.github.johnrengelman.shadow") version "8.1.1"
}

repositories {
    mavenCentral()
}

java {
    sourceCompatibility = JavaVersion.VERSION_11
    targetCompatibility = JavaVersion.VERSION_11
}

dependencies {
    // jadx-core and related modules
    implementation("io.github.skylot:jadx-core:1.4.7")
    implementation("io.github.skylot:jadx-dex-input:1.4.7")
    implementation("io.github.skylot:jadx-java-input:1.4.7")
    implementation("io.github.skylot:jadx-smali-input:1.4.7")
    implementation("io.github.skylot:jadx-kotlin-metadata:1.4.7")

    // JSON for protocol
    implementation("com.google.code.gson:gson:2.10.1")

    // Logging
    implementation("org.slf4j:slf4j-api:2.0.9")
    implementation("ch.qos.logback:logback-classic:1.4.11")
}

tasks.shadowJar {
    archiveBaseName.set("jadx-server")
    archiveClassifier.set("all")
    archiveVersion.set("")

    manifest {
        attributes(mapOf(
            "Main-Class" to "jadx.server.Main"
        ))
    }
}

tasks.build {
    dependsOn(tasks.shadowJar)
}
