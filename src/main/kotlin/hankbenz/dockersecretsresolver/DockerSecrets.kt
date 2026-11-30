package hankbenz.dockersecretsresolver

import org.springframework.core.env.ConfigurableEnvironment
import org.springframework.core.env.MapPropertySource
import org.springframework.core.env.StandardEnvironment
import java.io.IOException
import java.nio.file.Files
import java.nio.file.Path

/**
 * Loads Docker secrets from /run/secrets.
 *
 * The file name is the property name and the file contents are the value. Each file is
 * read directly. A config tree walks every entry, and a Compose file mount on Docker
 * Desktop is a directory whose listing fails with "Operation not supported".
 */
class DockerSecrets {
	fun apply(environment: ConfigurableEnvironment, directory: Path = SECRETS_DIRECTORY) {
		val secrets = readSecrets(directory)
		if (secrets.isEmpty()) {
			return
		}
		val source = MapPropertySource(PROPERTY_SOURCE_NAME, secrets)
		val sources = environment.propertySources
		if (sources.contains(StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME)) {
			sources.addAfter(StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME, source)
		} else {
			sources.addFirst(source)
		}
	}

	fun readSecrets(directory: Path): Map<String, Any> {
		if (!Files.isDirectory(directory)) {
			return emptyMap()
		}
		val secrets = linkedMapOf<String, Any>()
		Files.newDirectoryStream(directory).use { stream ->
			for (path in stream) {
				val value = readSecret(path) ?: continue
				secrets[path.fileName.toString()] = value
			}
		}
		return secrets
	}

	private fun readSecret(path: Path): String? {
		return try {
			trimSingleTrailingNewLine(Files.readString(path))
		} catch (_: IOException) {
			null
		}
	}

	internal fun trimSingleTrailingNewLine(value: String): String {
		if (!value.endsWith("\n")) {
			return value
		}
		if (value.count { it == '\n' } != 1) {
			return value
		}
		return if (value.endsWith("\r\n")) value.dropLast(2) else value.dropLast(1)
	}

	companion object {
		val SECRETS_DIRECTORY: Path = Path.of("/run/secrets")
		const val PROPERTY_SOURCE_NAME = "dockerSecrets"
	}
}
