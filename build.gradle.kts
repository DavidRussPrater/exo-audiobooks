// Top-level build file where you can add configuration options common to all sub-projects/modules.
plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.android) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.kotlin.serialization) apply false
    alias(libs.plugins.hilt) apply false
    alias(libs.plugins.ksp) apply false
    alias(libs.plugins.ktlint) apply false
}

subprojects {
    apply(plugin = "org.jlleitschuh.gradle.ktlint")

    val ktlintSource by configurations.creating
    dependencies {
        ktlintSource("com.pinterest.ktlint:ktlint-cli:1.3.1")
        "ktlintRuleset"("io.nlopez.compose.rules:ktlint:0.3.14")
        ktlintSource("io.nlopez.compose.rules:ktlint:0.3.14")
    }

    val ktlintSourceCheck = tasks.register<JavaExec>("ktlintSourceCheck") {
        group = "verification"
        description = "Runs ktlint over Kotlin source files in this module."
        classpath = ktlintSource
        mainClass.set("com.pinterest.ktlint.Main")
        val reportDir = layout.buildDirectory.dir("reports/ktlint-source").get().asFile
        reportDir.mkdirs()
        val checkstyleReport = reportDir.resolve("ktlint-source-checkstyle.xml")
        args(
            "--reporter=plain",
            "--reporter=checkstyle,output=${checkstyleReport.absolutePath}",
            "src/**/*.kt"
        )
    }

    tasks.named("ktlintCheck").configure {
        dependsOn(ktlintSourceCheck)
    }
}
