plugins {
    alias(libs.plugins.spring.boot)
    alias(libs.plugins.spring.dep.mgmt)
    alias(libs.plugins.spotbugs)
}

dependencies {
    implementation("org.springframework.boot:spring-boot-starter-webmvc")
    implementation("org.springframework.boot:spring-boot-starter-validation")
    implementation("org.springframework.boot:spring-boot-starter-actuator")
    // Core Resilience4j wired in Java (spec doc 05 §2): Retry wraps the
    // circuit breaker so each attempt is counted. No Boot starter/AOP.
    implementation(libs.resilience4j.retry)
    implementation(libs.resilience4j.circuitbreaker)
    compileOnly(libs.spotbugs.annotations)
    testCompileOnly(libs.spotbugs.annotations)
    // Lombok for generated constructors/loggers in plain classes only; records untouched.
    compileOnly(libs.lombok)
    annotationProcessor(libs.lombok)
    testCompileOnly(libs.lombok)
    testAnnotationProcessor(libs.lombok)

    testImplementation("org.springframework.boot:spring-boot-starter-test")
    testImplementation("org.springframework.boot:spring-boot-starter-webmvc-test")
    testImplementation(libs.wiremock.standalone)
    testImplementation(libs.archunit.junit6)
    // T9: Testcontainers against the dockerised vendor-mock (pinned aligned
    // pair; Boot BOM does not manage the junit-jupiter artifact version, and
    // the Jupiter extension is not published for Testcontainers 2.x).
    testImplementation("org.testcontainers:testcontainers:1.21.4")
    testImplementation("org.testcontainers:junit-jupiter:1.21.4")
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
    // Production management port is fixed at 8081; tests bind an ephemeral port.
    systemProperty("management.server.port", "0")
}

spotbugs {
    effort.set(com.github.spotbugs.snom.Effort.MAX)
    reportLevel.set(com.github.spotbugs.snom.Confidence.MEDIUM)
}

dependencies {
    add("spotbugsPlugins", "com.h3xstream.findsecbugs:findsecbugs-plugin:${libs.versions.findsecbugs.get()}")
}

// Only allowed coverage exclusion (spec doc 07 §4): application start class.
tasks.withType<org.gradle.testing.jacoco.tasks.JacocoCoverageVerification>().configureEach {
    classDirectories.setFrom(
        classDirectories.files.map { fileTree(it) { exclude("**/CommissionQuoteApplication.class") } }
    )
}
tasks.withType<org.gradle.testing.jacoco.tasks.JacocoReport>().configureEach {
    classDirectories.setFrom(
        classDirectories.files.map { fileTree(it) { exclude("**/CommissionQuoteApplication.class") } }
    )
}

// /actuator/info content (spec doc 05 §5): build version via Boot's BuildInfo task,
// git commit via a small generated git.properties. Both land on the main classpath;
// git.properties falls back to "unknown" when .git is absent (Docker build context).

val bootBuildInfo by
    tasks.registering(org.springframework.boot.gradle.tasks.buildinfo.BuildInfo::class) {
      destinationDir.set(layout.buildDirectory.dir("generated/build-info"))
      filename.set("META-INF/build-info.properties")
      properties {
        artifact.set(project.name)
        group.set(project.group.toString())
        name.set(project.name)
        version.set(project.version.toString())
      }
    }

val generateGitProperties by
    tasks.registering {
      val outputDir = layout.buildDirectory.dir("generated/git-info")
      outputs.dir(outputDir)
      doLast {
        val gitDir = rootProject.file(".git")
        val commit =
            if (gitDir.exists()) {
              try {
                providers
                    .exec { commandLine("git", "rev-parse", "HEAD") }
                    .standardOutput
                    .asText
                    .get()
                    .trim()
                    .ifBlank { "unknown" }
              } catch (e: Exception) {
                "unknown"
              }
            } else {
              "unknown"
            }
        val dir = outputDir.get().asFile
        dir.mkdirs()
        dir.resolve("git.properties").writeText(
            "git.commit.id=$commit\ngit.commit.id.abbrev=${commit.take(7)}\n")
      }
    }

the<org.gradle.api.tasks.SourceSetContainer>().named("main") {
  resources.srcDir(bootBuildInfo.flatMap { it.destinationDir })
  resources.srcDir(generateGitProperties)
}