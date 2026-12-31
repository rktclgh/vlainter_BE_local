plugins {
	kotlin("jvm") version "2.3.21"
	kotlin("plugin.spring") version "2.3.21"
	id("org.springframework.boot") version "4.1.3"
	id("io.spring.dependency-management") version "1.1.7"
	kotlin("plugin.jpa") version "2.3.21"
}

group = "com.cw"
version = "0.0.1-SNAPSHOT"
description = "BackEnd Server For VlanInter"

java {
	toolchain {
		languageVersion = JavaLanguageVersion.of(21)
	}
}

repositories {
	mavenCentral()
}

// Spring Boot 4.1.3 BOM 기본값이 기존 보안 패치 버전보다 낮은 항목만 유지한다.
// - jackson-2-bom: Jackson 2는 jjwt-jackson, springdoc(swagger-core), youtube-transcript-api 내부에서만 쓰인다 (Boot 기본값 2.21.8).
// - log4j2: Boot 기본값 2.25.5.
// - tomcat: Boot 기본값 11.0.27.
extra["jackson-2-bom.version"] = "2.21.9"
extra["log4j2.version"] = "2.25.6"
extra["tomcat.version"] = "11.0.30"

dependencies {
	implementation("org.springframework.boot:spring-boot-starter-data-jpa")
	implementation("org.springframework.boot:spring-boot-starter-jdbc")
	implementation("org.springframework.boot:spring-boot-starter-data-redis")
	implementation("org.springframework.boot:spring-boot-starter-security")
	implementation("org.springframework.boot:spring-boot-starter-mail")
	implementation("org.springframework.boot:spring-boot-starter-webmvc")
	implementation("org.springframework.boot:spring-boot-starter-restclient")
	implementation("org.springframework.boot:spring-boot-starter-actuator")
	implementation("software.amazon.awssdk:s3:2.33.0") {
		exclude(group = "commons-logging", module = "commons-logging")
	}
	implementation("software.amazon.awssdk:bedrockruntime:2.33.0") {
		exclude(group = "commons-logging", module = "commons-logging")
	}
	implementation("org.apache.pdfbox:pdfbox:2.0.32") {
		exclude(group = "commons-logging", module = "commons-logging")
	}
	implementation("org.apache.poi:poi-ooxml:5.5.1") {
		exclude(group = "commons-logging", module = "commons-logging")
	}
	implementation("tools.jackson.module:jackson-module-kotlin")
	implementation("org.apache.commons:commons-lang3")
	implementation("io.jsonwebtoken:jjwt-api:0.12.6")
	implementation("org.jetbrains.kotlin:kotlin-reflect")
	implementation("io.github.thoroldvix:youtube-transcript-api:0.4.0")
	developmentOnly("org.springframework.boot:spring-boot-devtools")
	runtimeOnly("com.h2database:h2")
	runtimeOnly("org.postgresql:postgresql")
	runtimeOnly("io.jsonwebtoken:jjwt-impl:0.12.6")
	runtimeOnly("io.jsonwebtoken:jjwt-jackson:0.12.6")
	testImplementation("org.springframework.boot:spring-boot-starter-test")
	testImplementation("org.jetbrains.kotlin:kotlin-test-junit5")
	testRuntimeOnly("org.junit.platform:junit-platform-launcher")

    // Swagger UI 및 OpenAPI 3.0 문서화
    implementation("io.swagger.core.v3:swagger-annotations:2.2.55")
    implementation("org.springdoc:springdoc-openapi-starter-webmvc-ui:3.1.1")
}

kotlin {
	compilerOptions {
		freeCompilerArgs.addAll("-Xjsr305=strict", "-Xannotation-default-target=param-property")
	}
}

allOpen {
	annotation("jakarta.persistence.Entity")
	annotation("jakarta.persistence.MappedSuperclass")
	annotation("jakarta.persistence.Embeddable")
}

tasks.withType<Test> {
	useJUnitPlatform()
	systemProperty("spring.datasource.url", "jdbc:h2:mem:vlainter-test;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE")
	systemProperty("spring.datasource.driver-class-name", "org.h2.Driver")
	systemProperty("spring.datasource.username", "sa")
	systemProperty("spring.datasource.password", "")
	systemProperty("spring.jpa.hibernate.ddl-auto", "create-drop")
	systemProperty("spring.jpa.show-sql", "false")
}

tasks.named<org.springframework.boot.gradle.tasks.run.BootRun>("bootRun") {
	// DevTools restart 환경에서 application.properties의 optional:file:.env import만으로는
	// 로컬 .env 로딩이 불안정할 수 있어 bootRun 시 추가 위치를 명시한다.
	if (file(".env").exists()) {
		systemProperty("spring.config.additional-location", "file:./.env[.properties]")
	}
}
