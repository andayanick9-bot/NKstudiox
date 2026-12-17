plugins {
    java
    id("io.papermc.paperweight.userdev") version "2.0.0-beta.24"
}

group = "com.nkstudio"
version = "1.0.0"

java {
    toolchain.languageVersion.set(JavaLanguageVersion.of(25))
}

repositories {
    mavenCentral()
    maven("https://repo.papermc.io/repository/maven-public/")
    maven("https://jitpack.io")
}

dependencies {
    paperweight.paperDevBundle("26.3.build.+")
        compileOnly("com.github.MilkBowl:VaultAPI:1.7") {
        isTransitive = false
    }


tasks {
    compileJava { options.release.set(25) }
    processResources {
        filesMatching("plugin.yml") { expand("version" to project.version) }
    }
}
