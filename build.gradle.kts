plugins {
    java
    id("io.papermc.paperweight.userdev") version "2.0.0-beta.19"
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
    paperweight.paperDevBundle("26.3.build.258-stable")
    compileOnly("com.github.MilkBowl:VaultAPI:1.7")
}

tasks {
    compileJava { options.release.set(25) }
    processResources {
        filesMatching("plugin.yml") { expand("version" to project.version) }
    }
}
