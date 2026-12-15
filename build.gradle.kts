// Shared Java quality gates for every subproject (spec doc 07 §5):
// compiler -Werror, google_checks Checkstyle (warnings fail), SpotBugs
// effort=max threshold=medium + findsecbugs, JaCoCo 99% line+branch,
// version catalog + failOnVersionConflict replaces Maven Enforcer.

// Captured at root scope: the generated `libs` accessor does not resolve
// inside subprojects { } configure actions against a subproject.
val checkstyleVersion = libs.versions.checkstyle.get()
val jacocoVersion = libs.versions.jacoco.get()

subprojects {
    apply(plugin = "java")
    apply(plugin = "checkstyle")
    apply(plugin = "jacoco")

    group = "com.example"
    version = "0.0.1-SNAPSHOT"

    repositories {
        mavenCentral()
    }

    configure<org.gradle.api.plugins.JavaPluginExtension> {
        toolchain {
            languageVersion.set(JavaLanguageVersion.of(25))
        }
    }

    tasks.withType<JavaCompile>().configureEach {
        options.encoding = "UTF-8"
        options.compilerArgs.addAll(listOf("-Xlint:all,-processing", "-Werror"))
    }

    configure<org.gradle.api.plugins.quality.CheckstyleExtension> {
        setToolVersion(checkstyleVersion)
        configFile = rootProject.file("config/checkstyle/google_checks.xml")
        maxWarnings = 0
    }

    configure<org.gradle.testing.jacoco.plugins.JacocoPluginExtension> {
        setToolVersion(jacocoVersion)
    }

    tasks.withType<JacocoCoverageVerification>().configureEach {
        violationRules {
            rule {
                element = "BUNDLE"
                limit {
                    counter = "LINE"
                    value = "COVEREDRATIO"
                    minimum = "0.99".toBigDecimal()
                }
                limit {
                    counter = "BRANCH"
                    value = "COVEREDRATIO"
                    minimum = "0.99".toBigDecimal()
                }
            }
        }
    }

    configurations.configureEach {
        // Strict convergence for our own modules. Mock is exempt: WireMock
        // 3.13.2's transitive graph conflicts internally (e.g. Jackson
        // 2.18.3 vs 2.20.1, slf4j 1.7.x vs 2.0.x) and must resolve
        // newest-wins exactly as it did under Maven. Direct versions in
        // both modules still come from the single version catalog.
        if (project.name != "vendor-mock") {
            resolutionStrategy.failOnVersionConflict()
        }
    }

    // Patched JDK 25.0.5.1+ required (CVE-2026-114938, spec doc 09 §3).
    val verifyJdkPatch = tasks.register("verifyJdkPatch") {
        group = "verification"
        description = "Fails unless the build JDK is 25.0.5.1 or newer"
        doLast {
            val raw = System.getProperty("java.version")
            val parts = raw.split('-', '_')[0].split('.')
                .map { it.takeWhile { c -> c.isDigit() }.toIntOrNull() ?: 0 }
                .let { it + List(4 - it.size.coerceAtMost(4)) { 0 } }
            val minimum = listOf(25, 0, 5, 1)
            val ok = compareVersions(parts, minimum) >= 0
            check(ok) { "Build JDK $raw is not >= 25.0.5.1 (CVE-2026-114938 patched build required)" }
        }
    }

    tasks.named("check") {
        dependsOn(verifyJdkPatch)
        dependsOn(tasks.withType<JacocoCoverageVerification>())
    }

    // SpotBugs/findsecbugs configured per subproject (build files), where the
    // plugin is on the script classpath and its extension accessor exists.
}

fun compareVersions(a: List<Int>, b: List<Int>): Int {
    for (i in 0 until minOf(a.size, b.size)) {
        if (a[i] != b[i]) return a[i].compareTo(b[i])
    }
    return a.size.compareTo(b.size)
}
