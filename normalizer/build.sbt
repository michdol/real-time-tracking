ThisBuild / scalaVersion := "3.6.3"
ThisBuild / version := "0.1.0"

// Confluent repository is required for Kafka Protobuf Schema Registry serializers
resolvers += "Confluent" at "https://packages.confluent.io/maven/"

val circeVersion = "0.14.10"
val fs2KafkaVersion = "4.3.0"
val awsSdkVersion = "2.60.0"
val testcontainersVersion = "0.44.1"

lazy val IntegrationTest = config("it") extend Test

lazy val root = (project in file("."))
  .configs(IntegrationTest)
  .enablePlugins(JavaAppPackaging)
  .settings(
    inConfig(IntegrationTest)(Defaults.testTasks),
    // Unit tests skip *IntegrationSuite
    Test / testOptions += Tests
      .Filter(name => !name.endsWith("IntegrationSuite")),
    // Integration tests run ONLY *IntegrationSuite
    IntegrationTest / testOptions := Seq(
      Tests.Filter(name => name.endsWith("IntegrationSuite"))
    ),
    name := "normalizer",
    libraryDependencies ++= Seq(
      // Cats Effect & FS2 Streaming
      "org.typelevel" %% "cats-effect" % "3.5.7",
      "org.typelevel" %% "fs2-kafka" % fs2KafkaVersion,

      // Confluent Schema Registry + Protobuf Serializer
      "io.confluent" % "kafka-protobuf-serializer" % "8.4.1",
      "com.thesamet.scalapb" %% "scalapb-runtime" % scalapb.compiler.Version.scalapbVersion % "protobuf",

      // AWS DynamoDB Async Client (Java SDK v2)
      "software.amazon.awssdk" % "dynamodb" % awsSdkVersion,

      // JSON parsing for raw incoming events
      "io.circe" %% "circe-core" % circeVersion,
      "io.circe" %% "circe-generic" % circeVersion,
      "io.circe" %% "circe-parser" % circeVersion,

      // Logging
      "org.typelevel" %% "log4cats-slf4j" % "2.7.0",
      "ch.qos.logback" % "logback-classic" % "1.5.16",

      // Metrics
      "org.typelevel" %% "otel4s-oteljava" % "0.11.2",
      "io.opentelemetry" % "opentelemetry-exporter-prometheus" % "1.43.0-alpha",
      "io.opentelemetry" % "opentelemetry-sdk-extension-autoconfigure" % "1.43.0",

      // Testing (MUnit + Cats Effect + Testcontainers for LocalStack & Kafka)
      "org.scalameta" %% "munit" % "1.0.4" % Test,
      "org.typelevel" %% "munit-cats-effect" % "2.0.0" % Test,
      "com.dimafeng" %% "testcontainers-scala-munit" % testcontainersVersion % Test,
      "com.dimafeng" %% "testcontainers-scala-localstack" % testcontainersVersion % Test,
      "com.dimafeng" %% "testcontainers-scala-kafka" % testcontainersVersion % Test
    ),

    // Compile .proto files into Scala 3 case classes
    Compile / PB.targets := Seq(
      scalapb.gen(scala3Sources =
        true
      ) -> (Compile / sourceManaged).value / "scalapb"
    ),

    // Merge strategy for building a clean fat JAR via `sbt assembly`
    assembly / assemblyMergeStrategy := {
      case PathList("META-INF", "services", _*) => MergeStrategy.concat
      case PathList("META-INF", _*)             => MergeStrategy.discard
      case "module-info.class"                  => MergeStrategy.discard
      case PathList("google", "protobuf", _*)   => MergeStrategy.first
      case x => (assembly / assemblyMergeStrategy).value(x)
    },
    assembly / assemblyJarName := "normalizer.jar",

    // Don't compile docs to speedup local dev env
    Compile / doc / sources := Seq.empty,
    Compile / packageDoc / publishArtifact := false
  )

scalacOptions ++= Seq(
  "-deprecation",
  "-feature",
  "-Wunused:all"
)

addCommandAlias("testIt", "IntegrationTest / test")
addCommandAlias("testAll", ";test;IntegrationTest / test")
