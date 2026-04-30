plugins {
	alias(libs.plugins.spring.boot)
	alias(libs.plugins.spring.dependency.management)
	java
}

group = "dev.ayam"
version = "0.0.1-SNAPSHOT"

java {
	toolchain {
		languageVersion = JavaLanguageVersion.of(libs.versions.java.get())
	}
}

repositories {
	mavenCentral()
	maven { url = uri("https://build.shibboleth.net/maven/releases") }
}

dependencies {
	implementation(libs.spring.boot.starter.web)
	implementation(libs.spring.boot.starter.security)
	implementation(libs.spring.boot.starter.data.jdbc)
	implementation(libs.spring.boot.starter.ldap)
	implementation(libs.spring.boot.starter.security.oauth2.resource.server)
	implementation(libs.spring.boot.starter.validation)
	implementation(libs.spring.boot.flyway)
	implementation(libs.bouncycastle.provider)
	runtimeOnly(libs.h2)
	testImplementation(libs.spring.boot.starter.test)
	testImplementation(libs.spring.security.test)
	testRuntimeOnly(libs.junit.platform.launcher)
}

tasks.withType<Test> {
	useJUnitPlatform()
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
