package hankbenz.dockersecretsresolver

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import org.springframework.boot.EnvironmentPostProcessor
import org.springframework.core.env.MapPropertySource
import org.springframework.core.env.StandardEnvironment
import org.springframework.core.io.support.SpringFactoriesLoader
import java.nio.file.Files
import java.nio.file.Path

class DockerSecretsTest {
	private val secrets = DockerSecrets()

	@TempDir
	lateinit var directory: Path

	@Test
	fun `a secret file name is the property and one trailing newline is removed`() {
		// Arrange
		Files.writeString(directory.resolve("spring.r2dbc.password"), "s3cret\n")
		Files.writeString(directory.resolve("spring.datasource.password"), "s3cret\r\n")
		val environment = StandardEnvironment()

		// Act
		secrets.apply(environment, directory)

		// Assert
		assertEquals("s3cret", environment.getProperty("spring.r2dbc.password"))
		assertEquals("s3cret", environment.getProperty("spring.datasource.password"))
	}

	@Test
	fun `a secret that contains more than one line keeps its trailing newline`() {
		// Arrange
		Files.writeString(directory.resolve("spring.flyway.password"), "line\nline\n")

		// Act
		val loaded = secrets.readSecrets(directory)

		// Assert
		assertEquals("line\nline\n", loaded["spring.flyway.password"])
	}

	@Test
	fun `a directory entry is not a property`() {
		// Arrange
		Files.createDirectory(directory.resolve("nested"))

		// Act
		val loaded = secrets.readSecrets(directory)

		// Assert
		assertFalse(loaded.containsKey("nested"))
	}

	@Test
	fun `a missing secrets directory adds nothing`() {
		// Arrange
		val environment = StandardEnvironment()
		val missing = directory.resolve("absent")

		// Act
		secrets.apply(environment, missing)

		// Assert
		assertNull(environment.propertySources.get("dockerSecrets"))
		assertNull(environment.getProperty("spring.r2dbc.password"))
	}

	@Test
	fun `secret properties sit below the system environment and above later sources`() {
		// Arrange
		Files.writeString(directory.resolve("spring.r2dbc.password"), "from-file")
		val environment = StandardEnvironment()
		environment.propertySources.addLast(
			MapPropertySource("later", mapOf("spring.r2dbc.password" to "from-later")),
		)

		// Act
		secrets.apply(environment, directory)

		// Assert
		assertEquals("from-file", environment.getProperty("spring.r2dbc.password"))
		val names = environment.propertySources.map { it.name }
		assertEquals(
			names.indexOf(StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME) + 1,
			names.indexOf("dockerSecrets"),
		)
	}

	@Test
	@Suppress("DEPRECATION")
	fun `the loader is registered for Spring Boot`() {
		// Act
		val names = SpringFactoriesLoader.loadFactoryNames(
			EnvironmentPostProcessor::class.java,
			DockerSecretsEnvironmentPostProcessor::class.java.classLoader,
		)

		// Assert
		assertTrue(names.contains(DockerSecretsEnvironmentPostProcessor::class.java.name))
	}
}
