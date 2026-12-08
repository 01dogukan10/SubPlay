import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
    kotlin("jvm") version "2.0.21"
    id("org.jetbrains.kotlin.plugin.compose") version "2.0.21"
    id("org.jetbrains.compose") version "1.7.0"
}

// Telefon uygulamasıyla aynı sürüm numarası
val surum = rootDir.resolve("../surum.txt").takeIf { it.exists() }?.readText()?.trim()?.ifBlank { null } ?: "1.0.0"

kotlin { jvmToolchain(17) }

dependencies {
    implementation(compose.desktop.currentOs)
    implementation(compose.material3)
    implementation(compose.materialIconsExtended)
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-swing:1.8.1")
    implementation("org.json:json:20240303")
    implementation("net.sf.kxml:kxml2:2.3.0")
    implementation("com.github.kwhat:jnativehook:2.2.2")
    implementation("net.jthink:jaudiotagger:3.0.1")
    implementation("com.github.hypfvieh:dbus-java-core:5.1.0")
    implementation("com.github.hypfvieh:dbus-java-transport-native-unixsocket:5.1.0")
    testImplementation(kotlin("test"))
}

val surumDosyasi = layout.buildDirectory.file("generated/surum/surum.txt")
val surumYaz by tasks.registering {
    outputs.file(surumDosyasi)
    inputs.property("surum", surum)
    doLast { surumDosyasi.get().asFile.apply { parentFile.mkdirs(); writeText(surum) } }
}
sourceSets["main"].resources.srcDir(layout.buildDirectory.dir("generated/surum"))
tasks.named("processResources") { dependsOn(surumYaz) }

compose.desktop {
    application {
        mainClass = "subplay.MainKt"
        jvmArgs += listOf("-Xmx1g", "-Dfile.encoding=UTF-8", "-Dsun.stdout.encoding=UTF-8")
        nativeDistributions {
            targetFormats(TargetFormat.Msi, TargetFormat.Deb)
            packageName = "SubPlay"
            packageVersion = surum
            description = "SubPlay müzik"
            vendor = "Doğukan"
            includeAllModules = true
            appResourcesRootDir.set(project.layout.projectDirectory.dir("paket"))
            windows {
                iconFile.set(project.file("ikon.ico"))
                upgradeUuid = "6f1c2a44-6b7e-4b2e-9a51-5d3c8e0b7a11"
                menu = true
                menuGroup = "SubPlay"
                shortcut = true
                perUserInstall = true
                dirChooser = false
            }
            linux {
                iconFile.set(project.file("ikon.png"))
                packageName = "subplay"
                shortcut = true
                appCategory = "AudioVideo"
                menuGroup = "AudioVideo"
            }
        }
    }
}
