// Top-level build file where you can add configuration options common to all subprojects/modules.
plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.android) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.kotlin.serialization) apply false
    alias(libs.plugins.hilt) apply false
    alias(libs.plugins.ksp) apply false
    alias(libs.plugins.ktlint) apply false
}

val libsCatalog = extensions
    .getByType<VersionCatalogsExtension>()
    .named("libs")

subprojects {
    apply(plugin = "org.jlleitschuh.gradle.ktlint")

    val ktlintCli by configurations.creating {
        attributes {
            attribute(
                Bundling.BUNDLING_ATTRIBUTE,
                objects.named(Bundling.SHADOWED),
            )
        }
    }
    val ktlintRules by configurations.creating
    dependencies {
        ktlintCli(libsCatalog.findLibrary("ktlint-cli").get())
        val composeRulesKtlint = libsCatalog.findLibrary("compose-rules-ktlint").get()
        add("ktlintRuleset", composeRulesKtlint)
        ktlintRules(composeRulesKtlint)
    }

    val ktlintSourceCheck = tasks.register<JavaExec>("ktlintSourceCheck") {
        group = "verification"
        description = "Runs ktlint over Kotlin source files in this module."
        classpath = ktlintCli + ktlintRules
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
