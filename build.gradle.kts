plugins {
    java
    id("io.freefair.lombok") version "9.5.0"
    id("com.gradleup.shadow") version "9.6.0"
}

group = "no.vestlandetmc"
version = "1.8.4"

repositories {
    mavenCentral()
    maven { url = uri("https://jitpack.io") }
    maven { url = uri("https://repo.papermc.io/repository/maven-public/") }
    maven { url = uri("https://repo.glaremasters.me/repository/bloodshot/") }
}

dependencies {
    compileOnly(fileTree("libs") { include("*.jar") })
    compileOnly("io.papermc.paper:paper-api:26.2.build.+")
    compileOnly("com.github.GriefPrevention:GriefPrevention:16.18.7")
    compileOnly("com.griefdefender:api:2.1.1-SNAPSHOT")
    implementation("org.bstats:bstats-bukkit:3.2.1")
}

tasks.shadowJar {
    relocate("org.bstats", "no.vestlandetmc.BanFromClaim.bstats")
    archiveFileName.set("Banfromclaim.jar")
}

tasks.jar {
    dependsOn(tasks.shadowJar)
    enabled = false
}

val targetJavaVersion = 25
java {
    val javaVersion = JavaVersion.toVersion(targetJavaVersion)
    sourceCompatibility = javaVersion
    targetCompatibility = javaVersion
    if (JavaVersion.current() < javaVersion) {
        toolchain.languageVersion.set(JavaLanguageVersion.of(targetJavaVersion))
    }
}

tasks.withType<JavaCompile>().configureEach {
    if (targetJavaVersion >= 10 || JavaVersion.current().isJava10Compatible) {
        options.release.set(targetJavaVersion)
    }
}

tasks.processResources {
    val props = mapOf("version" to version)
    inputs.properties(props)
    filteringCharset = "UTF-8"
    filesMatching("paper-plugin.yml") {
        expand(props)
    }
}
