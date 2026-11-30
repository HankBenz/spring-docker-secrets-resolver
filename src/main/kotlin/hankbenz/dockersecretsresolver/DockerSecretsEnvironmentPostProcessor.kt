package hankbenz.dockersecretsresolver

import org.springframework.boot.EnvironmentPostProcessor
import org.springframework.boot.SpringApplication
import org.springframework.core.env.ConfigurableEnvironment

class DockerSecretsEnvironmentPostProcessor : EnvironmentPostProcessor {
	override fun postProcessEnvironment(environment: ConfigurableEnvironment, application: SpringApplication) {
		DockerSecrets().apply(environment)
	}
}
