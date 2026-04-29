plugins {
    alias(libs.plugins.micronaut.application)
    alias(libs.plugins.shadow)
    alias(libs.plugins.micronaut.aot)
}

version = "0.1"
group = "backend"

repositories {
    mavenCentral()
}

dependencies {
    annotationProcessor(libs.micronaut.http.validation)
    annotationProcessor(libs.micronaut.serde.processor)
    annotationProcessor(libs.micronaut.data.processor)
    implementation(libs.micronaut.serde.jackson)
    implementation(libs.micronaut.security.jwt)
    implementation(libs.micronaut.security.ldap)
    implementation(libs.micronaut.security.oauth2)
    implementation(libs.reactor.core)
    implementation(libs.micronaut.data.jdbc)
    implementation(libs.micronaut.flyway)
    implementation(libs.micronaut.jdbc.hikari)
    compileOnly(libs.micronaut.http.client)
    runtimeOnly(libs.logback.classic)
    runtimeOnly(libs.h2)
    testImplementation(libs.micronaut.http.client)
    testRuntimeOnly(libs.junit.platform.launcher)
}

application {
    mainClass = "backend.Application"
}

java {
    sourceCompatibility = JavaVersion.toVersion("25")
    targetCompatibility = JavaVersion.toVersion("25")
}

graalvmNative.toolchainDetection = false

micronaut {
    runtime("netty")
    testRuntime("junit5")
    processing {
        incremental(true)
        annotations("backend.*")
    }
    aot {
        // Please review carefully the optimizations enabled below
        // Check https://micronaut-projects.github.io/micronaut-aot/latest/guide/ for more details
        optimizeServiceLoading = false
        convertYamlToJava = false
        precomputeOperations = true
        cacheEnvironment = true
        optimizeClassLoading = true
        deduceEnvironment = true
        optimizeNetty = true
        replaceLogbackXml = true
    }

}

tasks.named<io.micronaut.gradle.docker.NativeImageDockerfile>("dockerfileNative") {
    jdkVersion = "25"
}

val buildFrontend = tasks.register<Exec>("buildFrontend") {
    workingDir = file("../frontend")
    commandLine("bun", "run", "build")
}

val copyFrontend = tasks.register<Copy>("copyFrontend") {
    dependsOn(buildFrontend)
    from("../frontend/.output/public")
    into(layout.buildDirectory.dir("resources/main/public"))
}

tasks.named("processResources") {
    dependsOn(copyFrontend)
}

tasks.named("inspectRuntimeClasspath") {
    dependsOn(copyFrontend)
}

