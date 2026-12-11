// Plugin versions for every module come from gradle/libs.versions.toml (the one place for every version).
// AGP 9 has Kotlin built in: do NOT add org.jetbrains.kotlin.android to any module.
plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.library) apply false
    alias(libs.plugins.kotlin.compose) apply false
}

// :board and :vault promise "no third-party code, no network". Every build of them runs this check first,
// so the promise cannot break silently when they share a repo with apps that do use libraries.
val zeroDependencyApps = setOf("board", "vault")
val allowedProjects = setOf(":design:tokens", ":design:view")
val allowedGroups = setOf("org.jetbrains.kotlin")   // the Kotlin standard library, added by the Kotlin plugin

subprojects {
    if (name !in zeroDependencyApps) return@subprojects
    afterEvaluate {
        val declared = configurations
            .filter { it.name in setOf("api", "implementation", "runtimeOnly", "compileOnly") }
            .flatMap { c -> c.dependencies.map { d -> c.name to d } }
            .filterNot { (_, d) -> if (d is ProjectDependency) d.path in allowedProjects else d.group in allowedGroups }
            .map { (conf, d) -> "$conf(" + (if (d is ProjectDependency) d.path else "${d.group}:${d.name}") + ")" }
        val manifest = file("src/main/AndroidManifest.xml")
        val appPath = path
        val check = tasks.register("checkZeroDependency") {
            group = "verification"
            description = "Fails if this app gets a third-party dependency or the INTERNET permission."
            inputs.file(manifest)
            doLast {
                val problems = declared.toMutableList()
                val internet = Regex("""<uses-permission[^>]+android\.permission\.INTERNET["']""")
                if (internet.containsMatchIn(manifest.readText())) problems += "INTERNET permission in the manifest"
                if (problems.isNotEmpty()) {
                    throw GradleException("$appPath must stay zero-dependency and offline:\n  " + problems.joinToString("\n  "))
                }
            }
        }
        tasks.matching { it.name == "preBuild" }.configureEach { dependsOn(check) }
    }
}
