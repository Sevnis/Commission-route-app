plugins {
    alias(libs.plugins.spotbugs)
}

dependencies {
    implementation(libs.wiremock)
    testImplementation(platform(libs.junit.bom))
    testImplementation(libs.junit.jupiter)
    testRuntimeOnly(libs.junit.platform.launcher)
}

// Compile to the WireMock standalone runtime level (17), not the host JDK 25:
// extension bytecode must load inside WireMock's JVM (spec doc 04 §6 / T1 spike).
tasks.withType<JavaCompile>().configureEach {
    options.release.set(17)
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
    environment("VENDOR_API_KEY", "env-secret-key")
    environment("MOCK_FAILURE_RATE", "0")
    environment("MOCK_BLANK_THING", "")
}

spotbugs {
    effort.set(com.github.spotbugs.snom.Effort.MAX)
    reportLevel.set(com.github.spotbugs.snom.Confidence.MEDIUM)
}

dependencies {
    add("spotbugsPlugins", "com.h3xstream.findsecbugs:findsecbugs-plugin:${libs.versions.findsecbugs.get()}")
}

// Stage the transformer's runtime deps next to the extension jar
// for the Docker image's extensions directory (official wiremock image
// puts /var/wiremock/extensions/* on the classpath).
tasks.register<Copy>("stageExtensionDeps") {
    from(configurations.runtimeClasspath.get()) { include("jackson-*.jar") }
    into(layout.buildDirectory.dir("extensions"))
}
