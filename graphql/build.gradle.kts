import com.vanniktech.maven.publish.JavadocJar
import com.vanniktech.maven.publish.KotlinMultiplatform
import kotlinx.kover.gradle.plugin.dsl.CoverageUnit
import org.jetbrains.dokka.gradle.DokkaTask
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
  alias(libs.plugins.kotlin.multiplatform)
  id("com.android.kotlin.multiplatform.library")
  alias(libs.plugins.kotlin.serialization)
  alias(libs.plugins.dokka)
  alias(libs.plugins.apollo.graphql)
  alias(libs.plugins.maven.publish)
  alias(libs.plugins.ksp)
  alias(libs.plugins.kotest)
  alias(libs.plugins.kover)
}

group = "xyz.mcxross.ksui"

kotlin {
  jvmToolchain(17)

  android {
    namespace = "xyz.mcxross.ksui"
    compileSdk = libs.versions.android.compileSdk.get().toInt()
    minSdk = libs.versions.android.minSdk.get().toInt()
  }

  iosX64()
  iosArm64()
  iosSimulatorArm64()

  js {
    browser {
      testTask {
        useKarma {
          useChromeHeadless()
          useSafari()
        }
      }
    }
    nodejs()
  }
  jvm {
    compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
    testRuns["test"].executionTask.configure { useJUnitPlatform() }
  }

  macosArm64()
  tvosArm64()
  watchosArm32()
  watchosArm64()

  applyDefaultHierarchyTemplate()

  targets.configureEach {
    compilations.configureEach {
      compileTaskProvider.configure {
        compilerOptions { freeCompilerArgs.add("-Xexpect-actual-classes") }
      }
    }
  }
  sourceSets {
    val androidJvmMain by creating {
      dependsOn(commonMain.get())
      dependencies { implementation(libs.bouncycastle.bcprov) }
    }
    val appleMain by getting { dependencies { implementation(libs.ktor.client.darwin) } }
    val androidMain by getting {
      dependsOn(androidJvmMain)
      dependencies {
        implementation(libs.ktor.client.okhttp)
        implementation(libs.androidx.credentials)
        implementation(libs.androidx.credentials.play)
        implementation(libs.play.services.identity.credentials)
        implementation(libs.fastkrypto.android)
      }
    }
    commonMain.dependencies {
      api(project(":ksui-core"))
      implementation(libs.ktor.client.core)
      implementation(libs.ktor.client.content.negotiation)
      implementation(libs.ktor.client.websockets)
      implementation(libs.ktor.client.logging)
      implementation(libs.ktor.serialization.kotlinx.json)
      implementation(libs.kotlinx.coroutines.core)
      implementation(libs.bcs)
      api(libs.apollo.runtime)
      implementation(libs.kotlin.result)
    }
    commonTest.dependencies {
      implementation(libs.apollo.testing.support)
      implementation(libs.ktor.client.mock)
      implementation(libs.kotlin.test)
      implementation(libs.kotlinx.coroutines.test)
      implementation(libs.kotest.framework.engine)
      implementation(libs.kotest.assertions.core)
    }
    jsMain.dependencies { implementation(libs.ktor.client.js) }
    val jvmMain by getting {
      dependsOn(androidJvmMain)
      dependencies {
        implementation(libs.ktor.client.cio)
        implementation(libs.logback.classic)
        implementation(libs.fastkrypto.jvm)
      }
    }
    val jvmTest by getting {
      dependencies {
        implementation(libs.kotest.runner.junit5)
        implementation(libs.kotlin.test.junit5)
      }
    }
    iosArm64Main.dependencies { implementation(libs.fastkrypto.iosarm64) }
    iosX64Main.dependencies { implementation(libs.fastkrypto.iosx64) }
    iosSimulatorArm64Main.dependencies { implementation(libs.fastkrypto.iossimulatorarm64) }
    macosArm64Main.dependencies { implementation(libs.fastkrypto.macosarm64) }
  }
}

java.toolchain.languageVersion.set(JavaLanguageVersion.of(17))

apollo {
  service("service") {
    packageName.set("xyz.mcxross.ksui.generated")
    generateDataBuilders.set(true)
  }
}

tasks.withType<DokkaTask>().configureEach {
  notCompatibleWithConfigurationCache("https://github.com/Kotlin/dokka/issues/2231")
}

tasks.withType<Test>().configureEach {
  val hasTestKey =
    providers.environmentVariable("KSUI_TEST_PRIVATE_KEY").map { it.isNotBlank() }.getOrElse(false)
  if (!hasTestKey) {
    exclude("**/e2e/**")
  }
}

kover {
  currentProject { createVariant("coverage") { add("jvm") } }
  reports {
    filters {
      excludes {
        classes(
          "xyz.mcxross.ksui.generated.*",
          "*\$\$serializer",
        )
      }
    }
    variant("coverage") {
      html {
        title = "Ksui GraphQL JVM coverage"
        htmlDir = layout.buildDirectory.dir("reports/kover/html")
      }
      xml {
        title = "Ksui GraphQL JVM coverage"
        xmlFile = layout.buildDirectory.file("reports/kover/report.xml")
      }
      log { header = "Ksui GraphQL JVM coverage" }
      verify {
        rule("GraphQL JVM coverage") {
          minBound(45)
          minBound(30, CoverageUnit.BRANCH)
        }
      }
    }
  }
}

dokka {
  moduleName.set("Ksui")
  dokkaPublications.html {
    suppressInheritedMembers.set(true)
    failOnWarning.set(true)
  }
  dokkaSourceSets {
    configureEach {
      includes.from("Module.md")
      sourceLink {
        localDirectory.set(file("commonMain/kotlin"))
        remoteUrl("https://github.com/mcxross/ksui/blob/master/graphql/src/commonMain/kotlin")
        remoteLineSuffix.set("#L")
      }
    }
  }
  dokkaPublications.html { outputDirectory.set(layout.buildDirectory.dir("dokka")) }

  pluginsConfiguration.html { footerMessage.set("(c) McXross") }
}

mavenPublishing {
  coordinates("xyz.mcxross.ksui", "ksui", version.toString())

  configure(
    KotlinMultiplatform(
      javadocJar = JavadocJar.Dokka("dokkaGenerate"),
      sourcesJar = true,
      androidVariantsToPublish = listOf("debug", "release"),
    )
  )

  pom {
    name.set("Ksui")
    description.set("Multiplatform SDK for the SUI blockchain")
    inceptionYear.set("2023")
    url.set("https://github.com/mcxross")
    licenses {
      license {
        name.set("The Apache License, Version 2.0")
        url.set("http://www.apache.org/licenses/LICENSE-2.0.txt")
        distribution.set("http://www.apache.org/licenses/LICENSE-2.0.txt")
      }
    }
    developers {
      developer {
        id.set("mcxross")
        name.set("Mcxross")
        email.set("oss@mcxross.xyz")
        url.set("https://mcxross.xyz/")
      }
    }
    scm {
      url.set("https://github.com/mcxross/ksui")
      connection.set("scm:git:ssh://github.com/mcxross/ksui.git")
      developerConnection.set("scm:git:ssh://github.com/mcxross/ksui.git")
    }
  }

  publishToMavenCentral(automaticRelease = true)

  signAllPublications()
}
