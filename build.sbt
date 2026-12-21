import uk.gov.hmrc.DefaultBuildSettings
import uk.gov.hmrc.DefaultBuildSettings.targetJvm

ThisBuild / scalaVersion := "3.10.1"
ThisBuild / targetJvm := "jvm-21"
ThisBuild / majorVersion := 1

lazy val microservice =
  Project("estates", file("."))
    .enablePlugins(PlayScala, SbtDistributablesPlugin)
    .disablePlugins(JUnitXmlReportPlugin) // Required to prevent https://github.com/scalatest/scalatest/issues/1427
    .settings(
      libraryDependencies ++= AppDependencies(),
      PlayKeys.playDefaultPort := 8832,
      CodeCoverageSettings(),
      scalacOptions ++= Seq(
        "-Wconf:src=routes/.*:s",
        "-feature",
        "-Wconf:msg=method ArrowAssoc in object Predef is deprecated:silent",
        "-Wconf:msg=class ArrowAssoc is deprecated:silent",
        "-Wconf:msg=unused explicit parameter:silent"
      )
    )
    .settings(inConfig(Test)(testSettings))

lazy val testSettings: Seq[Def.Setting[?]] = Seq(
  fork := true,
  javaOptions ++= Seq(
    "-Dconfig.resource=test.application.conf",
    "-Dlogger.resource=logback-test.xml"
  )
)

lazy val it =
  project
    .enablePlugins(PlayScala)
    .dependsOn(microservice % "test->test")
    .settings(DefaultBuildSettings.itSettings())

addCommandAlias("scalafmtAll", "all scalafmtSbt scalafmt Test/scalafmt it/Test/scalafmt")
