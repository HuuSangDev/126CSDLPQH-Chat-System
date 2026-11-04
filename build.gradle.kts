plugins {
	java
	id("org.springframework.boot") version "4.0.9"
	id("io.spring.dependency-management") version "1.1.7"
}

group = "com.mongo"
version = "0.0.1-SNAPSHOT"

java {
	toolchain {
		languageVersion = JavaLanguageVersion.of(21)
	}
}

repositories {
	mavenCentral()
}

dependencies {
	// Spring Data MongoDB
	implementation("org.springframework.boot:spring-boot-starter-data-mongodb")
	implementation("org.springframework.boot:spring-boot-starter-security")
	implementation("org.springframework.boot:spring-boot-starter-webmvc")
	implementation("org.springframework.boot:spring-boot-starter-validation")

	// Jackson Databind
	implementation("com.fasterxml.jackson.core:jackson-databind")

	// JWT handling via Nimbus JOSE JWT
	implementation("com.nimbusds:nimbus-jose-jwt:10.4")

	// Mongock migration for MongoDB
	implementation(platform("io.mongock:mongock-bom:5.4.4"))
	implementation("io.mongock:mongock-springboot-v3")
	implementation("io.mongock:mongodb-springdata-v4-driver")

	// MapStruct for DTO mapping
	implementation("org.mapstruct:mapstruct:1.6.3")

	implementation("org.springframework.boot:spring-boot-starter-websocket")

	// Lombok
	compileOnly("org.projectlombok:lombok")
	annotationProcessor("org.projectlombok:lombok")
	annotationProcessor("org.projectlombok:lombok-mapstruct-binding:0.2.0")
	annotationProcessor("org.mapstruct:mapstruct-processor:1.6.3")

	testImplementation("org.springframework.boot:spring-boot-starter-data-mongodb-test")
	testImplementation("org.springframework.boot:spring-boot-starter-security-test")
	testImplementation("org.springframework.boot:spring-boot-starter-webmvc-test")
	testCompileOnly("org.projectlombok:lombok")
	testRuntimeOnly("org.junit.platform:junit-platform-launcher")
	testAnnotationProcessor("org.projectlombok:lombok")
	testAnnotationProcessor("org.mapstruct:mapstruct-processor:1.6.3")

}

tasks.withType<Test> {
	useJUnitPlatform()

	// Tự động nạp biến môi trường từ .env khi chạy test từ Terminal
	file(".env").takeIf { it.exists() }?.readLines()?.forEach { line ->
		val trimmed = line.trim()
		if (trimmed.isNotEmpty() && !trimmed.startsWith("#") && trimmed.contains("=")) {
			val parts = trimmed.split("=", limit = 2)
			if (parts.size == 2) {
				environment(parts[0].trim(), parts[1].trim())
			}
		}
	}
}
