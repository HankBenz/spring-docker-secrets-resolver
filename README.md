# spring-docker-secrets-resolver

Loads [Docker Compose secrets](https://docs.docker.com/compose/how-tos/use-secrets/) from `/run/secrets` into the Spring `Environment`. The file name is the property name and the file contents are the value. A missing directory is ignored, so the same application starts outside Docker with no extra configuration.

The loader registers itself through `META-INF/spring.factories`. Adding the dependency is enough. There is no annotation, property, or `spring.config.import` to set.

## Requirements

- Java 17 or newer
- Spring Boot 4.0 (this build is compiled against 4.0.0). `spring-boot` is a `provided` dependency, so the application supplies it
- The processor implements `org.springframework.boot.EnvironmentPostProcessor`, the Spring Boot 4 type

Kotlin is an implementation detail. An application does not need the Kotlin plugin.

## Install

From this repository:

```bash
mvn install
```

That writes `hankbenz:spring-docker-secrets-resolver:local` to both local repositories:

- `~/.m2/repository`
- `~/.m2x/repository`

`~/.m2` is the default Maven install. The `~/.m2x` copy is a second install, for builds that keep shared local libraries separate from the main Maven cache. Point those builds at `~/.m2x/repository`.

```xml
<dependency>
	<groupId>hankbenz</groupId>
	<artifactId>spring-docker-secrets-resolver</artifactId>
	<version>local</version>
</dependency>
```

## Docker Compose

Name each secret after the Spring property it should set. Compose mounts that name as a file under `/run/secrets`.

```yaml
services:
  app:
    image: my-app
    secrets:
      - spring.r2dbc.password

secrets:
  spring.r2dbc.password:
    file: ./secrets/r2dbc-password
```

`./secrets/r2dbc-password` on the host can contain a single line:

```text
s3cret
```

Inside the container the file is `/run/secrets/spring.r2dbc.password`, and Spring sees `spring.r2dbc.password=s3cret`. `@ConfigurationProperties`, `@Value`, and `${spring.r2dbc.password}` all read it, because the value is added before the application context refreshes.

The file name in `/run/secrets` is what matters. Compose uses the secret name as that file name. Set `target` when the property name and the secret name differ:

```yaml
services:
  app:
    secrets:
      - source: r2dbc-password
        target: spring.r2dbc.password

secrets:
  r2dbc-password:
    file: ./secrets/r2dbc-password
```

A secret can also keep a short name and be referenced from configuration. A file `/run/secrets/db_password` defines the property `db_password`:

```yaml
spring:
  r2dbc:
    password: ${db_password}
```

## Property source

When `/run/secrets` exists and contains at least one readable secret, the loader adds a `MapPropertySource` named `dockerSecrets`.

It is inserted immediately after `systemEnvironment`:

1. System properties and environment variables override a secret of the same name.
2. A secret overrides property sources below that position, including `application.properties` and `application.yml`.
3. If `systemEnvironment` is absent, `dockerSecrets` is added first.

An empty directory adds nothing, same as a missing directory. Inspect the source by name (`dockerSecrets`) in the environment. Its values are ordinary properties, so a dump of the environment shows them.

## Values

Each entry directly under `/run/secrets` is read with `Files.readString`. The loader does not walk into the entry.

A single trailing newline is removed, so a file written as `s3cret\n` or `s3cret\r\n` becomes `s3cret`. A value that contains more than one newline is kept as read, including a trailing newline. That leaves PEM keys and other multi-line secrets intact.

Entries that cannot be read are skipped. A directory is not a property. One unreadable entry does not stop the others, and it does not fail startup.

## Why files are read directly

Spring Boot can import a directory with `spring.config.import=configtree:/run/secrets/`. A config tree lists every entry it finds. On Docker Desktop, a Compose file mount is a directory whose listing fails with `Operation not supported`. Reading each secret file on its own avoids that listing.

## Build

The build enforces Java 17.

```bash
mvn test
mvn install
```

## Calling the loader directly

`DockerSecretsEnvironmentPostProcessor` delegates to `DockerSecrets`. Tests can point that class at a temporary directory instead of `/run/secrets`:

```kotlin
import hankbenz.dockersecretsresolver.DockerSecrets

DockerSecrets().apply(environment, directory)
```

`readSecrets(directory)` returns the map that would be added, without touching an environment. The default directory is `DockerSecrets.SECRETS_DIRECTORY` (`/run/secrets`).
