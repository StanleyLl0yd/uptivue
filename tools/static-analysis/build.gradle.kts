import org.gradle.api.artifacts.dsl.LockMode

plugins {
    base
}

val detektCli by configurations.creating {
    isCanBeConsumed = false
    isCanBeResolved = true
}

dependencies {
    detektCli("io.gitlab.arturbosch.detekt:detekt-cli:1.23.8")
}

dependencyLocking {
    lockAllConfigurations()
    lockMode.set(LockMode.STRICT)
}

val repository = rootDir.parentFile.parentFile
val report = layout.buildDirectory.file("reports/detekt.xml")

tasks.register("resolveStaticTools") {
    doLast {
        println("Resolved Detekt tool artifacts: ${detektCli.files.size}")
    }
}

tasks.register<JavaExec>("detekt") {
    group = "verification"
    classpath = detektCli
    mainClass.set("io.gitlab.arturbosch.detekt.cli.Main")
    workingDir = repository
    args(
        "--input",
        listOf(
            "app/src",
            "core/src",
            "build.gradle.kts",
            "settings.gradle.kts",
            "app/build.gradle.kts",
            "core/build.gradle.kts",
            "tools/static-analysis",
        ).joinToString(","),
        "--excludes",
        "**/build/**,**/.gradle/**",
        "--report",
        "xml:${report.get().asFile.absolutePath}",
    )
    doFirst {
        report
            .get()
            .asFile.parentFile
            .mkdirs()
    }
}
