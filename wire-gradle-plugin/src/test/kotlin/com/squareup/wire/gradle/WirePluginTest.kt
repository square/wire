/*
 * Copyright (C) 2023 Square, Inc.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
@file:Suppress("UsePropertyAccessSyntax")

package com.squareup.wire.gradle

import assertk.Assert
import assertk.all
import assertk.assertThat
import assertk.assertions.contains
import assertk.assertions.containsExactly
import assertk.assertions.doesNotContain
import assertk.assertions.exists
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import assertk.assertions.isFalse
import assertk.assertions.isIn
import assertk.assertions.isNotNull
import assertk.assertions.isNull
import assertk.assertions.isTrue
import assertk.assertions.support.expected
import com.squareup.wire.testing.withPlatformSlashes
import com.squareup.wire.wireVersion
import java.io.File
import java.io.IOException
import java.util.Properties
import java.util.zip.ZipFile
import kotlin.text.RegexOption.DOT_MATCHES_ALL
import kotlin.text.RegexOption.MULTILINE
import org.gradle.testkit.runner.GradleRunner
import org.gradle.testkit.runner.TaskOutcome
import org.junit.After
import org.junit.Ignore
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class WirePluginTest {

  @JvmField
  @Rule
  val tmpFolder = TemporaryFolder()

  @After
  fun clearOutputs() {
    // We clear outputs otherwise tests' tasks will be skip after their first execution.
    getOutputDirectories(File("src/test/projects")).forEach(::unsafeDelete)
  }

  @Test fun versionIsExposed() {
    assertThat(wireVersion).isNotNull()
  }

  @Test
  fun missingPlugin() {
    val fixtureRoot = File("src/test/projects/missing-plugin")

    val result = fixtureGradleRunner(fixtureRoot).buildAndFail()

    assertThat(result.task(":generateProtos")).isNull()
    assertThat(result.output).contains("Wire Gradle plugin applied in project ':' but unable to find either the Java, Kotlin, or Android plugin")
  }

  @Test
  fun importWithDotDotSegmentLogsWarning() {
    val fixtureRoot = File("src/test/projects/import-outside-proto-path")

    val result = fixtureGradleRunner(fixtureRoot).buildAndFail()

    assertThat(result.output).contains(
      "Import \"../shared/shared.proto\" is an absolute path or has a \"..\" segment.",
    )
  }

  @Test
  fun sourcePathDirDoesNotExistButProtoPathDoes() {
    val fixtureRoot = File("src/test/projects/sourcepath-nonexistent-srcdir-with-protopath")

    val result = fixtureGradleRunner(fixtureRoot).build()

    assertThat(result.task(":generateMainProtos")).isNotNull()
    assertThat(result.output).contains("NO-SOURCE")
  }

  @Test
  fun sourcePathDirDoesNotExist() {
    val fixtureRoot = File("src/test/projects/sourcepath-nonexistent-dir")

    val result = fixtureGradleRunner(fixtureRoot).build()

    assertThat(result.task(":generateMainProtos")?.getOutcome())
      .isEqualTo(TaskOutcome.NO_SOURCE)
  }

  @Test
  fun sourcePathSrcDirDoesNotExist() {
    val fixtureRoot = File("src/test/projects/sourcepath-nonexistent-srcdir")

    val result = fixtureGradleRunner(fixtureRoot).build()

    assertThat(result.task(":generateMainProtos")).isNotNull()
    assertThat(result.output).contains("NO-SOURCE")
  }

  @Ignore("Since bumping to Gradle8+, it doesn't seem to be working in tests but Benoît was able to make it work in the playground")
  @Test
  fun sourcePathBuildDir() {
    val fixtureRoot = File("src/test/projects/sourcepath-build-dir")

    val result = fixtureGradleRunner(fixtureRoot).withDebug(false).build()
    assertThat(result.task(":copyProtos")).isNotNull()
    assertThat(result.task(":generateProtos")).isNotNull()
    assertThat(result.output).all {
      contains("Writing com.squareup.geology.Period")
      contains("src/test/projects/sourcepath-build-dir/build/generated/source/wire".withPlatformSlashes())
    }
  }

  @Test
  fun requireTarget() {
    val fixtureRoot = File("src/test/projects/require-target")

    val result = fixtureGradleRunner(fixtureRoot).buildAndFail()

    val task = result.task(":generateProtos")
    assertThat(task).isNull()
    assertThat(result.output)
      .contains("At least one target must be provided for project")
  }

  @Test
  fun useDefaultSourcePath() {
    val fixtureRoot = File("src/test/projects/sourcepath-default")
    val outputRoot = File(fixtureRoot, "build/generated/source/wire")

    val result = fixtureGradleRunner(fixtureRoot).build()

    val task = result.task(":generateProtos")
    assertThat(task).isNotNull()
    assertThat(File(outputRoot, "com/squareup/dinosaurs/Dinosaur.java")).exists()
    assertThat(File(outputRoot, "com/squareup/geology/Period.java")).exists()
  }

  @Test
  fun dryRun() {
    val fixtureRoot = File("src/test/projects/dry-run")
    val outputRoot = File(fixtureRoot, "build/generated/source/wire")

    val result = fixtureGradleRunner(fixtureRoot).build()

    val task = result.task(":generateProtos")
    assertThat(task).isNotNull()

    // We didn't generate any file.
    assertThat(outputRoot.walk().toList().filter { it.isFile }).isEmpty()
  }

  @Test
  fun sourcePathWithoutSources() {
    val fixtureRoot = File("src/test/projects/sourcepath-no-sources")

    val result = fixtureGradleRunner(fixtureRoot).buildAndFail()

    val task = result.task(":generateMainProtos")
    assertThat(task).isNotNull()
    assertThat(result.output).contains("no sources")
  }

  @Test
  fun sourcePathStringShouldNotBeRegularFile() {
    val fixtureRoot = File("src/test/projects/sourcepath-file")

    val result = fixtureGradleRunner(fixtureRoot).buildAndFail()

    assertThat(result.task(":generateProtos")).isNull()
    assertThat(result.output)
      .contains(
        """
        |Invalid path string: "src/main/proto/squareup/geology/period.proto".
        |For individual files, use the following syntax:
        |wire {
        |  sourcePath {
        |    srcDir("dirPath")
        |    include("relativePath")
        |  }
        |}
        """.trimMargin().withPlatformSlashes(),
      )
  }

  @Test
  fun sourcePathStringShouldNotBeUri() {
    val fixtureRoot = File("src/test/projects/sourcepath-uri")

    val result = fixtureGradleRunner(fixtureRoot).buildAndFail()

    assertThat(result.task(":generateProtos")).isNull()
    assertThat(result.output)
      .contains(
        """Cannot resolve external dependency http://www.squareup.com because no repositories are defined.""",
      )
  }

  @Test
  fun sourcePathDir() {
    val fixtureRoot = File("src/test/projects/sourcepath-dir")
    val outputRoot = File(fixtureRoot, "build/generated/source/wire")

    val result = fixtureGradleRunner(fixtureRoot).build()

    assertThat(result.task(":generateProtos")).isNotNull()
    assertThat(File(outputRoot, "com/squareup/dinosaurs/Dinosaur.java")).exists()
    assertThat(File(outputRoot, "com/squareup/geology/Period.java")).exists()
  }

  @Test
  fun sourcePathMavenCoordinates() {
    val fixtureRoot = File("src/test/projects/sourcepath-maven")
    val outputRoot = File(fixtureRoot, "build/generated/source/wire")

    val result = fixtureGradleRunner(fixtureRoot).build()

    assertThat(result.task(":generateProtos")).isNotNull()
    assertThat(File(outputRoot, "com/squareup/dinosaurs/Dinosaur.java")).exists()
    assertThat(File(outputRoot, "com/squareup/geology/Period.java")).exists()
  }

  @Ignore("Probable ClassLoader problem which makes the test fails")
  @Test
  fun listener() {
    val fixtureRoot = File("src/test/projects/listener")

    val result = fixtureGradleRunner(fixtureRoot).build()
    assertThat(result.output).all {
      contains("runStart")
      contains("loadSchemaStart")
      contains("loadSchemaSuccess")
      contains("treeShakeStart")
      contains("treeShakeEnd")
      contains("moveTypesStart")
      contains("moveTypesEnd")
      contains("schemaHandlersStart")
      contains("schemaHandlerStart")
      contains("schemaHandlerEnd")
      contains("schemaHandlersEnd")
      contains("runSuccess")
    }
  }

  @Test
  fun listenerNoSuchClass() {
    val fixtureRoot = File("src/test/projects/listener-no-such-class")

    val result = fixtureGradleRunner(fixtureRoot).buildAndFail()
    assertThat(result.output)
      .contains("Couldn't find EventListenerClass 'NoSuchClass'")
  }

  @Test
  fun sourcePathMavenCoordinatesSingleFile() {
    val fixtureRoot = File("src/test/projects/sourcepath-maven-single-file")
    val outputRoot = File(fixtureRoot, "build/generated/source/wire")

    val result = fixtureGradleRunner(fixtureRoot).build()

    assertThat(result.task(":generateProtos")).isNotNull()
    assertThat(File(outputRoot, "com/squareup/dinosaurs/Dinosaur.java")).doesNotExist()
    assertThat(File(outputRoot, "com/squareup/geology/Period.java")).exists()
  }

  @Test
  fun sourceTreeOneSrcDirOneFile() {
    val fixtureRoot = File("src/test/projects/sourcetree-one-srcdir-one-file")
    val outputRoot = File(fixtureRoot, "build/generated/source/wire")

    val result = fixtureGradleRunner(fixtureRoot).build()

    assertThat(result.task(":generateProtos")).isNotNull()
    assertThat(File(outputRoot, "com/squareup/geology/Period.java")).exists()
  }

  @Test
  fun sourceTreeOneSrcDirMultipleFiles() {
    val fixtureRoot = File("src/test/projects/sourcetree-one-srcdir-many-files")
    val outputRoot = File(fixtureRoot, "build/generated/source/wire")

    val result = fixtureGradleRunner(fixtureRoot).build()

    assertThat(result.task(":generateProtos")).isNotNull()
    assertThat(File(outputRoot, "com/squareup/dinosaurs/Dinosaur.java")).exists()
    assertThat(File(outputRoot, "com/squareup/geology/Period.java")).exists()
  }

  @Test
  fun rejectUnused() {
    val fixtureRoot = File("src/test/projects/reject-unused")

    val result = fixtureGradleRunner(fixtureRoot).buildAndFail()

    assertThat(result.task(":generateMainProtos")!!.outcome).isEqualTo(TaskOutcome.FAILED)
    assertThat(result.output)
      .contains(
        """
        |Unused element(s) in roots:
        |  squareup.dinosaurs.Dinosaur#height
        |  squareup.dinosaurs.Crustacean
        |Unused element(s) in prunes:
        |  squareup.mammals.Human
        """.trimMargin(),
      )
  }

  @Test
  fun sourceTreeMultipleSrcDirs() {
    val fixtureRoot = File("src/test/projects/sourcetree-many-srcdirs")
    val outputRoot = File(fixtureRoot, "build/generated/source/wire")

    val result = fixtureGradleRunner(fixtureRoot).build()

    assertThat(result.task(":generateProtos")).isNotNull()
    assertThat(File(outputRoot, "com/squareup/dinosaurs/Dinosaur.java")).exists()
    assertThat(File(outputRoot, "com/squareup/geology/Period.java")).exists()
  }

  @Test
  fun sourceJarLocalOneJarMultipleFiles() {
    val fixtureRoot = File("src/test/projects/sourcejar-local-many-files")
    val outputRoot = File(fixtureRoot, "build/generated/source/wire")

    val result = fixtureGradleRunner(fixtureRoot).build()

    assertThat(result.task(":generateProtos")).isNotNull()
    assertThat(File(outputRoot, "com/squareup/dinosaurs/Dinosaur.java")).exists()
    assertThat(File(outputRoot, "com/squareup/geology/Period.java")).exists()
  }

  @Test
  fun sourceJarLocalOneJarMultipleFilesIncludingNonProtos() {
    val fixtureRoot = File("src/test/projects/sourcejar-local-nonproto-file")
    val outputRoot = File(fixtureRoot, "build/generated/source/wire")

    val result = fixtureGradleRunner(fixtureRoot).build()

    assertThat(result.task(":generateProtos")).isNotNull()
    assertThat(File(outputRoot, "com/squareup/dinosaurs/Dinosaur.java")).exists()
    assertThat(File(outputRoot, "com/squareup/geology/Period.java")).exists()
  }

  @Test
  fun sourceJarLocalOneJarSingleFile() {
    val fixtureRoot = File("src/test/projects/sourcejar-local-single-file")
    val outputRoot = File(fixtureRoot, "build/generated/source/wire")

    val result = fixtureGradleRunner(fixtureRoot).build()

    assertThat(result.task(":generateProtos")).isNotNull()
    assertThat(File(outputRoot, "com/squareup/dinosaurs/Dinosaur.java")).doesNotExist()
    assertThat(File(outputRoot, "com/squareup/geology/Period.java")).exists()
  }

  @Test
  fun sourceJarMixedWithConflictingProtos() {
    val fixtureRoot = File("src/test/projects/sourcejar-mixed-conflicts")
    val outputRoot = File(fixtureRoot, "build/generated/source/wire")

    val result = fixtureGradleRunner(fixtureRoot).build()

    assertThat(result.task(":generateProtos")).isNotNull()
    assertThat(File(outputRoot, "com/squareup/dinosaurs/Dinosaur.java")).exists()
    assertThat(File(outputRoot, "com/squareup/geology/Period.java")).exists()
    assertThat(File(outputRoot, "com/excluded/Martian.java")).doesNotExist()
  }

  @Test
  fun sourceJarRemoteOneJarMultipleFiles() {
    val fixtureRoot = File("src/test/projects/sourcejar-remote-many-files")
    val outputRoot = File(fixtureRoot, "build/generated/source/wire")

    val result = fixtureGradleRunner(fixtureRoot).build()

    assertThat(result.task(":generateProtos")).isNotNull()
    assertThat(File(outputRoot, "com/squareup/dinosaurs/Dinosaur.java")).exists()
    assertThat(File(outputRoot, "com/squareup/geology/Period.java")).exists()
  }

  @Test
  fun sourceJarRemoteWildcardIncludes() {
    val fixtureRoot = File("src/test/projects/sourcejar-remote-wildcards")
    val outputRoot = File(fixtureRoot, "build/generated/source/wire")

    val result = fixtureGradleRunner(fixtureRoot).build()

    assertThat(result.task(":generateProtos")).isNotNull()
    assertThat(File(outputRoot, "com/squareup/dinosaurs/Dinosaur.java")).exists()
    assertThat(File(outputRoot, "com/squareup/geology/Period.java")).exists()
    assertThat(File(outputRoot, "com/excluded/Martian.java")).doesNotExist()
  }

  @Test
  fun sourceJarRemoteOneJarWithProtoPath() {
    val fixtureRoot = File("src/test/projects/sourcejar-remote-protopath")
    val outputRoot = File(fixtureRoot, "build/generated/source/wire")

    val result = fixtureGradleRunner(fixtureRoot).build()

    assertThat(result.task(":generateProtos")).isNotNull()
    assertThat(File(outputRoot, "com/squareup/dinosaurs/Dinosaur.java")).exists()
    assertThat(File(outputRoot, "com/squareup/geology/Period.java")).doesNotExist()
  }

  @Test
  fun sourceJarRemoteViaVersionCatalog() {
    val fixtureRoot = File("src/test/projects/sourcejar-remote-version-catalog")
    val outputRoot = File(fixtureRoot, "build/generated/source/wire")

    val result = fixtureGradleRunner(fixtureRoot).build()

    assertThat(result.task(":generateProtos")).isNotNull()
    assertThat(File(outputRoot, "com/squareup/geology/Period.java")).exists()
  }

  @Test
  fun sourceZipLocalOneZipWithProtoPath() {
    val fixtureRoot = File("src/test/projects/sourcezip-local-protopath")
    val outputRoot = File(fixtureRoot, "build/generated/source/wire")

    val result = fixtureGradleRunner(fixtureRoot).build()

    assertThat(result.task(":generateProtos")).isNotNull()
    assertThat(File(outputRoot, "com/squareup/dinosaurs/Dinosaur.java")).exists()
    assertThat(File(outputRoot, "com/squareup/geology/Period.java")).doesNotExist()
  }

  @Test
  fun sourceAarLocalOneAarWithProtoPath() {
    val fixtureRoot = File("src/test/projects/sourceaar-local-protopath")
    val outputRoot = File(fixtureRoot, "build/generated/source/wire")

    val result = fixtureGradleRunner(fixtureRoot).build()

    assertThat(result.task(":generateProtos")).isNotNull()
    assertThat(File(outputRoot, "com/squareup/dinosaurs/Dinosaur.java")).exists()
    assertThat(File(outputRoot, "com/squareup/geology/Period.java")).doesNotExist()
  }

  @Test
  fun projectDependencyViaTypesafeAccessor() {
    val fixtureRoot = File("src/test/projects/project-dependencies-typesafe-accessor")

    val result = fixtureGradleRunner(fixtureRoot).build()

    assertThat(result.task(":dinosaurs:generateMainProtos")?.outcome)
      .isIn(TaskOutcome.SUCCESS, TaskOutcome.UP_TO_DATE)
    val generatedProto1 = File(
      fixtureRoot,
      "dinosaurs/build/generated/source/wire/com/squareup/dinosaurs/Dinosaur.kt",
    )
    val generatedProto2 = File(
      fixtureRoot,
      "geology/build/generated/source/wire/com/squareup/geology/Period.kt",
    )
    val generatedProto3 = File(
      fixtureRoot,
      "dinosaurs/build/generated/source/wire/com/squareup/location/Continent.kt",
    )
    assertThat(generatedProto1).exists()
    assertThat(generatedProto2).exists()
    assertThat(generatedProto3).exists()

    val notExpected = File(
      fixtureRoot,
      "dinosaurs/build/generated/source/wire/com/squareup/location/Planet.kt",
    )
    assertThat(notExpected).doesNotExist()

    ZipFile(File(fixtureRoot, "geology/build/libs/geology.jar")).use {
      assertThat(it.getEntry("squareup/geology/period.proto")).isNotNull()
    }
  }

  @Test
  fun protoPathMavenCoordinates() {
    val fixtureRoot = File("src/test/projects/protopath-maven")
    val outputRoot = File(fixtureRoot, "build/generated/source/wire")

    val result = fixtureGradleRunner(fixtureRoot).build()

    assertThat(result.task(":generateProtos")).isNotNull()
    assertThat(File(outputRoot, "com/squareup/dinosaurs/Dinosaur.java")).doesNotExist()
    assertThat(File(outputRoot, "com/squareup/geology/Period.java")).doesNotExist()
    assertThat(File(outputRoot, "com/squareup/dinosaurs/Dig.java")).exists()
  }

  @Test
  fun differentJavaOutputDir() {
    val fixtureRoot = File("src/test/projects/different-java-out")
    val outputRoot = File(fixtureRoot, "custom")

    val result = fixtureGradleRunner(fixtureRoot).build()

    assertThat(result.task(":generateProtos")).isNotNull()
    assertThat(File(outputRoot, "com/squareup/geology/Period.java")).exists()
  }

  @Test
  fun differentKotlinOutputDir() {
    val fixtureRoot = File("src/test/projects/different-kotlin-out")
    val outputRoot = File(fixtureRoot, "custom")

    val result = fixtureGradleRunner(fixtureRoot).build()

    assertThat(result.task(":generateProtos")).isNotNull()
    assertThat(File(outputRoot, "com/squareup/geology/Period.kt")).exists()
  }

  @Test
  fun differentProtoOutputDir() {
    val fixtureRoot = File("src/test/projects/different-proto-out")
    val outputRoot = File(fixtureRoot, "custom")

    val result = fixtureGradleRunner(fixtureRoot).build()

    assertThat(result.task(":generateProtos")).isNotNull()
    assertThat(File(outputRoot, "squareup/geology/period.proto")).exists()
  }

  @Test
  fun kotlinTargetMissingKotlinPlugin() {
    val fixtureRoot = File("src/test/projects/missing-kotlin-plugin")

    val result = fixtureGradleRunner(fixtureRoot).buildAndFail()

    assertThat(result.task(":generateProtos")).isNull()
    assertThat(result.output)
      .contains(
        "Wire Gradle plugin applied in project ':' to generate Kotlin types but no supported Kotlin plugin was found",
      )
  }

  @Test
  fun rootKeepsField() {
    val fixtureRoot = File("src/test/projects/field-root")

    val result = fixtureGradleRunner(fixtureRoot).build()

    assertThat(result.task(":generateProtos")).isNotNull()

    assertThat(File(fixtureRoot, "build/generated/source/wire/com/squareup/geology/Period.kt")).doesNotExist()
    val generatedProto =
      File(fixtureRoot, "build/generated/source/wire/com/squareup/dinosaurs/Dinosaur.kt")
    assertThat(generatedProto).exists()

    val generatedProtoSource = generatedProto.readText()
    assertThat(fieldsFromProtoSource(generatedProtoSource)).containsExactly("val name")
  }

  @Test
  fun multipleRoots() {
    val fixtureRoot = File("src/test/projects/field-roots")

    val result = fixtureGradleRunner(fixtureRoot).build()

    assertThat(result.task(":generateProtos")).isNotNull()

    assertThat(File(fixtureRoot, "build/generated/source/wire/com/squareup/geology/Period.kt")).doesNotExist()
    val generatedProto =
      File(fixtureRoot, "build/generated/source/wire/com/squareup/dinosaurs/Dinosaur.kt")
    assertThat(generatedProto).exists()

    val generatedProtoSource = generatedProto.readText()
    assertThat(fieldsFromProtoSource(generatedProtoSource))
      .containsExactly("val name", "val length_meters")
  }

  @Test
  fun pruneRemovesField() {
    val fixtureRoot = File("src/test/projects/field-prune")
    val outputRoot = File(fixtureRoot, "build/generated/source/wire")

    val result = fixtureGradleRunner(fixtureRoot).build()

    assertThat(result.task(":generateProtos")).isNotNull()
    val actual = File(outputRoot, "com/squareup/dinosaurs/Dinosaur.kt")
    assertThat(actual).exists()
    assertThat(actual.readText())
      .doesNotContain("val name")
  }

  @Test
  fun multiplePrunes() {
    val fixtureRoot = File("src/test/projects/field-prunes")
    val outputRoot = File(fixtureRoot, "build/generated/source/wire")

    val result = fixtureGradleRunner(fixtureRoot).build()

    assertThat(result.task(":generateProtos")).isNotNull()
    val actual = File(outputRoot, "com/squareup/dinosaurs/Dinosaur.kt")
    assertThat(actual).exists()
    assertThat(actual.readText())
      .doesNotContain("val name", "val length_meters")
  }

  @Test
  fun ruleKeepsField() {
    val fixtureRoot = File("src/test/projects/field-rule-root")

    val result = fixtureGradleRunner(fixtureRoot).build()

    assertThat(result.task(":generateProtos")).isNotNull()

    assertThat(File(fixtureRoot, "build/generated/source/wire/com/squareup/geology/Period.kt")).doesNotExist()
    val generatedProto =
      File(fixtureRoot, "build/generated/source/wire/com/squareup/dinosaurs/Dinosaur.kt")
    assertThat(generatedProto).exists()

    val generatedProtoSource = generatedProto.readText()
    assertThat(fieldsFromProtoSource(generatedProtoSource)).containsExactly("val name")
  }

  @Test
  fun ruleRemovesField() {
    val fixtureRoot = File("src/test/projects/field-rule-prune")
    val outputRoot = File(fixtureRoot, "build/generated/source/wire")

    val result = fixtureGradleRunner(fixtureRoot).build()

    assertThat(result.task(":generateProtos")).isNotNull()
    assertThat(File(outputRoot, "com/squareup/geology/Period.kt")).exists()
    val actual = File(outputRoot, "com/squareup/dinosaurs/Dinosaur.kt")
    assertThat(actual).exists()
    assertThat(actual.readText()).doesNotContain("val name")
  }

  @Test
  fun javaProjectJavaProtos() {
    val fixtureRoot = File("src/test/projects/java-project-java-protos")
    val outputRoot = File(fixtureRoot, "build/generated/source/wire")

    val result = fixtureGradleRunner(fixtureRoot).build()

    assertThat(result.task(":generateMainProtos")).isNotNull()
    assertThat(File(outputRoot, "com/squareup/dinosaurs/Dinosaur.java")).exists()
    assertThat(File(outputRoot, "com/squareup/geology/Period.java")).exists()
  }

  @Test
  fun javaProjectKotlinProtos() {
    val fixtureRoot = File("src/test/projects/java-project-kotlin-protos")
    val outputRoot = File(fixtureRoot, "build/generated/source/wire")

    val result = fixtureGradleRunner(fixtureRoot).build()

    assertThat(result.task(":generateMainProtos")).isNotNull()
    assertThat(File(outputRoot, "com/squareup/dinosaurs/Dinosaur.kt")).exists()
    assertThat(File(outputRoot, "com/squareup/geology/Period.kt")).exists()
  }

  @Test
  fun kotlinProjectJavaProtos() {
    val fixtureRoot = File("src/test/projects/kotlin-project-java-protos")
    val outputRoot = File(fixtureRoot, "build/generated/source/wire")

    val result = fixtureGradleRunner(fixtureRoot).build()

    assertThat(result.task(":generateMainProtos")).isNotNull()
    assertThat(File(outputRoot, "com/squareup/dinosaurs/Dinosaur.java")).exists()
    assertThat(File(outputRoot, "com/squareup/geology/Period.java")).exists()
  }

  @Test
  fun kotlinProjectKotlinProtos() {
    val fixtureRoot = File("src/test/projects/kotlin-project-kotlin-protos")
    val outputRoot = File(fixtureRoot, "build/generated/source/wire")

    val result = fixtureGradleRunner(fixtureRoot).build()

    assertThat(result.task(":generateMainProtos")).isNotNull()
    assertThat(File(outputRoot, "com/squareup/dinosaurs/Dinosaur.kt")).exists()
    assertThat(File(outputRoot, "com/squareup/geology/Period.kt")).exists()
  }

  /**
   * Verifies that generated Kotlin sources are registered on the Kotlin source set so that
   * `compileKotlin` picks them up. This exercises the fallback path in
   * [com.squareup.wire.gradle.kotlin.registerKotlinGeneratedSources] for KGP < 2.3, where
   * `KotlinSourceSet.generatedKotlin` is not available and we fall back to `kotlin.srcDir()`.
   */
  @Test
  fun kotlinProjectKotlinProtosCompiles() {
    val fixtureRoot = File("src/test/projects/kotlin-project-kotlin-protos")

    val result = fixtureGradleRunner(fixtureRoot, "clean", "build").build()

    assertThat(result.task(":generateMainProtos")).isNotNull()
    assertThat(result.task(":compileKotlin")).isNotNull()
  }

  /**
   * Verifies that generated Kotlin sources are registered via `KotlinSourceSet.generatedKotlin`
   * (the API introduced experimentally in Kotlin 2.3) and that `compileKotlin` picks them up.
   * The fixture uses a hardcoded KGP 2.3.x dependency so that the new code path in
   * [com.squareup.wire.gradle.kotlin.registerKotlinGeneratedSources] is exercised.
   */
  @Test
  fun kotlinProjectKotlinProtosWithGeneratedKotlinApi() {
    val fixtureRoot = File("src/test/projects/kotlin-project-kotlin-protos-kgp23")

    val result = fixtureGradleRunner(fixtureRoot, "clean", "build").build()

    assertThat(result.task(":generateMainProtos")).isNotNull()
    assertThat(result.task(":compileKotlin")).isNotNull()
  }

  /**
   * Verifies that projects using KSP build even though `KotlinSourceSet.generatedKotlin` is
   * available. KSP doesn't know about `generatedKotlin`, so registering Wire's output there
   * hides it from symbol processors and drops the task dependency KSP builds used to get from
   * the `kotlin.srcDir()` registration, failing Gradle's dependency validation ("Task
   * ':kspKotlin' uses this output of task ':generateMainProtos' without declaring an explicit
   * or implicit dependency") when the output directory is also referenced from another source
   * set. Wire falls back to `kotlin.srcDir()` on such projects.
   */
  @Test
  fun kotlinProjectKotlinProtosWithGeneratedKotlinApiAndKsp() {
    val fixtureRoot = File("src/test/projects/kotlin-project-kotlin-protos-kgp23-ksp")

    val result = fixtureGradleRunner(fixtureRoot, "clean", "build").build()

    assertThat(result.task(":generateMainProtos")).isNotNull()
    assertThat(result.task(":kspKotlin")).isNotNull()
    assertThat(result.task(":compileKotlin")).isNotNull()
  }

  @Test
  fun protoLibrary() {
    val fixtureRoot = File("src/test/projects/proto-library")

    fixtureGradleRunner(fixtureRoot, "clean", "jar").build()

    ZipFile(File(fixtureRoot, "build/libs/proto-library.jar")).use {
      assertThat(it.getEntry("squareup/geology/period.proto")).isNotNull()
      assertThat(it.getEntry("squareup/dinosaurs/dinosaur.proto")).isNotNull()
    }
  }

  @Test
  fun protoLibraryWithProtoBlock() {
    val fixtureRoot = File("src/test/projects/proto-library-with-proto-block")

    fixtureGradleRunner(fixtureRoot, "clean", "jar").build()

    ZipFile(File(fixtureRoot, "build/libs/proto-library-with-proto-block.jar")).use {
      assertThat(it.getEntry("squareup/geology/period.proto")).isNotNull()
      assertThat(it.getEntry("squareup/dinosaurs/dinosaur.proto")).isNotNull()
    }
  }

  @Test
  fun sourceDirExclude() {
    val fixtureRoot = File("src/test/projects/sourcedir-exclude")
    val outputRoot = File(fixtureRoot, "build/generated/source/wire")

    val result = fixtureGradleRunner(fixtureRoot).build()

    assertThat(result.task(":generateMainProtos")).isNotNull()
    assertThat(File(outputRoot, "com/squareup/dinosaurs/Dinosaur.kt")).exists()
    assertThat(File(outputRoot, "com/squareup/geology/Period.kt")).exists()
    assertThat(File(outputRoot, "com/excluded/Martian.kt")).doesNotExist()
  }

  @Test
  fun sourceDirInclude() {
    val fixtureRoot = File("src/test/projects/sourcedir-include")
    val outputRoot = File(fixtureRoot, "build/generated/source/wire")

    val result = fixtureGradleRunner(fixtureRoot).build()

    assertThat(result.task(":generateMainProtos")).isNotNull()

    assertThat(File(outputRoot, "com/squareup/dinosaurs/Dinosaur.kt")).exists()
    assertThat(File(outputRoot, "com/squareup/geology/Period.kt")).exists()
    assertThat(File(outputRoot, "com/excluded/Martian.kt")).doesNotExist()
  }

  @Test
  fun sourcePathAndProtoPathIntersect() {
    val fixtureRoot = File("src/test/projects/sourcepath-and-protopath-intersect")
    val outputRoot = File(fixtureRoot, "build/generated/source/wire")

    val result = fixtureGradleRunner(fixtureRoot).build()

    assertThat(result.task(":generateProtos")).isNotNull()
    assertThat(File(outputRoot, "com/squareup/dinosaurs/Dinosaur.java")).exists()
    assertThat(File(outputRoot, "com/squareup/geology/Period.java")).doesNotExist()
  }

  @Test
  fun emitJavaThenEmitKotlin() {
    val fixtureRoot = File("src/test/projects/emit-java-then-emit-kotlin")

    val result = fixtureGradleRunner(fixtureRoot).build()

    val task = result.task(":generateProtos")
    assertThat(task).isNotNull()

    val outputRoot = File(fixtureRoot, "build/generated/source/wire")
    assertThat(File(outputRoot, "com/squareup/dinosaurs/Dinosaur.java")).exists()
    assertThat(File(outputRoot, "com/squareup/dinosaurs/Dinosaur.kt")).doesNotExist()
    assertThat(File(outputRoot, "com/squareup/geology/Period.kt")).exists()
    assertThat(File(outputRoot, "com/squareup/geology/Period.java")).doesNotExist()
  }

  @Test
  fun doNotEmitWireRuntimeProtos() {
    val fixtureRoot = File("src/test/projects/do-not-emit-wire-runtime-protos")
    val outputRoot = File(fixtureRoot, "build/generated/source/wire")

    val result = fixtureGradleRunner(fixtureRoot).build()

    // We should generate Octagon only. Other proto files in this project are all the special ones
    // which Wire doesn't want to generate, google types and Wire extensions.
    val task = result.task(":generateProtos")
    assertThat(task).isNotNull()
    assertThat(File(outputRoot, "squareup/polygons/Octagon.java")).exists()
    assertThat(File(outputRoot, "google/protobuf/DescriptorProto.java")).doesNotExist()
  }

  @Test
  fun emitKotlinThenEmitJava() {
    val fixtureRoot = File("src/test/projects/emit-kotlin-then-emit-java")
    val outputRoot = File(fixtureRoot, "build/generated/source/wire")

    val result = fixtureGradleRunner(fixtureRoot).build()

    val task = result.task(":generateProtos")
    assertThat(task).isNotNull()
    assertThat(File(outputRoot, "com/squareup/dinosaurs/Dinosaur.kt")).exists()
    assertThat(File(outputRoot, "com/squareup/dinosaurs/Dinosaur.java")).doesNotExist()
    assertThat(File(outputRoot, "com/squareup/geology/Period.java")).exists()
    assertThat(File(outputRoot, "com/squareup/geology/Period.kt")).doesNotExist()
  }

  @Test
  fun emitKotlinAndEmitJava() {
    val fixtureRoot = File("src/test/projects/emit-kotlin-and-emit-java")

    val result = fixtureGradleRunner(fixtureRoot).build()

    val task = result.task(":generateProtos")
    assertThat(task).isNotNull()

    val outputRoot = File(fixtureRoot, "build/generated/source/wire")
    assertThat(File(outputRoot, "com/squareup/dinosaurs/Dinosaur.kt")).exists()
    assertThat(File(outputRoot, "com/squareup/dinosaurs/Dinosaur.java")).exists()
    assertThat(File(outputRoot, "com/squareup/geology/Period.java")).exists()
    assertThat(File(outputRoot, "com/squareup/geology/Period.kt")).doesNotExist()
  }

  @Test
  fun emitService() {
    val fixtureRoot = File("src/test/projects/emit-service")
    val outputRoot = File(fixtureRoot, "build/generated/source/wire")

    val result = fixtureGradleRunner(fixtureRoot).build()

    val task = result.task(":generateProtos")
    assertThat(task).isNotNull()

    assertThat(File(outputRoot, "com/squareup/dinosaurs/BattleServiceClient.kt")).exists()
  }

  @Test
  fun dontEmitServiceIfRoleIsNone() {
    val fixtureRoot = File("src/test/projects/emit-service-none")

    val result = fixtureGradleRunner(fixtureRoot).build()

    val task = result.task(":generateProtos")
    assertThat(task).isNotNull()
    assertThat(result.output).doesNotContain("Service")

    val outputRoot = File(fixtureRoot, "build/generated/source/wire")
    assertThat(File(outputRoot, "com/squareup/dinosaurs/BattleServiceClient.kt")).doesNotExist()
  }

  @Test
  fun emitServiceTwoWays() {
    val fixtureRoot = File("src/test/projects/emit-service-two-ways")
    val outputRoot = File(fixtureRoot, "build/generated/source/wire")

    val result = fixtureGradleRunner(fixtureRoot).build()

    val task = result.task(":generateProtos")
    assertThat(task).isNotNull()

    assertThat(File(outputRoot, "com/squareup/dinosaurs/BattleServiceClient.kt"))
      .exists()
    assertThat(File(outputRoot, "com/squareup/dinosaurs/BattleServiceFightBlockingServer.kt"))
      .exists()
    assertThat(File(outputRoot, "com/squareup/dinosaurs/BattleServiceBrawlBlockingServer.kt"))
      .exists()
  }

  @Test
  fun emitServiceWithSpecificSuffix() {
    val fixtureRoot = File("src/test/projects/emit-service-name-suffix")
    val outputRoot = File(fixtureRoot, "build/generated/source/wire")

    val result = fixtureGradleRunner(fixtureRoot).build()
    val task = result.task(":generateProtos")

    assertThat(task).isNotNull()
    assertThat(File(outputRoot, "com/squareup/dinosaurs/BattleServiceClient.kt")).exists()
  }

  /**
   * This test is symmetric with [protoPathMavenCoordinates] but it manipulates the configuration
   * directly. We expect this to be useful in cases where users want to make dependency resolution
   * non-transitive.
   */
  @Test
  fun customizeConfiguration() {
    val fixtureRoot = File("src/test/projects/customize-configuration")
    val outputRoot = File(fixtureRoot, "build/generated/source/wire")

    val result = fixtureGradleRunner(fixtureRoot).build()

    assertThat(result.task(":generateProtos")).isNotNull()
    assertThat(File(outputRoot, "com/squareup/dinosaurs/Dinosaur.java")).doesNotExist()
    assertThat(File(outputRoot, "com/squareup/geology/Period.java")).doesNotExist()
    assertThat(File(outputRoot, "com/squareup/dinosaurs/Dig.java")).exists()
  }

  /**
   * This test manipulates the tasks directly. We expect this to be useful in cases where users want to make
   * source file available to embedded dependancies.
   */
  @Test
  fun customizeTask() {
    val fixtureRoot = File("src/test/projects/customize-task")
    val outputRoot = File(fixtureRoot, "build/generated/source/wire")

    val result = fixtureGradleRunner(fixtureRoot).build()

    assertThat(result.task(":generateMainProtos")).isNotNull()
    assertThat(result.task(":helloWorld")).isNotNull()
    assertThat(result.output).contains("Hello, World!")
    assertThat(File(outputRoot, "com/squareup/dinosaurs/Dig.java")).exists()
  }

  @Ignore("Probable ClassLoader problem which makes the test fails")
  @Test
  fun customOutput() {
    val fixtureRoot = File("src/test/projects/custom-output")

    val result = fixtureGradleRunner(fixtureRoot).buildAndFail()
    assertThat(result.output)
      .contains(
        "custom handler is running!! " +
          "squareup.dinosaurs.Dinosaur, " +
          "squareup.geology.Period, true, " +
          "a=one, b=two, c=three",
      )
  }

  @Test
  fun customOutputNoSuchClass() {
    val fixtureRoot = File("src/test/projects/custom-output-no-such-class")

    val result = fixtureGradleRunner(fixtureRoot).buildAndFail()
    assertThat(result.output)
      .contains("Couldn't find SchemaHandlerClass 'NoSuchClass'")
  }

  @Test
  fun thirdPartyOutputRegistersGeneratedSources() {
    val fixtureRoot = File("src/test/projects/third-party-output")

    val result = fixtureGradleRunner(fixtureRoot, "printSourceDirs").build()
    assertThat(result.task(":printSourceDirs")).isNotNull()
    assertThat(result.output).contains("generated${File.separator}thirdParty")
  }

  @Test
  fun customOutputProviderBackedDsl() {
    val fixtureRoot = File("src/test/projects/custom-output-provider-kotlin-dsl")

    val result = fixtureGradleRunner(fixtureRoot).buildAndFail()
    assertThat(result.output)
      .contains("Couldn't find SchemaHandlerClass 'NoSuchClass'")
  }

  @Test
  fun sinceUntil() {
    val fixtureRoot = File("src/test/projects/since-until")
    val outputRoot = File(fixtureRoot, "build/generated/source/wire")

    val result = fixtureGradleRunner(fixtureRoot).build()

    assertThat(result.task(":generateProtos")).isNotNull()

    val actual = File(outputRoot, "com/squareup/media/NewsFlash.kt")
    assertThat(actual).exists()
    assertThat(actual.readText()).all {
      contains("val tv")
      contains("val website")
      doesNotContain("val radio")
    }
  }

  @Test
  fun only() {
    val fixtureRoot = File("src/test/projects/only-version")
    val outputRoot = File(fixtureRoot, "build/generated/source/wire")

    val result = fixtureGradleRunner(fixtureRoot).build()

    assertThat(result.task(":generateProtos")).isNotNull()
    val actual = File(outputRoot, "com/squareup/media/NewsFlash.kt")
    assertThat(actual).exists()
    assertThat(actual.readText()).all {
      contains("val tv")
      doesNotContain("val website")
      doesNotContain("val radio")
    }
  }

  @Test
  fun kotlinMultiplatform() {
    val fixtureRoot = File("src/test/projects/kotlin-multiplatform")
    val kmpJsEnabled = System.getProperty("kjs", "true")!!.toBoolean()
    val kmpNativeEnabled = System.getProperty("knative", "true")!!.toBoolean()

    val result = fixtureGradleRunner(
      fixtureRoot,
      "assemble",
      "-Dkjs=$kmpJsEnabled",
      "-Dknative=$kmpNativeEnabled",
      "--debug",
    ).build()

    println(result.tasks.joinToString { it.toString() })
    assertThat(result.task(":generateCommonMainProtos")).isNotNull()
    assertThat(result.output).all {
      contains("Writing com.squareup.dinosaurs.Dinosaur")
      contains("Writing com.squareup.geology.Period")
      contains("src/test/projects/kotlin-multiplatform/build/generated/source/wire".withPlatformSlashes())
    }

    val generatedProto1 =
      File(fixtureRoot, "build/generated/source/wire/com/squareup/dinosaurs/Dinosaur.kt")
    val generatedProto2 =
      File(fixtureRoot, "build/generated/source/wire/com/squareup/geology/Period.kt")
    assertThat(generatedProto1).exists()
    assertThat(generatedProto2).exists()
  }

  @Test
  fun kotlinMultiplatformWithAndroidTarget() {
    val fixtureRoot = File("src/test/projects/kotlin-multiplatform-android")

    val result = fixtureGradleRunner(
      fixtureRoot,
      "assemble",
      "--info",
      "--no-build-cache",
    ).build()

    // Wire generates once into commonMain. The Android target consumes commonMain like every
    // other target, so there must be no per-variant generation task.
    assertThat(result.task(":generateCommonMainProtos")).isNotNull()
    assertThat(result.task(":generateDebugProtos")).isNull()
    assertThat(result.task(":generateReleaseProtos")).isNull()

    val generatedProto1 =
      File(fixtureRoot, "build/generated/source/wire/com/squareup/dinosaurs/Dinosaur.kt")
    val generatedProto2 =
      File(fixtureRoot, "build/generated/source/wire/com/squareup/geology/Period.kt")
    assertThat(generatedProto1).exists()
    assertThat(generatedProto2).exists()
  }

  private fun fieldsFromProtoSource(generatedProtoSource: String): List<String> {
    val protoFieldPattern = "@field:WireField.*?(val .*?):"
    val matchedFields = protoFieldPattern.toRegex(setOf(MULTILINE, DOT_MATCHES_ALL))
      .findAll(generatedProtoSource)
    return matchedFields
      .map { it.groupValues[1] }
      .toList()
  }

  @Test
  fun emitProto() {
    val fixtureRoot = File("src/test/projects/emit-proto")
    val outputRoot = File(fixtureRoot, "build/generated/source/wire")

    fixtureGradleRunner(fixtureRoot).build()

    assertThat(File(outputRoot, "squareup/dinosaurs/dinosaur.proto")).exists()
    assertThat(File(outputRoot, "squareup/geology/period.proto")).exists()
  }

  @Test
  fun emitProtoWithPrune() {
    val fixtureRoot = File("src/test/projects/emit-proto-with-prune")
    val outputRoot = File(fixtureRoot, "build/generated/source/wire")

    val result = fixtureGradleRunner(fixtureRoot).build()

    val task = result.task(":generateProtos")
    assertThat(task).isNotNull()

    assertThat(File(outputRoot, "squareup/dinosaurs/dinosaur.proto")).exists()
    assertThat(File(outputRoot, "squareup/geology/period.proto")).doesNotExist()
  }

  @Test
  fun emitProtoWithRoot() {
    val fixtureRoot = File("src/test/projects/emit-proto-with-root")
    val outputRoot = File(fixtureRoot, "build/generated/source/wire")

    val result = fixtureGradleRunner(fixtureRoot).build()

    val task = result.task(":generateProtos")
    assertThat(task).isNotNull()

    assertThat(File(outputRoot, "squareup/geology/period.proto")).exists()
    assertThat(File(outputRoot, "squareup/dinosaurs/dinosaur.proto")).doesNotExist()
  }

  @Test
  fun consecutiveRuns() {
    val fixtureRoot = File("src/test/projects/consecutive-runs")
    val outputRoot = File(fixtureRoot, "custom")

    val firstRun = fixtureGradleRunner(fixtureRoot).build()
    assertThat(firstRun.task(":generateMainProtos")).isNotNull()
    assertThat(File(outputRoot, "com/squareup/geology/Period.kt")).exists()

    val secondRun = fixtureGradleRunner(fixtureRoot).build()
    assertThat(secondRun.task(":generateMainProtos")).isNotNull()
    assertThat(secondRun.output)
      .contains("Task :generateMainProtos UP-TO-DATE")
  }

  @Test
  fun moveMessage() {
    val fixtureRoot = File("src/test/projects/move-message")
    val outputRoot = File(fixtureRoot, "build/generated/source/wire")

    val result = fixtureGradleRunner(fixtureRoot).build()

    val task = result.task(":generateProtos")
    assertThat(task).isNotNull()

    assertThat(File(outputRoot, "squareup/dinosaurs/dinosaur.proto").readText())
      .contains("import \"squareup/geology/geology.proto\";")

    assertThat(File(outputRoot, "squareup/geology/geology.proto").readText())
      .contains("enum Period {")
  }

  @Test
  fun opaqueMessage() {
    val fixtureRoot = File("src/test/projects/opaque-message")
    val outputRoot = File(fixtureRoot, "build/generated/source/wire")

    val result = fixtureGradleRunner(fixtureRoot).build()

    val task = result.task(":generateProtos")
    assertThat(task).isNotNull()

    assertThat(File(outputRoot, "cafe/cafe.proto").readText()).all {
      contains("repeated bytes shots")
      doesNotContain("repeated EspressoShot shots")
    }
  }

  @Test
  fun emitJavaOptions() {
    val fixtureRoot = File("src/test/projects/emit-java-options")
    val outputRoot = File(fixtureRoot, "build/generated/source/wire")

    val result = fixtureGradleRunner(fixtureRoot).build()

    assertThat(result.task(":generateProtos")).isNotNull()

    assertThat(File(outputRoot, "squareup/polygons/Octagon.java").readText())
      .contains("""@DocumentationUrlOption("https://en.wikipedia.org/wiki/Octagon")""")
  }

  @Test
  fun emitKotlinOptions() {
    val fixtureRoot = File("src/test/projects/emit-kotlin-options")
    val outputRoot = File(fixtureRoot, "build/generated/source/wire")

    val result = fixtureGradleRunner(fixtureRoot).build()

    assertThat(result.task(":generateProtos")).isNotNull()

    assertThat(File(outputRoot, "squareup/polygons/Octagon.kt").readText())
      .contains("""@DocumentationUrlOption("https://en.wikipedia.org/wiki/Octagon")""")
  }

  @Test
  fun emitOptionsWithIncludes() {
    val fixtureRoot = File("src/test/projects/emit-options-with-includes")
    val outputRoot = File(fixtureRoot, "build/generated/source/wire")

    val result = fixtureGradleRunner(fixtureRoot).build()

    assertThat(result.task(":generateProtos")).isNotNull()

    assertThat(File(outputRoot, "squareup/polygons/Octagon.kt").readText()).all {
      contains("""@DocumentationUrlOption("https://en.wikipedia.org/wiki/Octagon")""")
      contains("""@CustomerSupportUrlOption("https://en.wikipedia.org/wiki/Customer_support")""")
    }
    assertThat(File(outputRoot, "squareup/other_options/CustomerSupportUrlOption.kt"))
      .doesNotExist()
  }

  @Test
  fun emitOptionsWithoutConflicts() {
    val fixtureRoot = File("src/test/projects/emit-options-without-conflicts")
    val outputRoot = File(fixtureRoot, "build/generated/source/wire")

    val result = fixtureGradleRunner(fixtureRoot).build()

    assertThat(result.task(":generateProtos")).isNotNull()

    assertThat(File(outputRoot, "squareup/polygons/Octagon.kt").readText()).all {
      contains(
        """@DocumentationUrlOption("https://en.wikipedia.org/wiki/Octagon")
          |public class Octagon(
        """.trimMargin(),
      )
      // Although we didn't generate the annotation, we still apply it!
      contains(
        """  @DocumentationUrlFieldOption("https://en.wikipedia.org/wiki/stop")
          |  @field:WireField(
        """.trimMargin(),
      )
    }
  }

  @Test
  fun kotlinEnumMode() {
    val fixtureRoot = File("src/test/projects/kotlin-enum-mode")
    val outputRoot = File(fixtureRoot, "build/generated/source/wire")

    val result = fixtureGradleRunner(fixtureRoot).build()

    assertThat(result.task(":generateProtos")).isNotNull()

    // Wire has been configured so that `Continent` should always be the opposite of the global
    // setting while `Period` and `Drink` match it.

    assertThat(File(outputRoot, "com/squareup/enum/geology/Period.kt").readText())
      .contains("enum class Period")
    assertThat(File(outputRoot, "com/squareup/enum/geology/Continent.kt").readText())
      .contains("sealed class Continent")
    assertThat(File(outputRoot, "com/squareup/enum/geology/Drink.kt").readText())
      .contains("enum class Drink")
    assertThat(File(outputRoot, "com/squareup/sealed/geology/Period.kt").readText())
      .contains("sealed class Period")
    assertThat(File(outputRoot, "com/squareup/sealed/geology/Continent.kt").readText())
      .contains("enum class Continent")
    assertThat(File(outputRoot, "com/squareup/sealed/geology/Drink.kt").readText())
      .contains("sealed class Drink")
  }

  @Test
  fun packageCycles() {
    val fixtureRoot = File("src/test/projects/package-cycles")

    val result = fixtureGradleRunner(fixtureRoot).buildAndFail()
    assertThat(result.output).contains("packages form a cycle")
  }

  @Test
  fun packageCyclesPermitted() {
    val fixtureRoot = File("src/test/projects/package-cycles-permitted")
    val outputRoot = File(fixtureRoot, "build/generated/source/wire")

    fixtureGradleRunner(fixtureRoot).build()
    assertThat(File(outputRoot, "people/Employee.kt")).exists()
    assertThat(File(outputRoot, "people/OfficeManager.kt")).exists()
    assertThat(File(outputRoot, "locations/Office.kt")).exists()
    assertThat(File(outputRoot, "locations/Residence.kt")).exists()
  }

  @Test
  fun projectDependencies() {
    val fixtureRoot = File("src/test/projects/project-dependencies")
    val dinosaursOutputRoot = File(fixtureRoot, "dinosaurs/build/generated/source/wire")
    val geologyOutputRoot = File(fixtureRoot, "geology/build/generated/source/wire")

    val result = fixtureGradleRunner(fixtureRoot).build()

    assertThat(result.task(":dinosaurs:generateMainProtos")?.outcome)
      .isIn(TaskOutcome.SUCCESS, TaskOutcome.UP_TO_DATE)
    assertThat(File(dinosaursOutputRoot, "com/squareup/dinosaurs/Dinosaur.kt")).exists()
    assertThat(File(geologyOutputRoot, "com/squareup/geology/Period.kt")).exists()
    assertThat(File(dinosaursOutputRoot, "com/squareup/location/Continent.kt")).exists()
    assertThat(File(dinosaursOutputRoot, "com/squareup/location/Planet.kt")).doesNotExist()

    ZipFile(File(fixtureRoot, "geology/build/libs/geology.jar")).use {
      assertThat(it.getEntry("squareup/geology/period.proto")).isNotNull()
    }
  }

  @Test
  fun cacheRelocation() {
    // Remove the build cache folder if it is leftover from a previous run.
    val buildCacheDir = File("src/test/projects/.relocation-build-cache")
    if (buildCacheDir.exists()) {
      buildCacheDir.deleteRecursively()
    }
    assertThat(buildCacheDir.exists()).isFalse()

    val generatedProto = "build/generated/source/wire/com/squareup/geology/Period.kt"

    val fixtureRoot = File("src/test/projects/cache-relocation-1")
    val result = fixtureGradleRunner(fixtureRoot)
      .withArguments(
        "-g",
        tmpFolder.newFolder("gradle-home-1").absolutePath,
        "generateProtos",
        "--build-cache",
        "--stacktrace",
        "--info",
        "-PwireVersion=$wireVersion",
      ).build()

    assertThat(result.task(":generateProtos")).isNotNull()
    assertThat(result.task(":generateMainProtos")?.outcome).isEqualTo(TaskOutcome.SUCCESS)
    assertThat(result.task(":generateProtos")?.outcome).isEqualTo(TaskOutcome.SUCCESS)
    assertThat(File(fixtureRoot, generatedProto)).exists()

    // After the first project, the build cache should exist. It will get used for the second
    // project.
    assertThat(buildCacheDir.exists()).isTrue()

    val relocatedRoot = File("src/test/projects/cache-relocation-2")
    val relocatedResult = fixtureGradleRunner(relocatedRoot)
      .withArguments(
        "-g",
        tmpFolder.newFolder("gradle-home-2").absolutePath,
        "generateProtos",
        "--build-cache",
        "--stacktrace",
        "--info",
        "-PwireVersion=$wireVersion",
      ).build()

    assertThat(relocatedResult.task(":generateProtos")).isNotNull()
    assertThat(relocatedResult.task(":generateMainProtos")?.outcome).isEqualTo(TaskOutcome.FROM_CACHE)
    assertThat(relocatedResult.task(":generateProtos")?.outcome).isEqualTo(TaskOutcome.UP_TO_DATE)
    assertThat(File(relocatedRoot, generatedProto)).exists()

    // Clean up on success; leave the dir on failure for easier debugging.
    buildCacheDir.deleteRecursively()
  }

  @Test
  fun cacheRelocationWithMavenSourceJar() {
    // Remove the build cache folder if it is leftover from a previous run.
    val buildCacheDir = File("src/test/projects/.source-relocation-build-cache")
    if (buildCacheDir.exists()) {
      buildCacheDir.deleteRecursively()
    }
    assertThat(buildCacheDir.exists()).isFalse()

    // Not google/rpc/status.proto: Wire maps google.rpc.Status to RpcStatus and never generates it.
    val generatedCode = "build/generated/source/wire/com/google/rpc/Code.kt"

    val fixtureRoot = File("src/test/projects/cache-source-relocation-1")
    val result = fixtureGradleRunner(fixtureRoot)
      .withArguments(
        "-g",
        tmpFolder.newFolder("gradle-source-home-1").absolutePath,
        "generateProtos",
        "--build-cache",
        "--stacktrace",
        "--info",
        "-PwireVersion=$wireVersion",
      ).build()

    assertThat(result.task(":generateProtos")).isNotNull()
    assertThat(result.task(":generateMainProtos")?.outcome).isEqualTo(TaskOutcome.SUCCESS)
    assertThat(result.task(":generateProtos")?.outcome).isEqualTo(TaskOutcome.SUCCESS)
    assertThat(File(fixtureRoot, generatedCode)).exists()

    // After the first project, the build cache should exist. It will get used for the second
    // project.
    assertThat(buildCacheDir.exists()).isTrue()

    val relocatedRoot = File("src/test/projects/cache-source-relocation-2")
    val relocatedResult = fixtureGradleRunner(relocatedRoot)
      .withArguments(
        "-g",
        tmpFolder.newFolder("gradle-source-home-2").absolutePath,
        "generateProtos",
        "--build-cache",
        "--stacktrace",
        "--info",
        "-PwireVersion=$wireVersion",
      ).build()

    assertThat(relocatedResult.task(":generateProtos")).isNotNull()
    assertThat(relocatedResult.task(":generateMainProtos")?.outcome).isEqualTo(TaskOutcome.FROM_CACHE)
    assertThat(relocatedResult.task(":generateProtos")?.outcome).isEqualTo(TaskOutcome.UP_TO_DATE)
    assertThat(File(relocatedRoot, generatedCode)).exists()

    // Clean up on success; leave the dir on failure for easier debugging.
    buildCacheDir.deleteRecursively()
  }

  @Test
  fun cacheHappyPaths() {
    val buildCacheDir = File("src/test/projects/.cache-include-paths-build-cache")
    if (buildCacheDir.exists()) {
      assertThat(buildCacheDir.deleteRecursively()).isTrue()
    }

    val generatedPeriodProto = "build/generated/source/wire/com/squareup/geology/Period.kt"

    val fixtureRoot = File("src/test/projects/cache-include-paths-1")
    val result = fixtureGradleRunner(
      fixtureRoot,
      "generateProtos",
      "--build-cache",
      "--stacktrace",
      "--debug",
    ).build()

    assertThat(result.task(":generateProtos")).isNotNull()
    assertThat(result.task(":generateMainProtos")?.outcome).isEqualTo(TaskOutcome.SUCCESS)
    assertThat(result.task(":generateProtos")?.outcome).isEqualTo(TaskOutcome.SUCCESS)
    assertThat(File(fixtureRoot, generatedPeriodProto)).exists()

    // The task has been cached.
    assertThat(buildCacheDir.exists()).isTrue()

    val cachedResult = fixtureGradleRunner(
      fixtureRoot,
      "generateProtos",
      "--build-cache",
      "--debug",
    ).build()

    assertThat(cachedResult.task(":generateProtos")).isNotNull()
    assertThat(cachedResult.output).doesNotContain("Writing com.squareup.geology.Period")
    assertThat(cachedResult.task(":generateMainProtos")?.outcome).isEqualTo(TaskOutcome.UP_TO_DATE)
    assertThat(cachedResult.task(":generateProtos")?.outcome).isEqualTo(TaskOutcome.UP_TO_DATE)
    assertThat(File(fixtureRoot, generatedPeriodProto)).exists()

    buildCacheDir.deleteRecursively()
  }

  @Test
  fun cacheKeyIncludePaths() {
    val buildCacheDir = File("src/test/projects/.cache-include-paths-build-cache")
    if (buildCacheDir.exists()) {
      assertThat(buildCacheDir.deleteRecursively()).isTrue()
    }

    val generatedPeriodProto = "build/generated/source/wire/com/squareup/geology/Period.kt"
    val generatedDinosaurProto = "build/generated/source/wire/com/squareup/dinosaurs/Dinosaur.kt"

    val fixtureRoot = File("src/test/projects/cache-include-paths-1")
    val result = fixtureGradleRunner(
      fixtureRoot,
      "generateProtos",
      "--configuration-cache",
      "--build-cache",
    ).build()

    assertThat(result.task(":generateProtos")).isNotNull()
    assertThat(result.task(":generateMainProtos")?.outcome).isEqualTo(TaskOutcome.SUCCESS)
    assertThat(result.task(":generateProtos")?.outcome).isEqualTo(TaskOutcome.SUCCESS)
    assertThat(File(fixtureRoot, generatedPeriodProto)).exists()
    assertThat(File(fixtureRoot, generatedDinosaurProto)).doesNotExist()

    // The task has been cached.
    assertThat(buildCacheDir.exists()).isTrue()

    // Even though the task is now cached, the configuration of the sourcePath has now changed. We
    // expect the new task to run again, without using the cache.
    val modifiedFixtureRoot = File("src/test/projects/cache-include-paths-2")
    val modifiedResult = fixtureGradleRunner(
      modifiedFixtureRoot,
      "generateProtos",
      "--build-cache",
      "--debug",
    ).build()

    assertThat(modifiedResult.task(":generateProtos")).isNotNull()
    assertThat(modifiedResult.output).contains("Writing com.squareup.geology.Period")
    assertThat(modifiedResult.output).contains("Writing com.squareup.dinosaurs.Dinosaur")
    assertThat(modifiedResult.task(":generateMainProtos")?.outcome).isEqualTo(TaskOutcome.SUCCESS)
    assertThat(modifiedResult.task(":generateProtos")?.outcome).isEqualTo(TaskOutcome.SUCCESS)
    assertThat(File(modifiedFixtureRoot, generatedPeriodProto)).exists()
    assertThat(File(modifiedFixtureRoot, generatedDinosaurProto)).exists()

    buildCacheDir.deleteRecursively()
  }

  @Test
  fun configurationCacheFailure() {
    val fixtureRoot = File("src/test/projects/configuration-cache-failure")

    val result = fixtureGradleRunner(fixtureRoot).build()

    assertThat(result.task(":generateMainProtos")?.outcome).isEqualTo(TaskOutcome.SUCCESS)
  }

  @Test
  fun kotlinSourcesJarHasSingleCopyOnly() {
    val fixtureRoot = File("src/test/projects/kotlinsourcesjar")

    fixtureGradleRunner(fixtureRoot, "clean", "kotlinSourcesJar").build()

    ZipFile(File(fixtureRoot, "build/libs/kotlinsourcesjar-sources.jar")).use {
      assertThat(it.stream().filter { it.name.contains("Period.kt") }.count()).isEqualTo(1)
    }
  }

  /** Regression test for https://github.com/square/wire/issues/3558 */
  @Test
  fun androidKotlinSourceReleaseJarNoDuplicates() {
    val fixtureRoot = File("src/test/projects/android-kotlin-source-release-jar")

    writeAndroidSdkLocalProperties(fixtureRoot)

    val result = fixtureGradleRunner(fixtureRoot, "sourceReleaseJar", "--no-build-cache").build()
    assertThat(result.task(":sourceReleaseJar")?.outcome).isEqualTo(TaskOutcome.SUCCESS)
  }

  /** Regression test for https://github.com/square/wire/issues/3607 */
  @Test
  fun androidKspSeesKotlinSourcesThatImportWireTypes() {
    val fixtureRoot = File("src/test/projects/android-kotlin-ksp-source-set")

    writeAndroidSdkLocalProperties(fixtureRoot)

    val result = fixtureGradleRunner(
      fixtureRoot,
      ":library:clean",
      ":library:compileReleaseKotlin",
      "--no-build-cache",
      "--no-configuration-cache",
    ).build()

    assertThat(result.task(":library:generateReleaseProtos")?.outcome).isEqualTo(TaskOutcome.SUCCESS)
    assertThat(result.task(":library:kspReleaseKotlin")?.outcome).isEqualTo(TaskOutcome.SUCCESS)
    assertThat(result.task(":library:compileReleaseKotlin")?.outcome).isEqualTo(TaskOutcome.SUCCESS)
    assertThat(File(fixtureRoot, "library/build/generated/ksp/release/kotlin/org/koin/ksp/generated")).exists()
  }

  private fun writeAndroidSdkLocalProperties(fixtureRoot: File) {
    val localProperties = File(fixtureRoot, "local.properties")
    if (localProperties.exists()) return

    val androidHome = System.getenv("ANDROID_HOME")
      ?: "${System.getProperty("user.home")}/Library/Android/sdk"
    localProperties.outputStream().use {
      Properties().apply {
        setProperty("sdk.dir", androidHome)
      }.store(it, null)
    }
  }

  @Test
  fun taskDependency() {
    val fixtureRoot = File("src/test/projects/task-dependency")
    val outputRoot = File(fixtureRoot, "build/generated/source/wire")

    val result = fixtureGradleRunner(fixtureRoot).build()
    assertThat(result.task(":generateMainProtos")?.outcome).isEqualTo(TaskOutcome.SUCCESS)
    assertThat(File(outputRoot, "Dinosaur.kt")).exists()
    assertThat(File(outputRoot, "Period.kt")).exists()
  }

  @Test
  fun lazyConfigurationResolution() {
    val fixtureRoot = File("src/test/projects/lazy-configuration-resolution")

    val result = fixtureGradleRunner(fixtureRoot, "wire-project:generateProtos").build()
    assertThat(result.task(":wire-project:generateProtos")?.outcome).isEqualTo(TaskOutcome.SUCCESS)
  }

  @Test
  fun androidBuiltInFailWhenNotEnabled() {
    val fixtureRoot = File("src/test/projects/android-builtin-kotlin")

    val result = fixtureGradleRunner(fixtureRoot).withArguments("-Pandroid.builtInKotlin=false").buildAndFail()
    result.output.contains("*Wire Gradle plugin applied in project ':' but unable to find either the Java, Kotlin, or Android plugin*")
  }

  @Ignore("Test requires AGP 9.0.0-alpha03, which has a dependency on Gradle 9, which plugin does not have yet")
  @Test
  fun androidBuiltInPassWhenEnabled() {
    val fixtureRoot = File("src/test/projects/android-builtin-kotlin")
    val result = fixtureGradleRunner(fixtureRoot).withArguments("-Pandroid.builtInKotlin=true").build()
    assertThat(result.task(":app:generateProtos")).isNotNull()
  }

  @Ignore("Test requires KGP version to be at least 2.1.0")
  @Test
  fun androidExperimentalBuiltInKotlinPluginPassWhenApplied() {
    val fixtureRoot = File("src/test/projects/android-experimental-builtin-kotlin-plugin")
    val result = fixtureGradleRunner(fixtureRoot).build()
    assertThat(result.task(":app:generateProtos")).isNotNull()
  }

  @Test
  fun alignsOlderWireArtifactDeclaredDirectly() {
    val fakeRepo = fakeWireRepo("com.squareup.wire:wire-grpc-client:7.0.0")

    val graph = wireGraph("align-wire-versions", fakeRepo, "com.squareup.wire:wire-grpc-client:7.0.0")

    for (classpath in listOf("compileClasspath", "runtimeClasspath")) {
      assertThat(graph.versionsOf(classpath, "wire-grpc-client")).containsExactly(wireVersion)
    }
  }

  @Test
  fun alignsOlderWireArtifactFromTransitiveDependency() {
    val fakeRepo = fakeWireRepo(
      "com.squareup.wire:wire-grpc-client:7.2.2",
      "com.squareup.wire:wire-runtime-jvm:7.2.2",
    )
    fakePom(
      fakeRepo,
      "com.example:old-protos:1.0",
      dependencies = listOf(
        "com.squareup.wire:wire-grpc-client:7.2.2",
        "com.squareup.wire:wire-runtime-jvm:7.2.2",
      ),
    )

    val graph = wireGraph("align-wire-versions", fakeRepo, "com.example:old-protos:1.0")

    for (classpath in listOf("compileClasspath", "runtimeClasspath")) {
      assertThat(graph.versionsOf(classpath, "wire-grpc-client")).containsExactly(wireVersion)
      assertThat(graph.versionsOf(classpath, "wire-runtime")).containsExactly(wireVersion)
    }
  }

  @Test
  fun alignsWireArtifactVersionedByOlderBom() {
    val fakeRepo = fakeWireRepo("com.squareup.wire:wire-grpc-client:7.2.2")
    fakePom(
      fakeRepo,
      "com.squareup.wire:wire-bom:7.2.2",
      packaging = "pom",
      managedDependencies = listOf("com.squareup.wire:wire-grpc-client:7.2.2"),
    )

    // The dependency has no version, the BOM provides it.
    val graph = wireGraph(
      "align-wire-versions",
      fakeRepo,
      "platform:com.squareup.wire:wire-bom:7.2.2",
      "com.squareup.wire:wire-grpc-client",
    )

    for (classpath in listOf("compileClasspath", "runtimeClasspath")) {
      assertThat(graph.versionsOf(classpath, "wire-grpc-client")).containsExactly(wireVersion)
    }
  }

  @Test
  fun alignsOtherOlderWireArtifacts() {
    val fakeRepo = fakeWireRepo(
      "com.squareup.wire:wire-moshi-adapter:7.0.0",
      "com.squareup.wire:wire-moshi-adapter:$wireVersion",
      "com.squareup.wire:wire-runtime-jvm:7.0.0",
    )

    val graph = wireGraph(
      "align-wire-versions",
      fakeRepo,
      "com.squareup.wire:wire-moshi-adapter:7.0.0",
      "com.squareup.wire:wire-runtime-jvm:7.0.0",
    )

    for (classpath in listOf("compileClasspath", "runtimeClasspath")) {
      assertThat(graph.versionsOf(classpath, "wire-moshi-adapter")).containsExactly(wireVersion)
      assertThat(graph.versionsOf(classpath, "wire-runtime")).containsExactly(wireVersion)
    }
  }

  @Test
  fun doesNotAddWireArtifactsMissingFromTheGraph() {
    val fakeRepo = fakeWireRepo()

    val graph = wireGraph("align-wire-versions", fakeRepo)

    for (classpath in listOf("compileClasspath", "runtimeClasspath")) {
      // Only the runtime, which the plugin adds with a dependency.
      assertThat(graph.wireModules(classpath)).isIn(setOf("wire-runtime"), setOf("wire-runtime", "wire-runtime-jvm"))
      assertThat(graph.versionsOf(classpath, "wire-runtime")).containsExactly(wireVersion)
    }
  }

  @Test
  fun doesNotAddOtherWireArtifactsWhenOneIsInTheGraph() {
    val fakeRepo = fakeWireRepo("com.squareup.wire:wire-grpc-client:7.0.0")

    val graph = wireGraph("align-wire-versions", fakeRepo, "com.squareup.wire:wire-grpc-client:7.0.0")

    for (classpath in listOf("compileClasspath", "runtimeClasspath")) {
      assertThat(graph.wireModules(classpath).filter { it.startsWith("wire-moshi") || it.startsWith("wire-gson") }).isEmpty()
      assertThat(graph.wireModules(classpath).filter { it.startsWith("wire-schema") || it.startsWith("wire-reflector") }).isEmpty()
    }
  }

  @Test
  fun higherExplicitWireVersionWins() {
    val fakeRepo = fakeWireRepo("com.squareup.wire:wire-grpc-client:99.0.0")

    val graph = wireGraph("align-wire-versions", fakeRepo, "com.squareup.wire:wire-grpc-client:99.0.0")

    for (classpath in listOf("compileClasspath", "runtimeClasspath")) {
      assertThat(graph.versionsOf(classpath, "wire-grpc-client")).containsExactly("99.0.0")
    }
  }

  @Test
  fun doesNotAlignWireArtifactsWithoutGeneratedCode() {
    val fakeRepo = fakeWireRepo("com.squareup.wire:wire-grpc-client:7.0.0")

    // No Java or Kotlin output means no runtime dependency, and no constraints either.
    val graph = wireGraph(
      "align-wire-versions",
      fakeRepo,
      "com.squareup.wire:wire-grpc-client:7.0.0",
      extraArguments = arrayOf("-PprotoOnly=true"),
    )

    for (classpath in listOf("compileClasspath", "runtimeClasspath")) {
      assertThat(graph.versionsOf(classpath, "wire-grpc-client")).containsExactly("7.0.0")
      assertThat(graph.versionsOf(classpath, "wire-runtime")).isEmpty()
    }
  }

  @Test
  fun publishesWireVersionConstraintsInModuleMetadataOnly() {
    val fakeRepo = fakeWireRepo()
    val fixtureRoot = File("src/test/projects/align-wire-versions")

    fixtureGradleRunner(
      fixtureRoot,
      "generateMetadataFileForMavenPublication",
      "generatePomFileForMavenPublication",
      "-PfakeRepo=${fakeRepo.path}",
      "-PextraDependencies=",
    ).build()

    val module = File(fixtureRoot, "build/publications/maven/module.json").readText()
    val pom = File(fixtureRoot, "build/publications/maven/pom-default.xml").readText()

    // The constraints are published for both the compile and the runtime variants.
    val constraintBlocks = module.split("\"dependencyConstraints\"").drop(1)
    assertThat(constraintBlocks.size).isEqualTo(2)
    for (block in constraintBlocks) {
      val constraints = block.substringBefore("]")
      for (name in listOf(
        "wire-grpc-client",
        "wire-grpc-client-jvm",
        "wire-moshi-adapter",
        "wire-runtime",
        "wire-runtime-jvm",
        "wire-schema",
        "wire-schema-jvm",
      )) {
        assertThat(constraints).contains("\"module\": \"$name\"")
      }
      assertThat(Regex("\"requires\": \"$wireVersion\"").findAll(constraints).count())
        .isEqualTo(Regex("\"module\"").findAll(constraints).count())
    }
    assertThat(module).doesNotContain("\"strictly\"")

    // Only the runtime is a dependency. The constraints are not.
    val moduleDependencies = module.split("\"dependencies\"").drop(1).map { it.substringBefore("]") }
    assertThat(moduleDependencies.size).isEqualTo(2)
    for (block in moduleDependencies) {
      assertThat(block).contains("\"module\": \"wire-runtime\"")
      assertThat(block).doesNotContain("wire-grpc-client")
      assertThat(block).doesNotContain("wire-moshi-adapter")
    }

    // Gradle writes the constraints in the POM as managed versions, not as dependencies.
    assertThat(pom.substringBefore("</dependencyManagement>")).contains("<artifactId>wire-grpc-client</artifactId>")
    val pomDependencies = pom.substringAfter("</dependencyManagement>")
    assertThat(pomDependencies).contains("<artifactId>wire-runtime-jvm</artifactId>")
    assertThat(pomDependencies).doesNotContain("wire-grpc-client")
    assertThat(pomDependencies).doesNotContain("wire-moshi-adapter")
  }

  @Test
  fun alignsOlderWireArtifactInKotlinMultiplatform() {
    val fakeRepo = fakeWireRepo(
      "com.squareup.wire:wire-grpc-client:7.0.0",
      "com.squareup.wire:wire-runtime-jvm:7.0.0",
    )
    val kmpJsEnabled = System.getProperty("kjs", "true")!!.toBoolean()
    val kmpNativeEnabled = System.getProperty("knative", "true")!!.toBoolean()

    val graph = wireGraph(
      "align-wire-versions-kmp",
      fakeRepo,
      "com.squareup.wire:wire-grpc-client:7.0.0",
      "com.squareup.wire:wire-runtime-jvm:7.0.0",
      extraArguments = arrayOf("-Dkjs=$kmpJsEnabled", "-Dknative=$kmpNativeEnabled"),
    )

    for (classpath in kmpClasspaths(kmpJsEnabled, kmpNativeEnabled)) {
      assertThat(graph.versionsOf(classpath, "wire-grpc-client"), classpath).containsExactly(wireVersion)
      assertThat(graph.versionsOf(classpath, "wire-runtime"), classpath).containsExactly(wireVersion)
    }
  }

  @Test
  fun doesNotAddWireArtifactsMissingFromTheGraphInKotlinMultiplatform() {
    val fakeRepo = fakeWireRepo()
    val kmpJsEnabled = System.getProperty("kjs", "true")!!.toBoolean()
    val kmpNativeEnabled = System.getProperty("knative", "true")!!.toBoolean()

    val graph = wireGraph(
      "align-wire-versions-kmp",
      fakeRepo,
      extraArguments = arrayOf("-Dkjs=$kmpJsEnabled", "-Dknative=$kmpNativeEnabled"),
    )

    for (classpath in kmpClasspaths(kmpJsEnabled, kmpNativeEnabled)) {
      assertThat(graph.wireModules(classpath).filter { !it.startsWith("wire-runtime") }, classpath).isEmpty()
      assertThat(graph.versionsOf(classpath, "wire-runtime"), classpath).containsExactly(wireVersion)
    }
  }

  @Test
  fun alignsOlderWireArtifactInAndroidLibrary() {
    writeAndroidSdkLocalProperties(File("src/test/projects/align-wire-versions-android"))
    val fakeRepo = fakeWireRepo("com.squareup.wire:wire-grpc-client:7.0.0")

    val graph = wireGraph("align-wire-versions-android", fakeRepo, "com.squareup.wire:wire-grpc-client:7.0.0")

    for (classpath in listOf("debugCompileClasspath", "debugRuntimeClasspath")) {
      assertThat(graph.versionsOf(classpath, "wire-grpc-client"), classpath).containsExactly(wireVersion)
      assertThat(graph.versionsOf(classpath, "wire-runtime"), classpath).containsExactly(wireVersion)
      assertThat(graph.wireModules(classpath).filter { it.startsWith("wire-moshi") }, classpath).isEmpty()
    }
  }

  @Test
  fun warnsWhenProjectDeclaresOlderWireArtifact() {
    val fakeRepo = fakeWireRepo("com.squareup.wire:wire-grpc-client:7.0.0")

    val output = resolveClasspaths(fakeRepo, "com.squareup.wire:wire-grpc-client:7.0.0").output

    // One warning, although the module is on both the compile and the runtime classpath.
    assertThat(wireWarnings(output)).containsExactly(
      "Wire artifact com.squareup.wire:wire-grpc-client:7.0.0 is declared in configuration " +
        "'compileClasspath' but resolved to $wireVersion. " +
        "The Wire Gradle plugin aligns Wire artifacts to its version, $wireVersion, " +
        "because code it generates needs the matching Wire artifacts. " +
        "To silence this warning, declare wire-grpc-client at $wireVersion or newer.",
    )
  }

  @Test
  fun doesNotWarnWhenProjectDeclaresWireVersionRange() {
    val fakeRepo = fakeWireRepo("com.squareup.wire:wire-grpc-client:7.0.0")

    // The range alone selects 7.0.0, and the constraint of the plugin raises it within the range.
    val output = resolveClasspaths(fakeRepo, "com.squareup.wire:wire-grpc-client:[7.0,99.0)").output

    assertThat(wireWarnings(output)).isEmpty()
  }

  @Test
  fun doesNotWarnWhenOlderWireVersionIsOnlyTransitive() {
    val fakeRepo = fakeWireRepo("com.squareup.wire:wire-grpc-client:7.2.2")
    fakePom(
      fakeRepo,
      "com.example:old-protos:1.0",
      dependencies = listOf("com.squareup.wire:wire-grpc-client:7.2.2"),
    )

    val output = resolveClasspaths(fakeRepo, "com.example:old-protos:1.0").output

    assertThat(wireWarnings(output)).isEmpty()
  }

  @Test
  fun doesNotWarnWhenOlderWireVersionComesFromBom() {
    val fakeRepo = fakeWireRepo("com.squareup.wire:wire-grpc-client:7.2.2")
    fakePom(
      fakeRepo,
      "com.squareup.wire:wire-bom:7.2.2",
      packaging = "pom",
      managedDependencies = listOf("com.squareup.wire:wire-grpc-client:7.2.2"),
    )
    // A library which brings the older BOM, like an older published protos jar.
    fakePom(
      fakeRepo,
      "com.example:old-protos:1.0",
      dependencies = listOf("com.squareup.wire:wire-grpc-client:7.2.2"),
    )

    val output = resolveClasspaths(
      fakeRepo,
      "com.example:old-protos:1.0",
      "platform:com.squareup.wire:wire-bom:7.2.2",
      "com.squareup.wire:wire-grpc-client",
    ).output

    assertThat(wireWarnings(output)).isEmpty()
  }

  @Test
  fun warnsWhenForceKeepsOlderWireArtifact() {
    val fakeRepo = fakeWireRepo("com.squareup.wire:wire-grpc-client:7.0.0")

    val output = resolveClasspaths(
      fakeRepo,
      "com.squareup.wire:wire-grpc-client:7.0.0",
      extraArguments = arrayOf("-Pforce=com.squareup.wire:wire-grpc-client:7.0.0"),
    ).output

    assertThat(wireWarnings(output)).containsExactly(keptWarning("wire-grpc-client", "7.0.0", "forced"))
  }

  @Test
  fun warnsWhenEachDependencyUseVersionKeepsOlderWireArtifact() {
    val fakeRepo = fakeWireRepo(
      "com.squareup.wire:wire-grpc-client:7.0.0",
      "com.squareup.wire:wire-grpc-client:7.2.2",
    )

    val output = resolveClasspaths(
      fakeRepo,
      "com.squareup.wire:wire-grpc-client:7.2.2",
      extraArguments = arrayOf("-PuseVersion=com.squareup.wire:wire-grpc-client:7.0.0"),
    ).output

    assertThat(wireWarnings(output)).containsExactly(keptWarning("wire-grpc-client", "7.0.0", "selected by rule"))
  }

  @Test
  fun warnsWhenEnforcedPlatformKeepsOlderWireArtifact() {
    val fakeRepo = fakeWireRepo("com.squareup.wire:wire-grpc-client:7.2.2")
    fakePom(
      fakeRepo,
      "com.squareup.wire:wire-bom:7.2.2",
      packaging = "pom",
      managedDependencies = listOf("com.squareup.wire:wire-grpc-client:7.2.2"),
    )

    val output = resolveClasspaths(
      fakeRepo,
      "enforcedPlatform:com.squareup.wire:wire-bom:7.2.2",
      "com.squareup.wire:wire-grpc-client",
    ).output

    assertThat(wireWarnings(output)).containsExactly(keptWarning("wire-grpc-client", "7.2.2", "forced"))
  }

  @Test
  fun doesNotWarnWhenWireVersionIsTheSameOrHigher() {
    val fakeRepo = fakeWireRepo(
      "com.squareup.wire:wire-grpc-client:99.0.0",
      "com.squareup.wire:wire-moshi-adapter:$wireVersion",
    )

    val output = resolveClasspaths(
      fakeRepo,
      "com.squareup.wire:wire-grpc-client:99.0.0",
      "com.squareup.wire:wire-moshi-adapter:$wireVersion",
    ).output

    assertThat(wireWarnings(output)).isEmpty()
  }

  @Test
  fun strictOlderWireVersionStillFails() {
    val fakeRepo = fakeWireRepo("com.squareup.wire:wire-grpc-client:7.0.0")

    val result = fixtureGradleRunner(
      File("src/test/projects/align-wire-versions"),
      "resolveClasspaths",
      "-PfakeRepo=${fakeRepo.path}",
      "-PextraDependencies=strictly:com.squareup.wire:wire-grpc-client:7.0.0",
      "-PstrictResolution=true",
    ).buildAndFail()

    assertThat(result.output).all {
      contains("Cannot find a version of 'com.squareup.wire:wire-grpc-client' that satisfies the version constraints")
      contains("because of the following reason: Align Wire artifacts to the version of the Wire Gradle plugin")
    }
  }

  @Test
  fun wireVersionWarningsWorkWithConfigurationCache() {
    val fakeRepo = fakeWireRepo("com.squareup.wire:wire-grpc-client:7.0.0")
    val arguments = arrayOf("--configuration-cache")

    // The warning comes from a listener on resolution. The first run configures the build and
    // resolves the classpaths, so it warns, and stores the configuration cache entry.
    val first = resolveClasspaths(fakeRepo, "com.squareup.wire:wire-grpc-client:7.0.0", extraArguments = arguments)
    assertThat(first.output).contains("Configuration cache entry stored.")
    assertThat(wireWarnings(first.output).size).isEqualTo(1)

    // The next run does not configure the build, so the plugin is not applied and nothing listens.
    // The classpaths come from the cache entry, and Gradle does not resolve them again.
    val second = resolveClasspaths(fakeRepo, "com.squareup.wire:wire-grpc-client:7.0.0", extraArguments = arguments)
    assertThat(second.output).contains("Reusing configuration cache")
    assertThat(wireWarnings(second.output)).isEmpty()
  }

  private fun keptWarning(module: String, version: String, reason: String) = "Wire artifact com.squareup.wire:$module resolves to $version in configuration " +
    "'compileClasspath', which is older than the Wire Gradle plugin version, $wireVersion. " +
    "Gradle selected it because: $reason. " +
    "Code generated by the Wire Gradle plugin needs Wire artifacts at $wireVersion or newer. " +
    "Remove what pins $module to an older version, such as a forced version, " +
    "a substitution rule or an enforced platform."

  private fun wireWarnings(output: String) = output.lines().filter { it.startsWith("Wire artifact ") }

  /** Resolves the classpaths of the `align-wire-versions` fixture, which logs the warnings. */
  private fun resolveClasspaths(
    fakeRepo: File,
    vararg extraDependencies: String,
    extraArguments: Array<String> = arrayOf(),
  ) = fixtureGradleRunner(
    File("src/test/projects/align-wire-versions"),
    "resolveClasspaths",
    "-PfakeRepo=${fakeRepo.path}",
    "-PextraDependencies=${extraDependencies.joinToString(";")}",
    *extraArguments,
  ).build()

  private fun kmpClasspaths(js: Boolean, native: Boolean) = buildList {
    add("jvmCompileClasspath")
    add("jvmRuntimeClasspath")
    if (js) add("jsCompileClasspath")
    if (native) add("linuxX64CompileKlibraries")
  }

  /** Writes a Maven repository with POM-only modules, for example `group:name:version`. */
  private fun fakeWireRepo(vararg coordinates: String): File {
    val repo = tmpFolder.newFolder("fakeRepo")
    for (coordinate in coordinates) {
      fakePom(repo, coordinate)
    }
    return repo
  }

  private fun fakePom(
    repo: File,
    coordinate: String,
    packaging: String = "jar",
    dependencies: List<String> = listOf(),
    managedDependencies: List<String> = listOf(),
  ) {
    fun xml(tag: String, coordinates: List<String>) = coordinates.joinToString("\n") {
      val (group, name, version) = it.split(":")
      "<$tag><groupId>$group</groupId><artifactId>$name</artifactId><version>$version</version></$tag>"
    }

    val (group, name, version) = coordinate.split(":")
    val directory = File(repo, "${group.replace('.', '/')}/$name/$version").also { it.mkdirs() }
    File(directory, "$name-$version.pom").writeText(
      """
      |<project>
      |  <modelVersion>4.0.0</modelVersion>
      |  <groupId>$group</groupId>
      |  <artifactId>$name</artifactId>
      |  <version>$version</version>
      |  <packaging>$packaging</packaging>
      |  <dependencyManagement><dependencies>
      |${xml("dependency", managedDependencies)}
      |  </dependencies></dependencyManagement>
      |  <dependencies>
      |${xml("dependency", dependencies)}
      |  </dependencies>
      |</project>
      |
      """.trimMargin(),
    )
  }

  /** Resolved Wire modules by classpath, from the `printWireGraph` task of an alignment fixture. */
  private class WireGraph(private val modules: Map<String, List<Pair<String, String>>>) {
    fun wireModules(classpath: String) = modules[classpath].orEmpty().map { it.first }.toSet()

    /** Versions of the module [name] and of its platform modules, such as `-jvm` or `-js`. */
    fun versionsOf(classpath: String, name: String) = modules[classpath].orEmpty()
      .filter { it.first.matches(Regex("${Regex.escape(name)}(-jvm|-js|-linuxx64)?")) }
      .map { it.second }
      .distinct()
  }

  private fun wireGraph(
    fixture: String,
    fakeRepo: File,
    vararg extraDependencies: String,
    extraArguments: Array<String> = arrayOf(),
  ): WireGraph {
    val result = fixtureGradleRunner(
      File("src/test/projects/$fixture"),
      "printWireGraph",
      "--quiet",
      "-PfakeRepo=${fakeRepo.path}",
      "-PextraDependencies=${extraDependencies.joinToString(";")}",
      *extraArguments,
    ).build()

    val modules = mutableMapOf<String, MutableList<Pair<String, String>>>()
    for (line in result.output.lines().filter { it.startsWith("WIRE_GRAPH ") }) {
      val (_, classpath, moduleAndVersion) = line.split(" ")
      val (name, version) = moduleAndVersion.split(":")
      modules.getOrPut(classpath) { mutableListOf() } += name to version
    }
    return WireGraph(modules)
  }

  companion object {
    private val OUTPUT_DIRECTORY_NAMES = arrayOf("build", "custom")

    private fun getOutputDirectories(root: File): List<File> {
      if (!root.isDirectory) return emptyList()
      if (root.isDirectory && root.name in OUTPUT_DIRECTORY_NAMES) return listOf(root)
      return root.listFiles()!!.flatMap { getOutputDirectories(it) }
    }

    // This follows symlink so don't use it at home.
    @Throws(IOException::class)
    fun unsafeDelete(f: File) {
      if (f.isDirectory) {
        for (c in f.listFiles()!!) unsafeDelete(c)
      }
      f.delete()
    }
  }

  private fun fixtureGradleRunner(
    fixtureDir: File,
    vararg tasks: String = arrayOf("generateProtos", "--info", "--no-build-cache"),
  ): GradleRunner {
    val gradleRoot = File(fixtureDir, "gradle").also { it.mkdir() }
    File("../gradle/wrapper").copyRecursively(File(gradleRoot, "wrapper"), true)

    return GradleRunner.create()
      .withProjectDir(fixtureDir)
      .withArguments(
        *tasks,
        "--stacktrace",
        "-PwireVersion=$wireVersion",
      )
      .withDebug(true) // Do not use a daemon.
  }
}

/**
 * Asserts the file does not exists.
 */
private fun Assert<File>.doesNotExist() = given { actual ->
  if (!actual.exists()) return
  expected("not to exist")
}
