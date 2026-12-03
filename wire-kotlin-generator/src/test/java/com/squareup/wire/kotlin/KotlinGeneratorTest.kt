/*
 * Copyright (C) 2018 Square, Inc.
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
package com.squareup.wire.kotlin

import assertk.all
import assertk.assertThat
import assertk.assertions.contains
import assertk.assertions.containsMatch
import assertk.assertions.doesNotContain
import assertk.assertions.isEqualTo
import com.squareup.kotlinpoet.FileSpec
import com.squareup.wire.buildSchema
import com.squareup.wire.kotlin.KotlinGenerator.Companion.sanitizeKdoc
import com.squareup.wire.schema.PruningRules
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertTrue
import kotlin.text.RegexOption.DOT_MATCHES_ALL
import okio.Path.Companion.toPath

class KotlinGeneratorTest {
  @Test fun basic() {
    val schema = buildSchema {
      add(
        "message.proto".toPath(),
        """
        |message Person {
        |	required string name = 1;
        |	required int32 id = 2;
        |	optional string email = 3;
        |	enum PhoneType {
        |		HOME = 0;
        |		WORK = 1;
        |		MOBILE = 2;
        |	}
        |	message PhoneNumber {
        |		required string number = 1;
        |		optional PhoneType type = 2 [default = HOME];
        |	}
        |	repeated PhoneNumber phone = 4;
        |}
        """.trimMargin(),
      )
    }
    val code = KotlinWithProfilesGenerator(schema).generateKotlin("Person").replace("\n", "")
    assertThat(code).contains("class Person")
    assertThat(code).contains("object : ProtoAdapter<PhoneNumber>(")
    assertThat(code).contains("FieldEncoding.LENGTH_DELIMITED")
    assertThat(code).contains("PhoneNumber::class")
    assertThat(code).contains("override fun encode(writer: ProtoWriter, `value`: Person)")
    assertTrue(
      code.contains("enum class PhoneType(    override val `value`: Int,  ) : WireEnum"),
    )
    assertThat(code).contains("fun fromValue(`value`: Int): PhoneType?")
    assertThat(code).contains("WORK(1),")
  }

  @Test fun nestedTypeNamedBuilderIsRenamed() {
    val schema = buildSchema {
      add(
        "message.proto".toPath(),
        """
        |syntax = "proto2";
        |message Foo {
        |	optional string name = 1;
        |	message Builder {
        |		optional string value = 1;
        |	}
        |}
        """.trimMargin(),
      )
    }
    val code = KotlinWithProfilesGenerator(schema).generateKotlin("Foo", javaInterop = true)
    assertThat(code).contains("public class Builder_")
    assertThat(code).doesNotContain("public class Builder(")
  }

  @Test fun nestedTypeNamedBuilderIsRenamedInBuildersOnlyMode() {
    val schema = buildSchema {
      add(
        "message.proto".toPath(),
        """
        |syntax = "proto2";
        |message Foo {
        |	optional string name = 1;
        |	message Builder {
        |		optional string value = 1;
        |	}
        |}
        """.trimMargin(),
      )
    }
    val code = KotlinWithProfilesGenerator(schema)
      .generateKotlin("Foo", buildersOnly = true, javaInterop = false)
    assertThat(code).contains("public class Builder_")
    assertThat(code).doesNotContain("public class Builder(")
  }

  @Test fun topLevelMessageNamedBuilderIsRenamed() {
    val schema = buildSchema {
      add(
        "message.proto".toPath(),
        """
        |syntax = "proto2";
        |message Builder {
        |	optional string value = 1;
        |}
        """.trimMargin(),
      )
    }
    val code = KotlinWithProfilesGenerator(schema).generateKotlin("Builder", javaInterop = true)
    assertThat(code).contains("public class Builder_")
    assertThat(code).doesNotContain("public class Builder(")
  }

  @Test fun prunedNestedMessageNamedBuilderIsRenamed() {
    val schema = buildSchema {
      add(
        "message.proto".toPath(),
        """
        |syntax = "proto2";
        |message A {
        |	message Builder {
        |		optional string value = 1;
        |	}
        |}
        """.trimMargin(),
      )
    }
    val pruned = schema.prune(PruningRules.Builder().addRoot("A.Builder").build())
    val kotlinGenerator = KotlinGenerator.invoke(pruned, javaInterop = true)
    val typeSpec = kotlinGenerator.generateType(pruned.getType("A")!!)
    val code = FileSpec.get("", typeSpec).toString()

    assertThat(code).contains("public class Builder_")
    assertThat(code).doesNotContain("public class Builder(")
  }

  @Test fun prunedNestedEnumNamedBuilderIsNotRenamed() {
    val schema = buildSchema {
      add(
        "message.proto".toPath(),
        """
        |syntax = "proto2";
        |message A {
        |	enum Builder {
        |		VALUE = 0;
        |	}
        |}
        """.trimMargin(),
      )
    }
    val pruned = schema.prune(PruningRules.Builder().addRoot("A.Builder").build())
    val kotlinGenerator = KotlinGenerator.invoke(pruned, javaInterop = true)
    val typeSpec = kotlinGenerator.generateType(pruned.getType("A")!!)
    val code = FileSpec.get("", typeSpec).toString()

    assertThat(code).contains("public enum class Builder(")
    assertThat(code).doesNotContain("public enum class Builder_(")
  }

  @Test fun generateSealedClassEnumForProto2() {
    val schema = buildSchema {
      add(
        "message.proto".toPath(),
        """
        |syntax = "proto2";
        |enum PhoneType {
        |	HOME = 0;
        |	WORK = 1;
        |	MOBILE = 2;
        |}
        """.trimMargin(),
      )
    }
    val code = KotlinWithProfilesGenerator(schema)
      .generateKotlin("PhoneType", enumMode = EnumMode.SEALED_CLASS)
    assertThat(code).contains("data object HOME")
    assertThat(code).contains("data object WORK")
    assertThat(code).contains("data object MOBILE")
    assertThat(code).contains("data class Unrecognized internal constructor(")
  }

  @Test fun generateSealedClassEnumForProto3() {
    val schema = buildSchema {
      add(
        "message.proto".toPath(),
        """
        |syntax = "proto3";
        |enum PhoneType {
        |	HOME = 0;
        |	WORK = 1;
        |	MOBILE = 2;
        |}
        """.trimMargin(),
      )
    }
    val code = KotlinWithProfilesGenerator(schema)
      .generateKotlin("PhoneType", enumMode = EnumMode.SEALED_CLASS)
    assertThat(code).contains("data object HOME")
    assertThat(code).contains("data object WORK")
    assertThat(code).contains("data object MOBILE")
    assertThat(code).contains("data class Unrecognized internal constructor(")
  }

  @Test fun sealedClassEnumAdapterReadsIdentityLazily() {
    val schema = buildSchema {
      add(
        "message.proto".toPath(),
        """
        |syntax = "proto3";
        |enum PhoneType {
        |	HOME = 0;
        |	WORK = 1;
        |}
        """.trimMargin(),
      )
    }
    val code = KotlinWithProfilesGenerator(schema)
      .generateKotlin("PhoneType", enumMode = EnumMode.SEALED_CLASS)
    assertThat(code).contains(
      """
      |    ) {
      |      override val identity: PhoneType?
      |        get() = PhoneType.HOME
      |
      """.trimMargin(),
    )
  }

  @Test fun sealedClassEnumAdapterForProto2HasNoIdentityOverride() {
    val schema = buildSchema {
      add(
        "message.proto".toPath(),
        """
        |syntax = "proto2";
        |enum PhoneType {
        |	HOME = 0;
        |	WORK = 1;
        |}
        """.trimMargin(),
      )
    }
    val code = KotlinWithProfilesGenerator(schema)
      .generateKotlin("PhoneType", enumMode = EnumMode.SEALED_CLASS)
    assertThat(code).doesNotContain("override val identity")
  }

  @Test fun sealedClassEnumOptionOverridesGlobalEnumClassMode() {
    val schema = buildSchema {
      add(
        "message.proto".toPath(),
        """
        |syntax = "proto3";
        |import "wire/extensions.proto";
        |
        |enum PhoneType {
        |  option (wire.enum_mode) = "sealed_class";
        |	HOME = 0;
        |	WORK = 1;
        |}
        """.trimMargin(),
      )
    }
    val code = KotlinWithProfilesGenerator(schema)
      .generateKotlin("PhoneType", enumMode = EnumMode.ENUM_CLASS)
    assertThat(code).contains("public sealed class PhoneType(")
    assertThat(code).contains("public fun fromValue(`value`: Int): PhoneType = when (`value`) {")
    assertThat(code).contains("else -> Unrecognized(`value`)")
    assertThat(code).contains("override val identity: PhoneType?")
  }

  @Test fun enumClassEnumOptionOverridesGlobalSealedClassMode() {
    val schema = buildSchema {
      add(
        "message.proto".toPath(),
        """
        |syntax = "proto3";
        |import "wire/extensions.proto";
        |
        |enum PhoneType {
        |  option (wire.enum_mode) = "enum_class";
        |	HOME = 0;
        |	WORK = 1;
        |}
        """.trimMargin(),
      )
    }
    val code = KotlinWithProfilesGenerator(schema)
      .generateKotlin("PhoneType", enumMode = EnumMode.SEALED_CLASS)
    assertThat(code).contains("public enum class PhoneType(")
    assertThat(code).contains("public fun fromValue(`value`: Int): PhoneType? = when (`value`) {")
    assertThat(code).contains("else -> null")
    assertThat(code).doesNotContain("Unrecognized")
    assertThat(code).doesNotContain("override val identity")
  }

  @Test fun enumClassAdapterHasNoIdentityOverride() {
    val schema = buildSchema {
      add(
        "message.proto".toPath(),
        """
        |syntax = "proto3";
        |enum PhoneType {
        |	HOME = 0;
        |	WORK = 1;
        |}
        """.trimMargin(),
      )
    }
    val code = KotlinWithProfilesGenerator(schema)
      .generateKotlin("PhoneType", enumMode = EnumMode.ENUM_CLASS)
    assertThat(code).doesNotContain("override val identity")
  }

  @Test fun generatedAdaptersDoNotHaveTrailingSpaces() {
    val schema = buildSchema {
      add(
        "message.proto".toPath(),
        """
        |message Message {
        |  optional Enum value = 1;
        |}
        |
        |enum Enum {
        |  A = 0;
        |}
        """.trimMargin(),
      )
    }
    val generator = KotlinWithProfilesGenerator(schema)

    assertThat(generator.generateKotlin("Message")).doesNotContain(" \n")
    assertThat(generator.generateKotlin("Enum")).doesNotContain(" \n")
  }

  @Test fun defaultValues() {
    val schema = buildSchema {
      add(
        "message.proto".toPath(),
        """
        |message Message {
        |  optional int32 a = 1 [default = 10 ];
        |  optional int32 b = 2 [default = 0x20 ];
        |  optional int64 c = 3 [default = 11 ];
        |  optional int64 d = 4 [default = 0x21 ];
        |  optional float e = 5 [default = 806 ];
        |  optional double f = 6 [default = -0];
        |  optional double g = 7 [default = 0.0];
        |  optional double h = 8 [default = -1.0];
        |  optional double i = 9 [default = 1e10];
        |  optional double j = 10 [default = -1e-2];
        |  optional double k = 11 [default = -1.23e45];
        |  optional double l = 12 [default = 255];
        |  optional double m = 13 [default = inf];
        |  optional double n = 14 [default = -inf];
        |  optional double o = 15 [default = nan];
        |  optional double p = 16 [default = -nan];
        |  optional int32 q = 17 [default = -0x80000000];
        |  optional int64 r = 18 [default = -0x7FFFFFFF];
        |}
        """.trimMargin(),
      )
    }
    val code = KotlinWithProfilesGenerator(schema).generateKotlin("Message")
    assertThat(code).contains("const val DEFAULT_A: Int = 10")
    assertThat(code).contains("const val DEFAULT_B: Int = 32")
    assertThat(code).contains("const val DEFAULT_C: Long = 11L")
    assertThat(code).contains("const val DEFAULT_D: Long = 33L")
    assertThat(code).contains("const val DEFAULT_E: Float = 806f")
    assertThat(code).contains("const val DEFAULT_F: Double = -0.0")
    assertThat(code).contains("const val DEFAULT_G: Double = 0.0")
    assertThat(code).contains("const val DEFAULT_H: Double = -1.0")
    assertThat(code).contains("const val DEFAULT_I: Double = 10_000_000_000.0")
    assertThat(code).contains("const val DEFAULT_J: Double = -0.01")
    assertThat(code).contains(
      "public const val DEFAULT_K: Double =\n" +
        "        -1_230_000_000_000_000_000_000_000_000_000_000_000_000_000_000.0",
    )
    assertThat(code).contains("const val DEFAULT_L: Double = 255.0")
    assertThat(code).contains("const val DEFAULT_M: Double = Double.POSITIVE_INFINITY")
    assertThat(code).contains("const val DEFAULT_N: Double = Double.NEGATIVE_INFINITY")
    assertThat(code).contains("const val DEFAULT_O: Double = Double.NaN")
    assertThat(code).contains("const val DEFAULT_P: Double = Double.NaN")
    assertThat(code).contains("const val DEFAULT_Q: Int = Int.MIN_VALUE")
    assertThat(code).contains("const val DEFAULT_R: Long = -2_147_483_647L")
  }

  @Test fun bytesDefaultsNameUtf8BytesOfRawChars() {
    val schema = buildSchema {
      add(
        "message.proto".toPath(),
        """
        |message Message {
        |  optional bytes raw = 1 [default = "é"];
        |  optional bytes octal = 2 [default = "\351"];
        |  optional bytes escape = 3 [default = "\u00e9"];
        |}
        """.trimMargin(),
      )
    }
    val code = KotlinWithProfilesGenerator(schema).generateKotlin("Message")
    // The bytes are c3 a9 for a raw char and a unicode escape, and e9 for an octal escape.
    assertThat(code.substringAfter("DEFAULT_RAW").substringBefore("@JvmField"))
      .contains("\"w6k=\".decodeBase64()")
    assertThat(code.substringAfter("DEFAULT_OCTAL").substringBefore("@JvmField"))
      .contains("\"6Q==\".decodeBase64()")
    assertThat(code.substringAfter("DEFAULT_ESCAPE").substringBefore("@JvmField"))
      .contains("\"w6k=\".decodeBase64()")
  }

  @Test fun stringDefaultsKeepTrailingNewlines() {
    val schema = buildSchema {
      add(
        "message.proto".toPath(),
        """
        |message Message {
        |  optional string nl = 1 [default = "\n"];
        |  optional string nl_unicode = 2 [default = "\u000a"];
        |  optional string cr = 3 [default = "\r"];
        |  optional string crlf = 4 [default = "\r\n"];
        |  optional string nl_nl = 5 [default = "\n\n"];
        |  optional string space_nl = 6 [default = " \n"];
        |  optional string nl_space = 7 [default = "\n "];
        |  optional string tab = 8 [default = "\t"];
        |  optional string space = 9 [default = " "];
        |  optional string spaces = 10 [default = "   "];
        |  optional string dollar = 11 [default = "a${'$'}b ${'$'}{c} ${'$'}"];
        |  optional string inner = 12 [default = "a\nb"];
        |  optional string lead = 13 [default = "\na"];
        |  optional string trail = 14 [default = "a\n"];
        |  optional string surrogate_nl = 15 [default = "x\ud83d\n"];
        |}
        """.trimMargin(),
      )
    }
    val code = KotlinWithProfilesGenerator(schema).generateKotlin("Message")
    assertThat(code).contains("DEFAULT_NL: String = \"\\n\"")
    assertThat(code).contains("DEFAULT_NL_UNICODE: String = \"\\n\"")
    assertThat(code).contains("DEFAULT_CR: String = \"\\r\"")
    assertThat(code).contains("DEFAULT_CRLF: String = \"\\r\\n\"")
    assertThat(code).contains("DEFAULT_NL_NL: String = \"\\n\\n\"")
    assertThat(code).contains("DEFAULT_SPACE_NL: String = \" \\n\"")
    assertThat(code).contains("DEFAULT_NL_SPACE: String = \"\\n \"")
    assertThat(code).contains("DEFAULT_TAB: String = \"\\t\"")
    assertThat(code).contains("DEFAULT_SPACE: String = \" \"")
    assertThat(code).contains("DEFAULT_SPACES: String = \"   \"")
    assertThat(code).contains("DEFAULT_DOLLAR: String = \"a\${'\$'}b \${'\$'}{c} \${'\$'}\"")
    assertThat(code).contains("DEFAULT_INNER_: String = \"a\\nb\"")
    assertThat(code).contains("DEFAULT_LEAD: String = \"\\na\"")
    assertThat(code).contains("DEFAULT_TRAIL: String = \"a\\n\"")
    assertThat(code).contains("DEFAULT_SURROGATE_NL: String = \"x\" + \"\\ud83d\" + \"\\n\"")
  }

  @Test fun stringDefaultWithLoneSurrogateIsWrittenAsEscape() {
    val schema = buildSchema {
      add(
        "message.proto".toPath(),
        """
        |message Message {
        |  optional string head = 1 [default = "\ud83d"];
        |  optional string trail = 2 [default = "a\ude00b"];
        |  optional string pair = 3 [default = "\ud83d\ude00"];
        |}
        """.trimMargin(),
      )
    }
    val code = KotlinWithProfilesGenerator(schema).generateKotlin("Message")
    assertThat(code).contains("DEFAULT_HEAD: String = \"\\ud83d\"")
    assertThat(code).contains("DEFAULT_TRAIL: String = \"a\" + \"\\ude00\" + \"b\"")
    // A pair is written as is.
    assertThat(code).contains("DEFAULT_PAIR: String = \"\uD83D\uDE00\"")
  }

  @Test fun nameAllocatorIsUsed() {
    val schema = buildSchema {
      add(
        "message.proto".toPath(),
        """
        |message Message {
        |  required float when = 1;
        |  required int32 ADAPTER = 2;
        |  optional int64 adapter = 3;
        |}
        """.trimMargin(),
      )
    }
    val code = KotlinWithProfilesGenerator(schema).generateKotlin("Message")
    assertThat(code).contains("val when_: Float")
    assertThat(code).contains("val ADAPTER_: Int")
    assertThat(code).contains("val adapter_: Long?")
    assertThat(code).contains("var size = value.unknownFields.size")
    assertThat(code).contains("size += ProtoAdapter.FLOAT.encodedSizeWithTag(1, value.when_)")
    assertThat(code).contains("ProtoAdapter.FLOAT.encodeWithTag(writer, 1, value.when_)")
    assertThat(code).contains("ProtoAdapter.FLOAT.encodeWithTag(writer, 1, value.when_)")
    assertThat(code).contains("1 -> when_ = ProtoAdapter.FLOAT.decode(reader)")
  }

  @Test fun enclosing() {
    val schema = buildSchema {
      add(
        "message.proto".toPath(),
        """
          |message A {
          |  message B {
          |  }
          |  optional B b = 1;
          |}
        """.trimMargin(),
      )
    }

    val pruned = schema.prune(PruningRules.Builder().addRoot("A.B").build())

    val kotlinGenerator = KotlinGenerator.invoke(pruned)
    val typeSpec = kotlinGenerator.generateType(pruned.getType("A")!!)
    assertThat(FileSpec.get("", typeSpec).toString()).all {
      contains(
        """
      |@WireEnclosingType
      |public class A private constructor() {
        """.trimMargin(),
      )
      containsMatch(
        "class B(.*) : Message<B, Nothing>".toRegex(DOT_MATCHES_ALL),
      )
    }
  }

  @Test fun requestResponse() {
    val expectedInterface = """
          |package routeguide
          |
          |import com.squareup.wire.GrpcCall
          |import com.squareup.wire.Service
          |
          |/**
          | * RouteGuide service interface.
          | */
          |public interface RouteGuideClient : Service {
          |  /**
          |   * Returns the \[Feature\] for a \[Point\].
          |   */
          |  public fun GetFeature(): GrpcCall<Point, Feature>
          |}
          |
    """.trimMargin()
    val expectedImplementation = """
          |package routeguide
          |
          |import com.squareup.wire.GrpcCall
          |import com.squareup.wire.GrpcClient
          |import com.squareup.wire.GrpcMethod
          |
          |/**
          | * RouteGuide service interface.
          | */
          |public class GrpcRouteGuideClient(
          |  private val client: GrpcClient,
          |) : RouteGuideClient {
          |  /**
          |   * Returns the \[Feature\] for a \[Point\].
          |   */
          |  override fun GetFeature(): GrpcCall<Point, Feature> = client.newCall(GrpcMethod(
          |      path = "/routeguide.RouteGuide/GetFeature",
          |      requestAdapter = Point.ADAPTER,
          |      responseAdapter = Feature.ADAPTER
          |  ))
          |}
          |
    """.trimMargin()

    val schema = buildSchema {
      add(
        "routeguide.proto".toPath(),
        """
          |package routeguide;
          |
          |// RouteGuide service interface.
          |service RouteGuide {
          |  // Returns the [Feature] for a [Point].
          |  rpc GetFeature(Point) returns (Feature) {}
          |}
          |$pointMessage
          |$featureMessage
          |
        """.trimMargin(),
      )
    }
    assertThat(KotlinWithProfilesGenerator(schema).generateGrpcKotlin("routeguide.RouteGuide")).isEqualTo(
      listOf(expectedInterface, expectedImplementation),
    )
  }

  @Test fun blockingSingleRequestSingleResponse() {
    //language=kotlin
    val expected = """
        package routeguide

        import com.squareup.wire.Service
        import com.squareup.wire.WireRpc

        /**
         * RouteGuide service interface.
         */
        public interface RouteGuideBlockingServer : Service {
          /**
           * Returns the \[Feature\] for a \[Point\].
           */
          @WireRpc(
            path = "/routeguide.RouteGuide/GetFeature",
            requestAdapter = "routeguide.Point#ADAPTER",
            responseAdapter = "routeguide.Feature#ADAPTER",
            sourceFile = "routeguide.proto",
          )
          public fun GetFeature(request: Point): Feature
        }

    """.trimIndent()

    val schema = buildSchema {
      add(
        "routeguide.proto".toPath(),
        """
          |package routeguide;
          |
          |// RouteGuide service interface.
          |service RouteGuide {
          |  // Returns the [Feature] for a [Point].
          |  rpc GetFeature(Point) returns (Feature) {}
          |}
          |$pointMessage
          |$featureMessage
          |
        """.trimMargin(),
      )
    }
    assertThat(
      KotlinWithProfilesGenerator(schema).generateGrpcKotlin(
        "routeguide.RouteGuide",
        rpcCallStyle = RpcCallStyle.BLOCKING,
        rpcRole = RpcRole.SERVER,
      ),
    ).isEqualTo(listOf(expected))
  }

  @Test fun blockingStreamingRequestSingleResponse() {
    //language=kotlin
    val expected = """
        package routeguide

        import com.squareup.wire.MessageSource
        import com.squareup.wire.Service
        import com.squareup.wire.WireRpc

        /**
         * RouteGuide service interface.
         */
        public interface RouteGuideBlockingServer : Service {
          /**
           * Creates a \[RouteSummary\] based on the provided \[Point\]s.
           */
          @WireRpc(
            path = "/routeguide.RouteGuide/RecordRoute",
            requestAdapter = "routeguide.Point#ADAPTER",
            responseAdapter = "routeguide.RouteSummary#ADAPTER",
            sourceFile = "routeguide.proto",
          )
          public fun RecordRoute(request: MessageSource<Point>): RouteSummary
        }

    """.trimIndent()

    val schema = buildSchema {
      add(
        "routeguide.proto".toPath(),
        """
          |package routeguide;
          |
          |// RouteGuide service interface.
          |service RouteGuide {
          |  // Creates a [RouteSummary] based on the provided [Point]s.
          |  rpc RecordRoute(stream Point) returns (RouteSummary) {}
          |}
          |$pointMessage
          |$routeSummaryMessage
          |
        """.trimMargin(),
      )
    }
    assertThat(
      KotlinWithProfilesGenerator(schema).generateGrpcKotlin(
        "routeguide.RouteGuide",
        rpcCallStyle = RpcCallStyle.BLOCKING,
        rpcRole = RpcRole.SERVER,
      ),
    ).isEqualTo(listOf(expected))
  }

  @Test fun blockingSingleRequestStreamingResponse() {
    //language=kotlin
    val expected = """
        package routeguide

        import com.squareup.wire.MessageSink
        import com.squareup.wire.Service
        import com.squareup.wire.WireRpc

        /**
         * RouteGuide service interface.
         */
        public interface RouteGuideBlockingServer : Service {
          /**
           * Returns the \[Feature\]s within a \[Rectangle\].
           */
          @WireRpc(
            path = "/routeguide.RouteGuide/ListFeatures",
            requestAdapter = "routeguide.Rectangle#ADAPTER",
            responseAdapter = "routeguide.Feature#ADAPTER",
            sourceFile = "routeguide.proto",
          )
          public fun ListFeatures(request: Rectangle, response: MessageSink<Feature>)
        }

    """.trimIndent()

    val schema = buildSchema {
      add(
        "routeguide.proto".toPath(),
        """
          |package routeguide;
          |
          |// RouteGuide service interface.
          |service RouteGuide {
          |  // Returns the [Feature]s within a [Rectangle].
          |  rpc ListFeatures(Rectangle) returns (stream Feature) {}
          |}
          |$pointMessage
          |$rectangeMessage
          |$featureMessage
          |
        """.trimMargin(),
      )
    }
    assertThat(
      KotlinWithProfilesGenerator(schema).generateGrpcKotlin(
        "routeguide.RouteGuide",
        rpcCallStyle = RpcCallStyle.BLOCKING,
        rpcRole = RpcRole.SERVER,
      ),
    ).isEqualTo(listOf(expected))
  }

  @Test fun blockingStreamingRequestStreamingResponse() {
    //language=kotlin
    val expected = """
        package routeguide

        import com.squareup.wire.MessageSink
        import com.squareup.wire.MessageSource
        import com.squareup.wire.Service
        import com.squareup.wire.WireRpc

        /**
         * RouteGuide service interface.
         */
        public interface RouteGuideBlockingServer : Service {
          /**
           * Chat with someone using a \[RouteNote\].
           */
          @WireRpc(
            path = "/routeguide.RouteGuide/RouteChat",
            requestAdapter = "routeguide.RouteNote#ADAPTER",
            responseAdapter = "routeguide.RouteNote#ADAPTER",
            sourceFile = "routeguide.proto",
          )
          public fun RouteChat(request: MessageSource<RouteNote>, response: MessageSink<RouteNote>)
        }

    """.trimIndent()

    val schema = buildSchema {
      add(
        "routeguide.proto".toPath(),
        """
          |package routeguide;
          |
          |/**
          | * RouteGuide service interface.
          | */
          |service RouteGuide {
          |  // Chat with someone using a [RouteNote].
          |  rpc RouteChat(stream RouteNote) returns (stream RouteNote) {}
          |}
          |$pointMessage
          |$rectangeMessage
          |$routeNoteMessage
          |
        """.trimMargin(),
      )
    }
    assertThat(
      KotlinWithProfilesGenerator(schema).generateGrpcKotlin(
        "routeguide.RouteGuide",
        rpcCallStyle = RpcCallStyle.BLOCKING,
        rpcRole = RpcRole.SERVER,
      ),
    ).isEqualTo(listOf(expected))
  }

  @Test fun javaPackageOption() {
    // Note that the @WireRpc path does not use the Java package option.
    //language=kotlin
    val expected = """
        package com.squareup.routeguide

        import com.squareup.wire.Service
        import com.squareup.wire.WireRpc

        /**
         * RouteGuide service interface.
         */
        public interface RouteGuideBlockingServer : Service {
          /**
           * Returns the \[Feature\] for a \[Point\].
           */
          @WireRpc(
            path = "/routeguide.RouteGuide/GetFeature",
            requestAdapter = "com.squareup.routeguide.Point#ADAPTER",
            responseAdapter = "com.squareup.routeguide.Feature#ADAPTER",
            sourceFile = "routeguide.proto",
          )
          public fun GetFeature(request: Point): Feature
        }

    """.trimIndent()

    val schema = buildSchema {
      add(
        "routeguide.proto".toPath(),
        """
          |package routeguide;
          |
          |option java_package = "com.squareup.routeguide";
          |
          |/**
          | * RouteGuide service interface.
          | */
          |service RouteGuide {
          |  /**
          |   * Returns the [Feature] for a [Point].
          |   */
          |  rpc GetFeature(Point) returns (Feature) {}
          |}
          |$pointMessage
          |$featureMessage
          |
        """.trimMargin(),
      )
    }
    assertThat(
      KotlinWithProfilesGenerator(schema).generateGrpcKotlin(
        "routeguide.RouteGuide",
        rpcCallStyle = RpcCallStyle.BLOCKING,
        rpcRole = RpcRole.SERVER,
      ),
    ).isEqualTo(listOf(expected))
  }

  @Test fun noPackage() {
    val expectedInterface = """
          |import com.squareup.wire.GrpcCall
          |import com.squareup.wire.Service
          |
          |/**
          | * RouteGuide service interface.
          | */
          |public interface RouteGuideClient : Service {
          |  /**
          |   * Returns the \[Feature\] for a \[Point\].
          |   */
          |  public fun GetFeature(): GrpcCall<Point, Feature>
          |}
          |
    """.trimMargin()
    val expectedImplementation = """
          |import com.squareup.wire.GrpcCall
          |import com.squareup.wire.GrpcClient
          |import com.squareup.wire.GrpcMethod
          |
          |/**
          | * RouteGuide service interface.
          | */
          |public class GrpcRouteGuideClient(
          |  private val client: GrpcClient,
          |) : RouteGuideClient {
          |  /**
          |   * Returns the \[Feature\] for a \[Point\].
          |   */
          |  override fun GetFeature(): GrpcCall<Point, Feature> = client.newCall(GrpcMethod(
          |      path = "/RouteGuide/GetFeature",
          |      requestAdapter = Point.ADAPTER,
          |      responseAdapter = Feature.ADAPTER
          |  ))
          |}
          |
    """.trimMargin()

    val schema = buildSchema {
      add(
        "routeguide.proto".toPath(),
        """
          |/** RouteGuide service interface. */
          |service RouteGuide {
          |  /**
          |   * Returns the [Feature] for a [Point].
          |   */
          |  rpc GetFeature(Point) returns (Feature) {}
          |}
          |$pointMessage
          |$featureMessage
          |
        """.trimMargin(),
      )
    }
    assertThat(KotlinWithProfilesGenerator(schema).generateGrpcKotlin("RouteGuide")).isEqualTo(
      listOf(expectedInterface, expectedImplementation),
    )
  }

  @Test fun multiDepthPackage() {
    val expectedInterface = """
          |package routeguide.grpc
          |
          |import com.squareup.wire.GrpcCall
          |import com.squareup.wire.Service
          |
          |/**
          | * RouteGuide service interface.
          | */
          |public interface RouteGuideClient : Service {
          |  /**
          |   * Returns the \[Feature\] at the given \[Point\].
          |   */
          |  public fun GetFeature(): GrpcCall<Point, Feature>
          |}
          |
    """.trimMargin()
    val expectedImplementation = """
          |package routeguide.grpc
          |
          |import com.squareup.wire.GrpcCall
          |import com.squareup.wire.GrpcClient
          |import com.squareup.wire.GrpcMethod
          |
          |/**
          | * RouteGuide service interface.
          | */
          |public class GrpcRouteGuideClient(
          |  private val client: GrpcClient,
          |) : RouteGuideClient {
          |  /**
          |   * Returns the \[Feature\] at the given \[Point\].
          |   */
          |  override fun GetFeature(): GrpcCall<Point, Feature> = client.newCall(GrpcMethod(
          |      path = "/routeguide.grpc.RouteGuide/GetFeature",
          |      requestAdapter = Point.ADAPTER,
          |      responseAdapter = Feature.ADAPTER
          |  ))
          |}
          |
    """.trimMargin()

    val schema = buildSchema {
      add(
        "routeguide.proto".toPath(),
        """
          |package routeguide.grpc;
          |
          |/**
          | * RouteGuide service interface.
          | */
          |service RouteGuide {
          |  // Returns the [Feature] at the given [Point].
          |  rpc GetFeature(Point) returns (Feature) {}
          |}
          |$pointMessage
          |$featureMessage
          |
        """.trimMargin(),
      )
    }
    assertThat(KotlinWithProfilesGenerator(schema).generateGrpcKotlin("routeguide.grpc.RouteGuide")).isEqualTo(
      listOf(expectedInterface, expectedImplementation),
    )
  }

  @Test fun streamingRequest() {
    val expectedInterface = """
          |package routeguide
          |
          |import com.squareup.wire.GrpcStreamingCall
          |import com.squareup.wire.Service
          |
          |/**
          | * RouteGuide service interface.
          | */
          |public interface RouteGuideClient : Service {
          |  /**
          |   * Records a route made up of the provided \[Point\]s.
          |   */
          |  public fun RecordRoute(): GrpcStreamingCall<Point, RouteSummary>
          |}
          |
    """.trimMargin()
    val expectedImplementation = """
          |package routeguide
          |
          |import com.squareup.wire.GrpcClient
          |import com.squareup.wire.GrpcMethod
          |import com.squareup.wire.GrpcStreamingCall
          |
          |/**
          | * RouteGuide service interface.
          | */
          |public class GrpcRouteGuideClient(
          |  private val client: GrpcClient,
          |) : RouteGuideClient {
          |  /**
          |   * Records a route made up of the provided \[Point\]s.
          |   */
          |  override fun RecordRoute(): GrpcStreamingCall<Point, RouteSummary> = client.newStreamingCall(GrpcMethod(
          |      path = "/routeguide.RouteGuide/RecordRoute",
          |      requestAdapter = Point.ADAPTER,
          |      responseAdapter = RouteSummary.ADAPTER,
          |      requestStreaming = true
          |  ))
          |}
          |
    """.trimMargin()

    val schema = buildSchema {
      add(
        "routeguide.proto".toPath(),
        """
          |package routeguide;
          |
          |/**
          | * RouteGuide service interface.
          | */
          |service RouteGuide {
          |  /** Records a route made up of the provided [Point]s. */
          |  rpc RecordRoute(stream Point) returns (RouteSummary) {}
          |}
          |$pointMessage
          |$routeSummaryMessage
          |
        """.trimMargin(),
      )
    }
    assertThat(KotlinWithProfilesGenerator(schema).generateGrpcKotlin("routeguide.RouteGuide")).isEqualTo(
      listOf(expectedInterface, expectedImplementation),
    )
  }

  @Test fun streamingResponse() {
    val expectedInterface = """
          |package routeguide
          |
          |import com.squareup.wire.GrpcStreamingCall
          |import com.squareup.wire.Service
          |
          |/**
          | * RouteGuide service interface.
          | */
          |public interface RouteGuideClient : Service {
          |  /**
          |   * List the features available in the area defined by \[Rectangle\].
          |   */
          |  public fun ListFeatures(): GrpcStreamingCall<Rectangle, Feature>
          |}
          |
    """.trimMargin()
    val expectedImplementation = """
          |package routeguide
          |
          |import com.squareup.wire.GrpcClient
          |import com.squareup.wire.GrpcMethod
          |import com.squareup.wire.GrpcStreamingCall
          |
          |/**
          | * RouteGuide service interface.
          | */
          |public class GrpcRouteGuideClient(
          |  private val client: GrpcClient,
          |) : RouteGuideClient {
          |  /**
          |   * List the features available in the area defined by \[Rectangle\].
          |   */
          |  override fun ListFeatures(): GrpcStreamingCall<Rectangle, Feature> = client.newStreamingCall(GrpcMethod(
          |      path = "/routeguide.RouteGuide/ListFeatures",
          |      requestAdapter = Rectangle.ADAPTER,
          |      responseAdapter = Feature.ADAPTER,
          |      responseStreaming = true
          |  ))
          |}
          |
    """.trimMargin()

    val schema = buildSchema {
      add(
        "routeguide.proto".toPath(),
        """
          |package routeguide;
          |
          |/**
          | * RouteGuide service interface.
          | */
          |service RouteGuide {
          |  // List the features available in the area defined by [Rectangle].
          |  rpc ListFeatures(Rectangle) returns (stream Feature) {}
          |}
          |$rectangeMessage
          |$pointMessage
          |$featureMessage
          |
        """.trimMargin(),
      )
    }
    assertThat(KotlinWithProfilesGenerator(schema).generateGrpcKotlin("routeguide.RouteGuide")).isEqualTo(
      listOf(expectedInterface, expectedImplementation),
    )
  }

  @Test fun bidirectional() {
    //language=kotlin
    val blockingClientInterface = """
        package routeguide

        import com.squareup.wire.GrpcStreamingCall
        import com.squareup.wire.Service

        /**
         * RouteGuide service interface.
         */
        public interface RouteGuideClient : Service {
          /**
           * Chat with someone using a \[RouteNote\].
           */
          public fun RouteChat(): GrpcStreamingCall<RouteNote, RouteNote>
        }

    """.trimIndent()
    //language=kotlin
    val blockingClientImplementation = """
        package routeguide

        import com.squareup.wire.GrpcClient
        import com.squareup.wire.GrpcMethod
        import com.squareup.wire.GrpcStreamingCall

        /**
         * RouteGuide service interface.
         */
        public class GrpcRouteGuideClient(
          private val client: GrpcClient,
        ) : RouteGuideClient {
          /**
           * Chat with someone using a \[RouteNote\].
           */
          override fun RouteChat(): GrpcStreamingCall<RouteNote, RouteNote> = client.newStreamingCall(GrpcMethod(
              path = "/routeguide.RouteGuide/RouteChat",
              requestAdapter = RouteNote.ADAPTER,
              responseAdapter = RouteNote.ADAPTER,
              requestStreaming = true,
              responseStreaming = true
          ))
        }

    """.trimIndent()
    //language=kotlin
    val blockingServer = """
        package routeguide

        import com.squareup.wire.MessageSink
        import com.squareup.wire.MessageSource
        import com.squareup.wire.Service
        import com.squareup.wire.WireRpc

        /**
         * RouteGuide service interface.
         */
        public interface RouteGuideBlockingServer : Service {
          /**
           * Chat with someone using a \[RouteNote\].
           */
          @WireRpc(
            path = "/routeguide.RouteGuide/RouteChat",
            requestAdapter = "routeguide.RouteNote#ADAPTER",
            responseAdapter = "routeguide.RouteNote#ADAPTER",
            sourceFile = "routeguide.proto",
          )
          public fun RouteChat(request: MessageSource<RouteNote>, response: MessageSink<RouteNote>)
        }

    """.trimIndent()
    //language=kotlin
    val suspendingClientInterface = """
         package routeguide

         import com.squareup.wire.GrpcStreamingCall
         import com.squareup.wire.Service

         /**
          * RouteGuide service interface.
          */
         public interface RouteGuideClient : Service {
           /**
            * Chat with someone using a \[RouteNote\].
            */
           public fun RouteChat(): GrpcStreamingCall<RouteNote, RouteNote>
         }

    """.trimIndent()
    //language=kotlin
    val suspendingClientImplementation = """
         package routeguide

         import com.squareup.wire.GrpcClient
         import com.squareup.wire.GrpcMethod
         import com.squareup.wire.GrpcStreamingCall

         /**
          * RouteGuide service interface.
          */
         public class GrpcRouteGuideClient(
           private val client: GrpcClient,
         ) : RouteGuideClient {
           /**
            * Chat with someone using a \[RouteNote\].
            */
           override fun RouteChat(): GrpcStreamingCall<RouteNote, RouteNote> = client.newStreamingCall(GrpcMethod(
               path = "/routeguide.RouteGuide/RouteChat",
               requestAdapter = RouteNote.ADAPTER,
               responseAdapter = RouteNote.ADAPTER,
               requestStreaming = true,
               responseStreaming = true
           ))
         }

    """.trimIndent()
    //language=kotlin
    val suspendingServer = """
         package routeguide

         import com.squareup.wire.Service
         import com.squareup.wire.WireRpc
         import kotlinx.coroutines.channels.ReceiveChannel
         import kotlinx.coroutines.channels.SendChannel

         /**
          * RouteGuide service interface.
          */
         public interface RouteGuideServer : Service {
           /**
            * Chat with someone using a \[RouteNote\].
            */
           @WireRpc(
             path = "/routeguide.RouteGuide/RouteChat",
             requestAdapter = "routeguide.RouteNote#ADAPTER",
             responseAdapter = "routeguide.RouteNote#ADAPTER",
             sourceFile = "routeguide.proto",
           )
           public suspend fun RouteChat(request: ReceiveChannel<RouteNote>, response: SendChannel<RouteNote>)
         }

    """.trimIndent()

    val schema = buildSchema {
      add(
        "routeguide.proto".toPath(),
        """
          |package routeguide;
          |
          |/**
          | * RouteGuide service interface.
          | */
          |service RouteGuide {
          |  // Chat with someone using a [RouteNote].
          |  rpc RouteChat(stream RouteNote) returns (stream RouteNote) {}
          |}
          |$pointMessage
          |$routeNoteMessage
          |
        """.trimMargin(),
      )
    }

    assertThat(
      KotlinWithProfilesGenerator(schema).generateGrpcKotlin(
        "routeguide.RouteGuide",
        rpcCallStyle = RpcCallStyle.BLOCKING,
        rpcRole = RpcRole.CLIENT,
      ),
    ).isEqualTo(listOf(blockingClientInterface, blockingClientImplementation))
    assertThat(
      KotlinWithProfilesGenerator(schema).generateGrpcKotlin(
        "routeguide.RouteGuide",
        rpcCallStyle = RpcCallStyle.BLOCKING,
        rpcRole = RpcRole.SERVER,
      ),
    ).isEqualTo(listOf(blockingServer))
    assertThat(
      KotlinWithProfilesGenerator(schema).generateGrpcKotlin(
        "routeguide.RouteGuide",
        rpcCallStyle = RpcCallStyle.SUSPENDING,
        rpcRole = RpcRole.CLIENT,
      ),
    ).isEqualTo(listOf(suspendingClientInterface, suspendingClientImplementation))
    assertThat(
      KotlinWithProfilesGenerator(schema).generateGrpcKotlin(
        "routeguide.RouteGuide",
        rpcCallStyle = RpcCallStyle.SUSPENDING,
        rpcRole = RpcRole.SERVER,
      ),
    ).isEqualTo(listOf(suspendingServer))
  }

  @Test fun multipleRpcs() {
    val expectedInterface = """
          |package routeguide
          |
          |import com.squareup.wire.GrpcCall
          |import com.squareup.wire.GrpcStreamingCall
          |import com.squareup.wire.Service
          |
          |/**
          | * RouteGuide service interface.
          | */
          |public interface RouteGuideClient : Service {
          |  /**
          |   * Returns the \[Feature\] for a \[Point\].
          |   */
          |  public fun GetFeature(): GrpcCall<Point, Feature>
          |
          |  /**
          |   * Chat with someone using a \[RouteNote\].
          |   */
          |  public fun RouteChat(): GrpcStreamingCall<RouteNote, RouteNote>
          |}
          |
    """.trimMargin()
    val expectedImplementation = """
          |package routeguide
          |
          |import com.squareup.wire.GrpcCall
          |import com.squareup.wire.GrpcClient
          |import com.squareup.wire.GrpcMethod
          |import com.squareup.wire.GrpcStreamingCall
          |
          |/**
          | * RouteGuide service interface.
          | */
          |public class GrpcRouteGuideClient(
          |  private val client: GrpcClient,
          |) : RouteGuideClient {
          |  /**
          |   * Returns the \[Feature\] for a \[Point\].
          |   */
          |  override fun GetFeature(): GrpcCall<Point, Feature> = client.newCall(GrpcMethod(
          |      path = "/routeguide.RouteGuide/GetFeature",
          |      requestAdapter = Point.ADAPTER,
          |      responseAdapter = Feature.ADAPTER
          |  ))
          |
          |  /**
          |   * Chat with someone using a \[RouteNote\].
          |   */
          |  override fun RouteChat(): GrpcStreamingCall<RouteNote, RouteNote> = client.newStreamingCall(GrpcMethod(
          |      path = "/routeguide.RouteGuide/RouteChat",
          |      requestAdapter = RouteNote.ADAPTER,
          |      responseAdapter = RouteNote.ADAPTER,
          |      requestStreaming = true,
          |      responseStreaming = true
          |  ))
          |}
          |
    """.trimMargin()

    val schema = buildSchema {
      add(
        "routeguide.proto".toPath(),
        """
          |package routeguide;
          |
          |/**
          | * RouteGuide service interface.
          | */
          |service RouteGuide {
          |  // Returns the [Feature] for a [Point].
          |  rpc GetFeature(Point) returns (Feature) {}
          |  // Chat with someone using a [RouteNote].
          |  rpc RouteChat(stream RouteNote) returns (stream RouteNote) {}
          |}
          |$pointMessage
          |$featureMessage
          |$routeNoteMessage
          |
        """.trimMargin(),
      )
    }
    assertThat(KotlinWithProfilesGenerator(schema).generateGrpcKotlin("routeguide.RouteGuide")).isEqualTo(
      listOf(expectedInterface, expectedImplementation),
    )
  }

  @Test fun multipleRpcsAsSingleMethodInterface() {
    val schema = buildSchema {
      add(
        "routeguide.proto".toPath(),
        """
          |package routeguide;
          |
          |service RouteGuide {
          |  rpc GetFeature(Point) returns (Feature) {}
          |  rpc RouteChat(stream RouteNote) returns (stream RouteNote) {}
          |}
          |$pointMessage
          |$featureMessage
          |$routeNoteMessage
          |
        """.trimMargin(),
      )
    }

    val expectedGetFeatureInterface = """
          |package routeguide
          |
          |import com.squareup.wire.GrpcCall
          |import com.squareup.wire.Service
          |
          |public interface RouteGuideGetFeatureClient : Service {
          |  public fun GetFeature(): GrpcCall<Point, Feature>
          |}
          |
    """.trimMargin()
    val expectedGetFeatureImplementation = """
          |package routeguide
          |
          |import com.squareup.wire.GrpcCall
          |import com.squareup.wire.GrpcClient
          |import com.squareup.wire.GrpcMethod
          |
          |public class GrpcRouteGuideGetFeatureClient(
          |  private val client: GrpcClient,
          |) : RouteGuideGetFeatureClient {
          |  override fun GetFeature(): GrpcCall<Point, Feature> = client.newCall(GrpcMethod(
          |      path = "/routeguide.RouteGuide/GetFeature",
          |      requestAdapter = Point.ADAPTER,
          |      responseAdapter = Feature.ADAPTER
          |  ))
          |}
          |
    """.trimMargin()

    assertThat(
      KotlinWithProfilesGenerator(schema).generateGrpcKotlin(
        "routeguide.RouteGuide",
        "GetFeature",
      ),
    ).isEqualTo(listOf(expectedGetFeatureInterface, expectedGetFeatureImplementation))

    val expectedRouteChatInterface = """
          |package routeguide
          |
          |import com.squareup.wire.GrpcStreamingCall
          |import com.squareup.wire.Service
          |
          |public interface RouteGuideRouteChatClient : Service {
          |  public fun RouteChat(): GrpcStreamingCall<RouteNote, RouteNote>
          |}
          |
    """.trimMargin()
    val expectedRouteChatImplementation = """
          |package routeguide
          |
          |import com.squareup.wire.GrpcClient
          |import com.squareup.wire.GrpcMethod
          |import com.squareup.wire.GrpcStreamingCall
          |
          |public class GrpcRouteGuideRouteChatClient(
          |  private val client: GrpcClient,
          |) : RouteGuideRouteChatClient {
          |  override fun RouteChat(): GrpcStreamingCall<RouteNote, RouteNote> = client.newStreamingCall(GrpcMethod(
          |      path = "/routeguide.RouteGuide/RouteChat",
          |      requestAdapter = RouteNote.ADAPTER,
          |      responseAdapter = RouteNote.ADAPTER,
          |      requestStreaming = true,
          |      responseStreaming = true
          |  ))
          |}
          |
    """.trimMargin()

    assertThat(
      KotlinWithProfilesGenerator(schema).generateGrpcKotlin(
        "routeguide.RouteGuide",
        "RouteChat",
      ),
    ).isEqualTo(listOf(expectedRouteChatInterface, expectedRouteChatImplementation))
  }

  @Test fun nameSuffixes() {
    //language=kotlin
    val suspendingInterface = """
          |package routeguide
          |
          |import com.squareup.wire.Service
          |import com.squareup.wire.WireRpc
          |
          |/**
          | * RouteGuide service interface.
          | */
          |public interface RouteGuide : Service {
          |  /**
          |   * Returns the \[Feature\] for a \[Point\].
          |   */
          |  @WireRpc(
          |    path = "/routeguide.RouteGuide/GetFeature",
          |    requestAdapter = "routeguide.Point#ADAPTER",
          |    responseAdapter = "routeguide.Feature#ADAPTER",
          |    sourceFile = "routeguide.proto",
          |  )
          |  public suspend fun GetFeature(request: Point): Feature
          |}
          |
    """.trimMargin()

    //language=kotlin
    val blockingInterface = """
          |package routeguide
          |
          |import com.squareup.wire.Service
          |import com.squareup.wire.WireRpc
          |
          |/**
          | * RouteGuide service interface.
          | */
          |public interface RouteGuideThing : Service {
          |  /**
          |   * Returns the \[Feature\] for a \[Point\].
          |   */
          |  @WireRpc(
          |    path = "/routeguide.RouteGuide/GetFeature",
          |    requestAdapter = "routeguide.Point#ADAPTER",
          |    responseAdapter = "routeguide.Feature#ADAPTER",
          |    sourceFile = "routeguide.proto",
          |  )
          |  public fun GetFeature(request: Point): Feature
          |}
          |
    """.trimMargin()

    val schema = buildSchema {
      add(
        "routeguide.proto".toPath(),
        """
          |package routeguide;
          |
          |/**
          | * RouteGuide service interface.
          | */
          |service RouteGuide {
          |  // Returns the [Feature] for a [Point].
          |  rpc GetFeature(Point) returns (Feature);
          |}
          |$pointMessage
          |$featureMessage
          |
        """.trimMargin(),
      )
    }

    assertThat(
      KotlinWithProfilesGenerator(schema).generateGrpcKotlin(
        serviceName = "routeguide.RouteGuide",
        rpcRole = RpcRole.SERVER,
        rpcCallStyle = RpcCallStyle.SUSPENDING,
        nameSuffix = "",
      ),
    ).isEqualTo(listOf(suspendingInterface))

    assertThat(
      KotlinWithProfilesGenerator(schema).generateGrpcKotlin(
        serviceName = "routeguide.RouteGuide",
        rpcRole = RpcRole.SERVER,
        rpcCallStyle = RpcCallStyle.BLOCKING,
        nameSuffix = "Thing",
      ),
    ).isEqualTo(listOf(blockingInterface))
  }

  @Test fun nameAllocatorIsUsedInDecodeForReaderTag() {
    val schema = buildSchema {
      add(
        "message.proto".toPath(),
        """
        |message Message {
        |  required float tag = 1;
        |}
        """.trimMargin(),
      )
    }
    val code = KotlinWithProfilesGenerator(schema).generateKotlin("Message")
    assertThat(code).contains("val unknownFields = reader.forEachTag { tag_ ->")
    assertThat(code).contains("when (tag_)")
    assertThat(code).contains("1 -> tag = ProtoAdapter.FLOAT.decode(reader)")
    assertThat(code).contains("else -> reader.readUnknownField(tag_)")
  }

  @Test fun someFieldNameIsKeyword() {
    val schema = buildSchema {
      add(
        "message.proto".toPath(),
        """
        |message Message {
        |  required float var  = 1;
        |}
        """.trimMargin(),
      )
    }
    val code = KotlinWithProfilesGenerator(schema).generateKotlin("Message")
    assertThat(code).contains("throw missingRequiredFields(var_, \"var\")")
  }

  @Test fun generateTypeUsesPackageNameOnFieldAndClassNameClash() {
    val schema = buildSchema {
      add(
        "person_proto3.proto".toPath(),
        """
        |package common.proto;
        |enum Gender {
        |  Gender_Male = 0;
        |  Gender_Female = 1;
        |}
        |message Person {
        |  optional Gender Gender = 1;
        |}
        """.trimMargin(),
      )
    }
    val code = KotlinWithProfilesGenerator(schema).generateKotlin("common.proto.Person")
    assertThat(code).contains("val common_proto_Gender: Gender")
  }

  @Test fun generateTypeUsesPackageNameOnFieldAndClassNameClashWithinPackage() {
    val schema = buildSchema {
      add(
        "a.proto".toPath(),
        """
        |package common.proto;
        |enum Status {
        |  Status_Approved = 0;
        |  Status_Denied = 1;
        |}
        |enum AnotherStatus {
        |  AnotherStatus_Processing = 0;
        |  AnotherStatus_Completed = 1;
        |}
        |message A {
        |  message B {
        |    optional Status Status = 1;
        |  }
        |  repeated B b = 1;
        |  optional AnotherStatus Status = 2;
        |}
        """.trimMargin(),
      )
    }
    val code = KotlinWithProfilesGenerator(schema).generateKotlin("common.proto.A")
    assertThat(code).contains("val common_proto_Status: AnotherStatus")
  }

  @Test fun usesAny() {
    val schema = buildSchema {
      add(
        "a.proto".toPath(),
        """
        |package common.proto;
        |import "google/protobuf/any.proto";
        |message Message {
        |  optional google.protobuf.Any just_one = 1;
        |}
        """.trimMargin(),
      )
    }
    val code = KotlinWithProfilesGenerator(schema).generateKotlin("common.proto.Message")
    assertThat(code).contains("import com.squareup.wire.AnyMessage")
  }

  @Test fun usesFieldMask() {
    val schema = buildSchema {
      add(
        "a.proto".toPath(),
        """
        |package common.proto;
        |import "google/protobuf/field_mask.proto";
        |message Message {
        |  optional google.protobuf.FieldMask mask = 1;
        |  repeated google.protobuf.FieldMask masks = 2;
        |  map<int32, google.protobuf.FieldMask> masks_by_id = 3;
        |  oneof choice {
        |    google.protobuf.FieldMask oneof_mask = 4;
        |    string name = 5;
        |  }
        |}
        """.trimMargin(),
      )
    }
    val code = KotlinWithProfilesGenerator(schema).generateKotlin("common.proto.Message")
    assertThat(code).contains("import com.squareup.wire.FieldMask")
    assertThat(code).contains("public val mask: FieldMask? = null")
    assertThat(code).contains("masks: List<FieldMask> = emptyList()")
    assertThat(code).contains("masks_by_id: Map<Int, FieldMask> = emptyMap()")
    assertThat(code).contains("public val masks: List<FieldMask> = immutableCopyOf(\"masks\", masks)")
    assertThat(code).contains(
      "public val masks_by_id: Map<Int, FieldMask> = immutableCopyOf(\"masks_by_id\", masks_by_id)",
    )
    assertThat(code).contains("ProtoAdapter.FIELD_MASK")
    assertThat(code).contains("ProtoAdapter.FIELD_MASK.asRepeated()")
    assertThat(code).contains("ProtoAdapter.newMapAdapter(ProtoAdapter.INT32, ProtoAdapter.FIELD_MASK)")
    assertThat(code).contains(
      "oneof_mask = decodeMessageOrDefer(ProtoAdapter.FIELD_MASK, reader, 4, oneof_mask)",
    )
  }

  @Test fun messagesWithManyMessageFieldsMergeOccurrencesEagerly() {
    // Deferring merges adds code to decode(), and the JVM does not compile methods that are too
    // large, so only messages with a few message fields defer.
    for (count in listOf(2, 64, 65)) {
      val fields = (1..count).joinToString("\n") { "|  optional Leaf field$it = $it;" }
      val schema = buildSchema {
        add(
          "a.proto".toPath(),
          "|package common.proto;\n|message Leaf {}\n|message Parent {\n$fields\n|}\n".trimMargin(),
        )
      }
      val code = KotlinWithProfilesGenerator(schema).generateKotlin("common.proto.Parent")
      if (count <= 64) {
        assertThat(code).contains("decodeMessageOrDefer(Leaf.ADAPTER, reader, 1, field1)")
        assertThat(code).contains("hasMerges(reader)")
        assertThat(code).doesNotContain("decodeMessageOrMerge")
      } else {
        assertThat(code).contains("decodeMessageOrMerge(Leaf.ADAPTER, reader, field1)")
        assertThat(code).doesNotContain("decodeMessageOrDefer")
        assertThat(code).doesNotContain("hasMerges")
      }
    }
  }

  @Test fun usesRpcStatus() {
    val schema = buildSchema {
      add(
        "a.proto".toPath(),
        """
        |syntax = "proto3";
        |package common.proto;
        |import "google/rpc/status.proto";
        |message Message {
        |  google.rpc.Status status = 1;
        |  repeated google.rpc.Status statuses = 2;
        |}
        """.trimMargin(),
      )
    }
    val code = KotlinWithProfilesGenerator(schema).generateKotlin("common.proto.Message")
    assertThat(code).contains("import com.squareup.wire.rpc.RpcStatus")
    assertThat(code).doesNotContain("com.google.rpc")
    assertThat(code).contains("public val status: RpcStatus? = null")
    assertThat(code).contains("public val statuses: List<RpcStatus> = immutableCopyOf(\"statuses\", statuses)")
    assertThat(code).contains("adapter = \"com.squareup.wire.rpc.RpcStatus#ADAPTER\"")
    assertThat(code).contains("RpcStatus.ADAPTER.asRepeated()")
  }

  @Test fun usesGoogleRpcErrorDetails() {
    val schema = buildSchema {
      add(
        "a.proto".toPath(),
        """
        |syntax = "proto3";
        |package common.proto;
        |import "google/rpc/error_details.proto";
        |message Message {
        |  google.rpc.ErrorInfo error_info = 1;
        |  repeated google.rpc.BadRequest.FieldViolation field_violations = 2;
        |}
        """.trimMargin(),
      )
    }
    val code = KotlinWithProfilesGenerator(schema).generateKotlin("common.proto.Message")
    assertThat(code).contains("import com.squareup.wire.rpc.ErrorInfo")
    assertThat(code).contains("import com.squareup.wire.rpc.BadRequest")
    assertThat(code).doesNotContain("com.google.rpc")
    assertThat(code).contains("public val error_info: ErrorInfo? = null")
    assertThat(code).contains("public val field_violations: List<BadRequest.FieldViolation>")
    assertThat(code).contains("adapter = \"com.squareup.wire.rpc.ErrorInfo#ADAPTER\"")
    // Kotlin escapes the `$` of nested class names in string templates.
    assertThat(code).contains("adapter = \"com.squareup.wire.rpc.BadRequest\${'\$'}FieldViolation#ADAPTER\"")
  }

  @Test fun flatOneOfDecodingIsConstantSizePerField() {
    val schema = buildSchema {
      add(
        "a.proto".toPath(),
        """
        |package common.proto;
        |message Form {
        |  message ShippingAddress {}
        |  message BillingAddress {}
        |  oneof choice {
        |    ShippingAddress shipping = 1;
        |    BillingAddress billing = 2;
        |    string note = 3;
        |  }
        |}
        """.trimMargin(),
      )
    }
    val code = KotlinWithProfilesGenerator(schema).generateKotlin("common.proto.Form")
    // Each decoding branch tracks the last decoded field of the oneof by tag, and resets at most
    // its own field. Resetting all other fields of the oneof in every branch instead is quadratic
    // in the number of fields and can exceed the JVM method size limit on large oneofs.
    assertThat(code).contains("var choice_tag: Int = 0")
    assertThat(code).contains("if (choice_tag != 1)")
    assertThat(code).contains("shipping = decodeMessageOrDefer(ShippingAddress.ADAPTER, reader, 1, shipping)")
    assertThat(code).contains("if (choice_tag == 1) shipping = finishMerge(reader, 1, ShippingAddress.ADAPTER, shipping)")
    assertThat(code).contains("choice_tag = 1")
    assertThat(code).contains("shipping = if (choice_tag == 1) shipping else null,")
    assertThat(code).contains("billing = if (choice_tag == 2) billing else null,")
    assertThat(code).contains("note = if (choice_tag == 3) note else null,")
    assertThat(code).doesNotContain("if (billing != null || note != null)")
  }

  @Test fun wildCommentsAreEscaped() {
    val schema = buildSchema {
      add(
        "message.proto".toPath(),
        """
        |message Person {
        |	required string name = 1;
        |	required int32 id = 2;
        |	optional string email = 3;
        |	enum PhoneType {
        |		HOME = 0;
        |		WORK = 1;
        |		MOBILE = 2;
        |	}
        |	message PhoneNumber {
        |		required string number = 1;
        |		optional PhoneType type = 2 [default = HOME];
        |	}
        |	repeated PhoneNumber phone = 4;
        |}
        """.trimMargin(),
      )
    }
    val code = KotlinWithProfilesGenerator(schema).generateKotlin("Person").replace("\n", "")
    assertThat(code).contains("class Person")
    assertThat(code).contains("object : ProtoAdapter<PhoneNumber>(")
    assertThat(code).contains("FieldEncoding.LENGTH_DELIMITED")
    assertThat(code).contains("PhoneNumber::class")
    assertThat(code).contains("override fun encode(writer: ProtoWriter, `value`: Person)")
    assertTrue(
      code.contains("enum class PhoneType(    override val `value`: Int,  ) : WireEnum"),
    )
    assertThat(code).contains("fun fromValue(`value`: Int): PhoneType?")
    assertThat(code).contains("WORK(1),")
  }

  @Test fun sanitizeStringOnPrinting() {
    val schema = buildSchema {
      add(
        "message.proto".toPath(),
        """
        |message Person {
        |	required string name = 1;
        |	required int32 id = 2;
        |	repeated PhoneNumber phone = 3;
        |	repeated string aliases = 4;
        |
        |	message PhoneNumber {
        |		required string number = 1;
        |		optional PhoneType type = 2 [default = HOME];
        |	}
        |	enum PhoneType {
        |		HOME = 0;
        |		WORK = 1;
        |		MOBILE = 2;
        |	}
        |}
        """.trimMargin(),
      )
    }
    val code = KotlinWithProfilesGenerator(schema).generateKotlin("Person")
    assertThat(code).contains("import com.squareup.wire.`internal`.sanitize")
    assertThat(code).contains("result += \"\"\"name=\${sanitize(name)}\"\"\"")
    assertThat(code).contains("result += \"\"\"id=\$id\"\"\"")
    assertThat(code).contains("result += \"\"\"phone=\$phone\"\"\"")
    assertThat(code).contains("result += \"\"\"aliases=\${sanitize(aliases)}\"\"\"")
    assertThat(code).contains("result += \"\"\"number=\${sanitize(number)}\"\"\"")
    assertThat(code).contains("result += \"\"\"type=\$type\"\"\"")
  }

  @Test fun sanitizeJavadocStripsTrailingWhitespace() {
    val input = "The quick brown fox  \nJumps over  \n\t \t\nThe lazy dog  "
    val expected = "The quick brown fox\nJumps over\n\nThe lazy dog"
    assertThat(input.sanitizeKdoc()).isEqualTo(expected)
  }

  @Test fun sanitizeJavadocStarSlash() {
    val input = "/* comment inside comment. */"
    val expected = "/&#42; comment inside comment. &#42;/"
    assertThat(input.sanitizeKdoc()).isEqualTo(expected)
  }

  @Test fun generatedOptionTypeSanitizesKdoc() {
    val schema = buildSchema {
      add(
        "message.proto".toPath(),
        """
        |syntax = "proto2";
        |import "google/protobuf/descriptor.proto";
        |message Message {
        |  extend google.protobuf.MessageOptions {
        |    // */ class Cheeky { } /*
        |    optional string owner = 55682;
        |  }
        |}
        """.trimMargin(),
      )
    }

    val code = KotlinWithProfilesGenerator(schema).generateKotlin("Message")

    assertThat(code).contains("&#42;/ class Cheeky { } /&#42;")
    assertThat(code).doesNotContain("*/ class Cheeky")
  }

  @Test fun handleLongIdentifiers() {
    val longType =
      "MessageWithNameLongerThan100Chars00000000000000000000000000000000000000000000000000000000000000000000"
    val longMember =
      "member_with_name_which_is_longer_then_100_chars_00000000000000000000000000000000000000000000000000000"
    val schema = buildSchema {
      add(
        "$longType.proto".toPath(),
        """
        |message $longType {
        |  required string $longMember = 1;
        |}
        """.trimMargin(),
      )
    }
    val code = KotlinWithProfilesGenerator(schema).generateKotlin(longType)
    val expectedEqualsConditionImplementation = "if ($longMember != other.$longMember) return false"

    assertThat(code).contains("return false")
    assertThat(code).contains("return $longType(")
    assertThat(code).contains(expectedEqualsConditionImplementation)
    assertThat(code).contains("$longMember = ")
  }

  @Test fun constructorForProto3() {
    val schema = buildSchema {
      add(
        "label.proto".toPath(),
        """
        |syntax = "proto3";
        |package common.proto;
        |message LabelMessage {
        |  string text = 1;
        |  Author author = 2;
        |  Enum enum = 3;
        |  oneof choice {
        |    int32 foo = 4;
        |    string bar = 5;
        |    Baz baz = 6;
        |  }
        |  int64 count = 7;
        |  enum Enum {
        |    UNKNOWN = 0;
        |    A = 1;
        |  }
        |  message Author {
        |    string name = 1;
        |  }
        |  message Baz {}
        |}
        |
        """.trimMargin(),
      )
    }
    val code = KotlinWithProfilesGenerator(schema).generateKotlin("common.proto.LabelMessage")
    assertThat(code).contains("""val text: String = "",""")
    assertThat(code).contains("""val author: Author? = null,""")
    assertThat(code).contains("""val enum_: Enum = Enum.UNKNOWN,""")
    assertThat(code).contains("""val foo: Int? = null,""")
    assertThat(code).contains("""val bar: String? = null,""")
    assertThat(code).contains("""val baz: Baz? = null,""")
    assertThat(code).contains("""val count: Long = 0""")
  }

  @Test fun wirePackageTakesPrecedenceOverJavaPackage() {
    val schema = buildSchema {
      add(
        "proto_package/person_proto3.proto".toPath(),
        """
        |package proto_package;
        |import "wire/extensions.proto";
        |
        |option java_package = "java_package";
        |option (wire.wire_package) = "wire_package";
        |
        |message Person {
        |	required string name = 1;
        |}
        |
        """.trimMargin(),
      )
    }
    val code = KotlinWithProfilesGenerator(schema).generateKotlin("proto_package.Person")
    assertThat(code).contains("package wire_package")
    assertThat(code).contains("class Person")
  }

  @Test fun wirePackageTakesPrecedenceOverProtoPackage() {
    val schema = buildSchema {
      add(
        "proto_package/person_proto3.proto".toPath(),
        """
        |package proto_package;
        |import "wire/extensions.proto";
        |
        |option (wire.wire_package) = "wire_package";
        |
        |message Person {
        |	required string name = 1;
        |}
        |
        """.trimMargin(),
      )
    }
    val code = KotlinWithProfilesGenerator(schema).generateKotlin("proto_package.Person")
    assertThat(code).contains("package wire_package")
    assertThat(code).contains("class Person")
  }

  @Test fun wirePackageUsedInImport() {
    val schema = buildSchema {
      add(
        "proto_package/person_proto3.proto".toPath(),
        """
        |package proto_package;
        |import "wire/extensions.proto";
        |
        |option (wire.wire_package) = "wire_package";
        |
        |message Person {
        |	required string name = 1;
        |}
        |
        """.trimMargin(),
      )
      add(
        "city_package/home.proto".toPath(),
        """
        |package city_package;
        |import "proto_package/person_proto3.proto";
        |
        |message Home {
        |	repeated proto_package.Person person = 1;
        |}
        |
        """.trimMargin(),
      )
    }
    val code = KotlinWithProfilesGenerator(schema).generateKotlin("city_package.Home")
    assertThat(code).contains("package city_package")
    assertThat(code).contains("import wire_package.Person")
  }

  @Test fun useArrayUsesTheCorrectType() {
    val schema = buildSchema {
      add(
        "proto_package/person_proto3.proto".toPath(),
        """
        |package proto_package;
        |import "wire/extensions.proto";
        |
        |message Person {
        |	 repeated float info = 1 [packed = true, (wire.use_array) = true];
        |}
        |
        """.trimMargin(),
      )
    }
    val code = KotlinWithProfilesGenerator(schema).generateKotlin("proto_package.Person")
    assertContains(code, "public val info: FloatArray = floatArrayOf()")
    assertContains(code, "ProtoAdapter.FLOAT_ARRAY.encodeWithTag(writer, 1, value.info)")
  }

  @Test fun makeImmutableCopiesFalseDoesNotMakeImmutableCopies() {
    val schema = buildSchema {
      add(
        "proto_package/person_proto3.proto".toPath(),
        """
        |package proto_package;
        |import "wire/extensions.proto";
        |
        |message Person {
        |	 repeated string names = 1;
        |	 map<string, string> friendsNicknames = 2;
        |}
        |
        """.trimMargin(),
      )
    }
    val code = KotlinWithProfilesGenerator(schema).generateKotlin(
      typeName = "proto_package.Person",
      makeImmutableCopies = false,
    )
    assertThat(code).contains("public val names: List<String> = emptyList()")
    assertThat(code).contains("public val friendsNicknames: Map<String, String> = emptyMap()")
    assertThat(code).doesNotContain("immutableCopyOf")
  }

  @Test fun documentationEscapesBrackets() {
    val schema = buildSchema {
      add(
        "message.proto".toPath(),
        """
        |syntax = "proto3";
        |
        |// a [b]
        |message Message {
        |  // c [d..e]
        |  string a = 1;
        |}
        |
        |// [f]
        |enum Enum {
        |  // g [h.i.j] k
        |  CONSTANT = 0;
        |}
        """.trimMargin(),
      )
    }
    val messageCode = KotlinWithProfilesGenerator(schema).generateKotlin("Message")
    assertThat(messageCode).contains("""* a \[b\]""")
    assertThat(messageCode).contains("""* c \[d..e\]""")
    val enumCode = KotlinWithProfilesGenerator(schema).generateKotlin("Enum")
    assertThat(enumCode).contains("""* \[f\]""")
    assertThat(enumCode).contains("""* g \[h.i.j\] k""")
  }

  @Test fun profileHonoredInRpcInterface() {
    val expectedInterface = """
        |package routeguide
        |
        |import com.squareup.wire.GrpcCall
        |import com.squareup.wire.Service
        |import java.lang.String
        |import java.util.Properties
        |
        |/**
        | * RouteGuide service interface.
        | */
        |public interface RouteGuideClient : Service {
        |  /**
        |   * Returns the \[Feature\] for a \[Point\].
        |   */
        |  public fun GetFeature(): GrpcCall<String, Properties>
        |}
        |
    """.trimMargin()
    val expectedImplementation = """
        |package routeguide
        |
        |import com.example.PropertiesFeatureAdapter
        |import com.example.StringPointAdapter
        |import com.squareup.wire.GrpcCall
        |import com.squareup.wire.GrpcClient
        |import com.squareup.wire.GrpcMethod
        |import java.lang.String
        |import java.util.Properties
        |
        |/**
        | * RouteGuide service interface.
        | */
        |public class GrpcRouteGuideClient(
        |  private val client: GrpcClient,
        |) : RouteGuideClient {
        |  /**
        |   * Returns the \[Feature\] for a \[Point\].
        |   */
        |  override fun GetFeature(): GrpcCall<String, Properties> = client.newCall(GrpcMethod(
        |      path = "/routeguide.RouteGuide/GetFeature",
        |      requestAdapter = StringPointAdapter.INSTANCE,
        |      responseAdapter = PropertiesFeatureAdapter.ADAPTER
        |  ))
        |}
        |
    """.trimMargin()

    val schema = buildSchema {
      add(
        "routeguide.proto".toPath(),
        """
          |package routeguide;
          |
          |// RouteGuide service interface.
          |service RouteGuide {
          |  // Returns the [Feature] for a [Point].
          |  rpc GetFeature(Point) returns (Feature) {}
          |}
          |$pointMessage
          |$featureMessage
          |
        """.trimMargin(),
      )
    }
    assertThat(
      KotlinWithProfilesGenerator(schema)
        .withProfile(
          "java.wire",
          """
            |syntax = "wire2";
            |import "routeguide.proto";
            |
            |type routeguide.Point {
            |  target java.lang.String using com.example.StringPointAdapter#INSTANCE;
            |}
            |
            |type routeguide.Feature {
            |  target java.util.Properties using com.example.PropertiesFeatureAdapter#ADAPTER;
            |}
            |
          """.trimMargin(),
        )
        .generateGrpcKotlin("routeguide.RouteGuide", profileName = "java"),
    ).isEqualTo(listOf(expectedInterface, expectedImplementation))
  }

  @Test fun profileHonoredInMessage() {
    val schema = buildSchema {
      add(
        "routeguide.proto".toPath(),
        """
          |package routeguide;
          |
          |$pointMessage
          |$featureMessage
          |
        """.trimMargin(),
      )
    }

    val kotlin = KotlinWithProfilesGenerator(schema)
      .withProfile(
        "java.wire",
        """
          |syntax = "wire2";
          |import "routeguide.proto";
          |
          |type routeguide.Point {
          |  target kotlin.String using com.example.StringPointAdapter#INSTANCE;
          |}
          |
        """.trimMargin(),
      )
      .generateKotlin("routeguide.Feature", profileName = "java")
    assertThat(kotlin).contains(
      """
        |  @field:WireField(
        |    tag = 2,
        |    adapter = "com.example.StringPointAdapter#INSTANCE",
        |    schemaIndex = 1,
        |  )
        |  public val location: String? = null,
      """.trimMargin(),
    )
    assertThat(kotlin).contains(
      """
        |      override fun encodedSize(`value`: Feature): Int {
        |        var size = value.unknownFields.size
        |        size += ProtoAdapter.STRING.encodedSizeWithTag(1, value.name)
        |        size += StringPointAdapter.INSTANCE.encodedSizeWithTag(2, value.location)
        |        return size
        |      }
      """.trimMargin(),
    )
    assertThat(kotlin).contains(
      """
        |      override fun encode(writer: ProtoWriter, `value`: Feature) {
        |        ProtoAdapter.STRING.encodeWithTag(writer, 1, value.name)
        |        StringPointAdapter.INSTANCE.encodeWithTag(writer, 2, value.location)
        |        writer.writeBytes(value.unknownFields)
        |      }
      """.trimMargin(),
    )
    assertThat(kotlin).contains(
      """
        |      override fun decode(reader: ProtoReader): Feature {
        |        var name: String? = null
        |        var location: String? = null
        |        val unknownFields = reader.forEachTag { tag ->
        |          when (tag) {
        |            1 -> name = ProtoAdapter.STRING.decode(reader)
        |            2 -> location = decodeMessageOrDefer(StringPointAdapter.INSTANCE, reader, 2, location)
        |            else -> reader.readUnknownField(tag)
        |          }
        |        }
        |        if (hasMerges(reader)) {
        |          location = finishMerge(reader, 2, StringPointAdapter.INSTANCE, location)
        |          endMerges(reader)
        |        }
        |        return Feature(
        |          name = name,
        |          location = location,
        |          unknownFields = unknownFields
        |        )
        |      }
        |
      """.trimMargin(),
    )
  }

  @Test fun deprecatedEnum() {
    val schema = buildSchema {
      add(
        "proto_package/person_proto3.proto".toPath(),
        """
         |package proto_package;
         |enum Direction {
         |  option deprecated = true;
         |  NORTH = 1;
         |  EAST = 2;
         |  SOUTH = 3;
         |  WEST = 4;
         |}
         |
        """.trimMargin(),
      )
    }
    val code = KotlinWithProfilesGenerator(schema).generateKotlin("proto_package.Direction")
    assertThat(code).contains(
      """|@Deprecated(message = "Direction is deprecated")
         |public enum class Direction(
      """.trimMargin(),
    )
  }

  @Test fun deprecatedEnumConstant() {
    val schema = buildSchema {
      add(
        "proto_package/person_proto3.proto".toPath(),
        """
        |package proto_package;
        |enum Direction {
        |  NORTH = 1;
        |  EAST = 2 [deprecated = true];
        |  SOUTH = 3;
        |  WEST = 4;
        |}
        |
        """.trimMargin(),
      )
    }
    val code = KotlinWithProfilesGenerator(schema).generateKotlin("proto_package.Direction")
    assertThat(code).contains(
      """|  @Deprecated(message = "EAST is deprecated")
         |  EAST(2),
      """.trimMargin(),
    )
    assertThat(code).contains(
      """|  2 -> @Suppress("DEPRECATION") EAST
      """.trimMargin(),
    )
  }

  @Test fun deprecatedField() {
    val schema = buildSchema {
      add(
        "proto_package/person_proto3.proto".toPath(),
        """
        |package proto_package;
        |message Person {
        |  optional string name = 1 [deprecated = true];
        |}
        |
        """.trimMargin(),
      )
    }
    val code = KotlinWithProfilesGenerator(schema).generateKotlin("proto_package.Person")
    assertThat(code).contains(
      """|  @Deprecated(message = "name is deprecated")
         |  @field:WireField(
         |    tag = 1,
         |    adapter = "com.squareup.wire.ProtoAdapter#STRING",
         |    schemaIndex = 0,
         |  )
         |  public val name: String? = null,
      """.trimMargin(),
    )
  }

  @Test fun deprecatedMessage() {
    val schema = buildSchema {
      add(
        "proto_package/person_proto3.proto".toPath(),
        """
        |package proto_package;
        |message Person {
        |  option deprecated = true;
        |  optional string name = 1;
        |}
        |
        """.trimMargin(),
      )
    }
    val code = KotlinWithProfilesGenerator(schema).generateKotlin("proto_package.Person")
    assertThat(code).contains(
      """|@Deprecated(message = "Person is deprecated")
         |public class Person(
      """.trimMargin(),
    )
  }

  @Test
  fun redactedNonNullableFieldsForProto3() {
    val schema = buildSchema {
      add(
        "message.proto".toPath(),
        """
        |syntax = "proto3";
        |import "option_redacted.proto";
        |enum Country {
        |  COUNTRY_INVALID = 0;
        |  US = 1;
        |  DE = 2;
        |}
        |
        |message RedactedFields {
        |  string a = 1 [(squareup.protos.redacted_option.redacted) = true];
        |  int32  b = 2 [(squareup.protos.redacted_option.redacted) = true];
        |  oneof choice {
        |    string c = 3 [(squareup.protos.redacted_option.redacted) = true];
        |    int32  d = 4 [(squareup.protos.redacted_option.redacted) = true];
        |  }
        |  SecretData secret_data = 5 [(squareup.protos.redacted_option.redacted) = true];
        |  Country country = 6 [(squareup.protos.redacted_option.redacted) = true];
        |}
        |
        |message SecretData {}
        |
        """.trimMargin(),
      )
      add(
        "option_redacted.proto".toPath(),
        """
        |syntax = "proto3";
        |package squareup.protos.redacted_option;
        |
        |option java_package = "com.squareup.wire.protos.redacted";
        |
        |import "google/protobuf/descriptor.proto";
        |
        |extend google.protobuf.FieldOptions {
        |
        |  /** Fields marked with redacted are not to be logged, generally for PCI or PII. */
        |  optional bool redacted = 22200;
        |}
        """.trimMargin(),
      )
    }
    val code = KotlinWithProfilesGenerator(schema).generateKotlin("RedactedFields")
    assertThat(code).contains("""public val a: String = "",""")
    assertThat(code).contains("""public val b: Int = 0,""")
    assertThat(code).contains("""public val c: String? = null,""")
    assertThat(code).contains("""public val d: Int? = null,""")
    assertThat(code).contains("""public val secret_data: SecretData? = null,""")
    assertThat(code).contains("""public val country: Country = Country.COUNTRY_INVALID,""")
    assertThat(code).contains(
      """
      |      override fun redact(`value`: RedactedFields): RedactedFields = value.copy(
      |        a = "",
      |        b = 0,
      |        c = null,
      |        d = null,
      |        secret_data = null,
      |        country = Country.COUNTRY_INVALID,
      |        unknownFields = ByteString.EMPTY
      |      )
      """.trimMargin(),
    )
  }

  @Test
  fun buildersOnlyGeneratesNonPublicConstructors() {
    val schema = buildSchema {
      add(
        "message.proto".toPath(),
        """
        |syntax = "proto2";
        |message SomeMessage {
        |  optional string a = 1;
        |  optional string b = 2;
        |  message InnerMessage {
        |    optional string c = 3;
        |    optional string d = 8;
        |  }
        |}
        |
        """.trimMargin(),
      )
    }
    val code = KotlinWithProfilesGenerator(schema)
      .generateKotlin("SomeMessage", buildersOnly = true)
    assertThat(code).contains("SomeMessage private constructor(")
    assertThat(code).contains("InnerMessage private constructor(")
    assertThat(code).doesNotContain("SomeMessage public constructor(")
    assertThat(code).doesNotContain("InnerMessage public constructor(")
  }

  @Test
  fun buildersOnlyOrJavaInteropGeneratesKotlinBuildClosure() {
    val schema = buildSchema {
      add(
        "message.proto".toPath(),
        """
        |syntax = "proto2";
        |message SomeMessage {
        |  optional string a = 1;
        |  optional string b = 2;
        |}
        |
        """.trimMargin(),
      )
    }
    val code = KotlinWithProfilesGenerator(schema)
      .generateKotlin("SomeMessage", buildersOnly = false, javaInterop = false)
    assertThat(code).doesNotContain("inline fun build(body: Builder.() -> Unit): SomeMessage")
    val buildersOnlyCode = KotlinWithProfilesGenerator(schema)
      .generateKotlin("SomeMessage", buildersOnly = true, javaInterop = false)
    assertThat(buildersOnlyCode).contains("@JvmSynthetic\n    public inline fun build(body: Builder.() -> Unit): SomeMessage")
    val javaInteropCode = KotlinWithProfilesGenerator(schema)
      .generateKotlin("SomeMessage", buildersOnly = false, javaInterop = true)
    assertThat(javaInteropCode).contains("@JvmSynthetic\n    public inline fun build(body: Builder.() -> Unit): SomeMessage")
    val bothCode = KotlinWithProfilesGenerator(schema)
      .generateKotlin("SomeMessage", buildersOnly = true, javaInterop = true)
    assertThat(bothCode).contains("@JvmSynthetic\n    public inline fun build(body: Builder.() -> Unit): SomeMessage")
  }

  @Test
  fun javaInteropAndBuildersOnly() {
    val schema = buildSchema {
      add(
        "message.proto".toPath(),
        """
        |syntax = "proto2";
        |message SomeMessage {
        |  optional string a = 1;
        |}
        |
        """.trimMargin(),
      )
    }
    assertThat(
      KotlinWithProfilesGenerator(schema)
        .generateKotlin("SomeMessage", javaInterop = false),
    )
      .contains("Builders are deprecated and only available in a javaInterop build")
    assertThat(
      KotlinWithProfilesGenerator(schema)
        .generateKotlin("SomeMessage", javaInterop = true),
    )
      .doesNotContain("Builders are deprecated and only available in a javaInterop build")
    // If `buildersOnly` is set to true, it takes precedence over `javaInterop` for it would
    // otherwise create non-instantiable types.
    assertThat(
      KotlinWithProfilesGenerator(schema)
        .generateKotlin("SomeMessage", javaInterop = false, buildersOnly = true),
    )
      .doesNotContain("Builders are deprecated and only available in a javaInterop build")
  }

  @Test
  fun fieldsDeclarationOrderIsRespected() {
    val schema = buildSchema {
      add(
        "message.proto".toPath(),
        """
        |syntax = "proto2";
        |message SomeMessage {
        |  optional string a = 1;
        |  optional string b = 2;
        |  oneof choice {
        |    string c = 3;
        |    string d = 8;
        |  }
        |  optional SecretData secret_data = 4;
        |  optional string e = 5;
        |  oneof decision {
        |    string f = 6;
        |    string g = 7;
        |    string h = 9;
        |  }
        |  optional string i = 10;
        |  oneof unique {
        |    string j = 12;
        |  }
        |  optional string k = 11;
        |}
        |
        |message SecretData {}
        |
        """.trimMargin(),
      )
    }
    val code = KotlinWithProfilesGenerator(schema).generateKotlin("SomeMessage", boxOneOfsMinSize = 3)
    assertThat(code).contains(
      """
      |public class SomeMessage(
      |  @field:WireField(
      |    tag = 1,
      |    adapter = "com.squareup.wire.ProtoAdapter#STRING",
      |    schemaIndex = 0,
      |  )
      |  public val a: String? = null,
      |  @field:WireField(
      |    tag = 2,
      |    adapter = "com.squareup.wire.ProtoAdapter#STRING",
      |    schemaIndex = 1,
      |  )
      |  public val b: String? = null,
      |  @field:WireField(
      |    tag = 3,
      |    adapter = "com.squareup.wire.ProtoAdapter#STRING",
      |    oneofName = "choice",
      |    schemaIndex = 2,
      |  )
      |  public val c: String? = null,
      |  @field:WireField(
      |    tag = 8,
      |    adapter = "com.squareup.wire.ProtoAdapter#STRING",
      |    oneofName = "choice",
      |    schemaIndex = 3,
      |  )
      |  public val d: String? = null,
      |  @field:WireField(
      |    tag = 4,
      |    adapter = "SecretData#ADAPTER",
      |    schemaIndex = 4,
      |  )
      |  public val secret_data: SecretData? = null,
      |  @field:WireField(
      |    tag = 5,
      |    adapter = "com.squareup.wire.ProtoAdapter#STRING",
      |    schemaIndex = 5,
      |  )
      |  public val e: String? = null,
      |  @field:WireBoxedOneof(schemaIndex = 6)
      |  public val decision: OneOf<Decision<*>, *>? = null,
      |  @field:WireField(
      |    tag = 10,
      |    adapter = "com.squareup.wire.ProtoAdapter#STRING",
      |    schemaIndex = 7,
      |  )
      |  public val i: String? = null,
      |  @field:WireField(
      |    tag = 12,
      |    adapter = "com.squareup.wire.ProtoAdapter#STRING",
      |    oneofName = "unique",
      |    schemaIndex = 8,
      |  )
      |  public val j: String? = null,
      |  @field:WireField(
      |    tag = 11,
      |    adapter = "com.squareup.wire.ProtoAdapter#STRING",
      |    schemaIndex = 9,
      |  )
      |  public val k: String? = null,
      |  unknownFields: ByteString = ByteString.EMPTY,
      """.trimMargin(),
    )
  }

  @Test fun encodeInTagOrderInterleavesOneofsAndFields() {
    val schema = buildSchema {
      add(
        "message.proto".toPath(),
        """
        |syntax = "proto3";
        |message OneofFirst {
        |  oneof o {
        |    string a = 1;
        |    string b = 3;
        |    string d = 4;
        |  }
        |  string c = 2;
        |}
        """.trimMargin(),
      )
    }
    val generator = KotlinWithProfilesGenerator(schema)

    val defaultFlat = generator.generateKotlin("OneofFirst")
    assertThat(defaultFlat).contains(
      """
      |      override fun encode(writer: ProtoWriter, `value`: OneofFirst) {
      |        if (value.c != "") {
      |          ProtoAdapter.STRING.encodeWithTag(writer, 2, value.c)
      |        }
      |        ProtoAdapter.STRING.encodeWithTag(writer, 1, value.a)
      """.trimMargin(),
    )

    val flat = generator.generateKotlin("OneofFirst", encodeInTagOrder = true)
    assertThat(flat).contains(
      """
      |      override fun encode(writer: ProtoWriter, `value`: OneofFirst) {
      |        ProtoAdapter.STRING.encodeWithTag(writer, 1, value.a)
      |        if (value.c != "") {
      |          ProtoAdapter.STRING.encodeWithTag(writer, 2, value.c)
      |        }
      |        ProtoAdapter.STRING.encodeWithTag(writer, 3, value.b)
      |        ProtoAdapter.STRING.encodeWithTag(writer, 4, value.d)
      |        writer.writeBytes(value.unknownFields)
      |      }
      """.trimMargin(),
    )
    assertThat(flat).contains(
      """
      |      override fun encode(writer: ReverseProtoWriter, `value`: OneofFirst) {
      |        writer.writeBytes(value.unknownFields)
      |        ProtoAdapter.STRING.encodeWithTag(writer, 4, value.d)
      |        ProtoAdapter.STRING.encodeWithTag(writer, 3, value.b)
      |        if (value.c != "") {
      |          ProtoAdapter.STRING.encodeWithTag(writer, 2, value.c)
      |        }
      |        ProtoAdapter.STRING.encodeWithTag(writer, 1, value.a)
      |      }
      """.trimMargin(),
    )

    val boxed = generator.generateKotlin(
      "OneofFirst",
      oneofMode = OneofMode.BOXED,
      encodeInTagOrder = true,
    )
    assertThat(boxed).contains(
      """
      |      override fun encode(writer: ProtoWriter, `value`: OneofFirst) {
      |        value.o?.takeIf { it.key.tag in 1..1 }?.encodeWithTag(writer)
      |        if (value.c != "") {
      |          ProtoAdapter.STRING.encodeWithTag(writer, 2, value.c)
      |        }
      |        value.o?.takeIf { it.key.tag !in 1..1 }?.encodeWithTag(writer)
      |        writer.writeBytes(value.unknownFields)
      |      }
      """.trimMargin(),
    )

    val sealed = generator.generateKotlin(
      "OneofFirst",
      oneofMode = OneofMode.SEALED_CLASS,
      encodeInTagOrder = true,
    )
    assertThat(sealed).contains(
      """
      |      override fun encode(writer: ProtoWriter, `value`: OneofFirst) {
      |        when (val o = value.o) {
      |          is O.A -> ProtoAdapter.STRING.encodeWithTag(writer, 1, o.value)
      |          else -> {}
      |        }
      |        if (value.c != "") {
      |          ProtoAdapter.STRING.encodeWithTag(writer, 2, value.c)
      |        }
      |        when (val o = value.o) {
      |          is O.B -> ProtoAdapter.STRING.encodeWithTag(writer, 3, o.value)
      |          is O.D -> ProtoAdapter.STRING.encodeWithTag(writer, 4, o.value)
      |          else -> {}
      |        }
      |        writer.writeBytes(value.unknownFields)
      |      }
      """.trimMargin(),
    )
  }

  @Test fun sealedOneofGeneratesNestedSealedClass() {
    val schema = buildSchema {
      add(
        "message.proto".toPath(),
        """
        |syntax = "proto2";
        |message PaymentMethodChoice {
        |  oneof method {
        |    string card_id = 1;
        |    string cash = 2;
        |  }
        |}
        """.trimMargin(),
      )
    }
    val code = KotlinWithProfilesGenerator(schema)
      .generateKotlin("PaymentMethodChoice", oneofMode = OneofMode.SEALED_CLASS)
    assertThat(code).contains(
      """
      |public class PaymentMethodChoice(
      |  @field:WireSealedOneof(schemaIndex = 0)
      |  public val method: Method? = null,
      """.trimMargin(),
    )
    assertThat(code).contains(
      """
      |  public sealed class Method {
      |    @WireOneofField(
      |      tag = 1,
      |      adapter = "com.squareup.wire.ProtoAdapter#STRING",
      |      declaredName = "card_id",
      |    )
      |    public data class CardId(
      |      public val `value`: String,
      |    ) : Method() {
      |      override fun toString(): String = ${'"'}${'"'}${'"'}CardId(value=${'$'}{sanitize(value)})${'"'}${'"'}${'"'}
      |    }
      |
      |    @WireOneofField(
      |      tag = 2,
      |      adapter = "com.squareup.wire.ProtoAdapter#STRING",
      |      declaredName = "cash",
      |    )
      |    public data class Cash(
      |      public val `value`: String,
      |    ) : Method() {
      |      override fun toString(): String = ${'"'}${'"'}${'"'}Cash(value=${'$'}{sanitize(value)})${'"'}${'"'}${'"'}
      |    }
      |  }
      """.trimMargin(),
    )
  }

  @Test fun sealedOneofGeneratesFieldAccessors() {
    val schema = buildSchema {
      add(
        "message.proto".toPath(),
        """
        |syntax = "proto2";
        |message PaymentMethodChoice {
        |  oneof method {
        |    string card_id = 1;
        |    // Access through `value_`.
        |    int32 value = 2 [deprecated = true];
        |  }
        |}
        """.trimMargin(),
      )
    }
    val code = KotlinWithProfilesGenerator(schema)
      .generateKotlin("PaymentMethodChoice", oneofMode = OneofMode.SEALED_CLASS)
    assertThat(code).contains(
      """
      |public inline val PaymentMethodChoice.Method.card_id: String?
      |  get() = (this as? PaymentMethodChoice.Method.CardId)?.value
      |
      |/**
      | * Access through `value_`.
      | */
      |@Deprecated(message = "value is deprecated")
      |public inline val PaymentMethodChoice.Method.value_: Int?
      |  get() = (this as? PaymentMethodChoice.Method.Value)?.value
      """.trimMargin(),
    )
  }

  @Test fun sealedOneofGeneratesCamelCaseClassName() {
    val schema = buildSchema {
      add(
        "message.proto".toPath(),
        """
        |syntax = "proto2";
        |message PaymentMethodChoice {
        |  oneof payment_method {
        |    string card_id = 1;
        |  }
        |}
        """.trimMargin(),
      )
    }
    val code = KotlinWithProfilesGenerator(schema)
      .generateKotlin("PaymentMethodChoice", oneofMode = OneofMode.SEALED_CLASS)
    assertThat(code).contains("public val payment_method: PaymentMethod? = null")
    assertThat(code).contains("public sealed class PaymentMethod")
    assertThat(code).contains("public data class CardId(")
    assertThat(code).contains("is PaymentMethod.CardId ->")
    assertThat(code).contains("1 -> payment_method = PaymentMethod.CardId(")
    assertThat(code).doesNotContain("public sealed class Payment_method")
  }

  @Test fun sealedOneofAdapterEncodesAndDecodesCorrectly() {
    val schema = buildSchema {
      add(
        "message.proto".toPath(),
        """
        |syntax = "proto2";
        |message PaymentMethodChoice {
        |  oneof method {
        |    string card_id = 1;
        |    string cash = 2;
        |  }
        |}
        """.trimMargin(),
      )
    }
    val code = KotlinWithProfilesGenerator(schema)
      .generateKotlin("PaymentMethodChoice", oneofMode = OneofMode.SEALED_CLASS)
    // Encode.
    assertThat(code).contains("when (val method = value.method)")
    assertThat(code).contains("is Method.CardId ->")
    assertThat(code).contains("is Method.Cash ->")
    assertThat(code).contains("null -> {}")
    // Decode.
    assertThat(code).contains("1 -> method = Method.CardId(")
    assertThat(code).contains("2 -> method = Method.Cash(")
  }

  @Test fun legacyOneofModeProducesIndividualNullableFields() {
    val schema = buildSchema {
      add(
        "message.proto".toPath(),
        """
        |syntax = "proto2";
        |message PaymentMethodChoice {
        |  oneof method {
        |    string card_id = 1;
        |    string cash = 2;
        |  }
        |}
        """.trimMargin(),
      )
    }
    val code = KotlinWithProfilesGenerator(schema)
      .generateKotlin("PaymentMethodChoice", oneofMode = OneofMode.FLAT)
    assertThat(code).contains("public val card_id: String? = null")
    assertThat(code).contains("public val cash: String? = null")
    assertThat(code).doesNotContain("sealed class Method")
  }

  @Test fun boxedOneofModeProducesOneOfProperty() {
    val schema = buildSchema {
      add(
        "message.proto".toPath(),
        """
        |syntax = "proto2";
        |message PaymentMethodChoice {
        |  oneof method {
        |    string card_id = 1;
        |    string cash = 2;
        |  }
        |}
        """.trimMargin(),
      )
    }
    val code = KotlinWithProfilesGenerator(schema)
      .generateKotlin("PaymentMethodChoice", oneofMode = OneofMode.BOXED)
    assertThat(code).contains("public val method: OneOf<Method<*>, *>? = null")
    assertThat(code).doesNotContain("sealed class Method")
  }

  @Test fun boxedOneOfAnnotatedWithSchemaIndexUnlessBuildersOnly() {
    val schema = buildSchema {
      add(
        "message.proto".toPath(),
        """
        |syntax = "proto2";
        |message PaymentMethodChoice {
        |  optional string note = 3;
        |  oneof method {
        |    string card_id = 1;
        |    string cash = 2;
        |  }
        |  optional string other = 4;
        |}
        """.trimMargin(),
      )
    }
    for (javaInterop in listOf(false, true)) {
      val code = KotlinWithProfilesGenerator(schema)
        .generateKotlin("PaymentMethodChoice", oneofMode = OneofMode.BOXED, javaInterop = javaInterop)
      assertThat(code).contains("    tag = 3,\n    adapter = \"com.squareup.wire.ProtoAdapter#STRING\",\n    schemaIndex = 0,\n  )")
      assertThat(code).contains("@field:WireBoxedOneof(schemaIndex = 1)")
      assertThat(code).contains("    tag = 4,\n    adapter = \"com.squareup.wire.ProtoAdapter#STRING\",\n    schemaIndex = 2,\n  )")
    }

    val buildersOnly = KotlinWithProfilesGenerator(schema)
      .generateKotlin("PaymentMethodChoice", oneofMode = OneofMode.BOXED, buildersOnly = true)
    assertThat(buildersOnly).doesNotContain("WireBoxedOneof")
  }

  @Test fun toStringEscapesKeywordNames() {
    val schema = buildSchema {
      add(
        "message.proto".toPath(),
        """
        |syntax = "proto2";
        |message JwtLocation {
        |  oneof in {
        |    string header = 1;
        |    string query = 2;
        |  }
        |  optional int32 object = 3;
        |}
        """.trimMargin(),
      )
    }
    val code = KotlinWithProfilesGenerator(schema).generateKotlin(
      "JwtLocation",
      oneofMode = OneofMode.SEALED_CLASS,
      escapeKotlinKeywords = true,
    )
    assertThat(code).contains("""if (`in` != null) result += ""${'"'}in=${'$'}`in`""${'"'}""")
    assertThat(code).contains("""if (`object` != null) result += ""${'"'}object=${'$'}`object`""${'"'}""")
  }

  @Test fun toStringSanitizesStringKeysAndValuesOfMaps() {
    val schema = buildSchema {
      add(
        "message.proto".toPath(),
        """
        |syntax = "proto2";
        |message Tags {
        |  map<string, int32> by_key = 1;
        |  map<int32, string> by_value = 2;
        |  map<int32, int32> numbers = 3;
        |}
        """.trimMargin(),
      )
    }
    val code = KotlinWithProfilesGenerator(schema).generateKotlin("Tags")
    assertThat(code).contains("""by_key=${'$'}{sanitize(by_key)}""")
    assertThat(code).contains("""by_value=${'$'}{sanitize(by_value)}""")
    assertThat(code).contains("""numbers=${'$'}numbers""")
  }

  @Test fun toStringSanitizesWrappedStringsAndStructs() {
    val schema = buildSchema {
      add(
        "message.proto".toPath(),
        """
        |syntax = "proto2";
        |import "google/protobuf/struct.proto";
        |import "google/protobuf/wrappers.proto";
        |message Wrapped {
        |  optional google.protobuf.StringValue text = 1;
        |  repeated google.protobuf.StringValue texts = 2;
        |  optional google.protobuf.Int32Value number = 3;
        |  optional google.protobuf.Struct struct = 4;
        |  optional google.protobuf.ListValue list = 5;
        |  optional google.protobuf.Value value = 6;
        |  map<int32, google.protobuf.Struct> structs = 7;
        |}
        """.trimMargin(),
      )
    }
    val code = KotlinWithProfilesGenerator(schema).generateKotlin("Wrapped")
    assertThat(code).contains("""text=${'$'}{sanitizeAny(text)}""")
    assertThat(code).contains("""texts=${'$'}{sanitizeAny(texts)}""")
    assertThat(code).contains("""number=${'$'}number""")
    assertThat(code).contains("""struct=${'$'}{sanitizeAny(struct)}""")
    assertThat(code).contains("""list=${'$'}{sanitizeAny(list)}""")
    assertThat(code).contains("""value_=${'$'}{sanitizeAny(value_)}""")
    assertThat(code).contains("""structs=${'$'}{sanitize(structs)}""")
  }

  @Test fun sealedOneofStringsAreSanitizedInToString() {
    val schema = buildSchema {
      add(
        "message.proto".toPath(),
        """
        |syntax = "proto2";
        |import "google/protobuf/struct.proto";
        |import "google/protobuf/wrappers.proto";
        |message Choices {
        |  oneof choice {
        |    string text = 1;
        |    int32 number = 2;
        |    google.protobuf.StringValue wrapped = 3;
        |    google.protobuf.Struct struct = 4;
        |  }
        |}
        """.trimMargin(),
      )
    }
    val code = KotlinWithProfilesGenerator(schema).generateKotlin("Choices", oneofMode = OneofMode.SEALED_CLASS)
    assertThat(code).contains("override fun toString(): String = ${'"'}${'"'}${'"'}Wrapped(value=${'$'}{sanitizeAny(value)})${'"'}${'"'}${'"'}")
    assertThat(code).contains("override fun toString(): String = ${'"'}${'"'}${'"'}Struct(value=${'$'}{sanitizeAny(value)})${'"'}${'"'}${'"'}")
    assertThat(code).contains("override fun toString(): String = ${'"'}${'"'}${'"'}Text(value=${'$'}{sanitize(value)})${'"'}${'"'}${'"'}")
    assertThat(code).doesNotContain("Number(value=")
  }

  @Test fun boxedOneofEscapesKeywordNames() {
    val code = KotlinWithProfilesGenerator(keywordSchema()).generateKotlin(
      "JwtLocation",
      oneofMode = OneofMode.BOXED,
      escapeKotlinKeywords = true,
    )
    // Both the null check and the encode call must be escaped.
    assertThat(code).contains("if (value.`in` != null) value.`in`.encodeWithTag(writer)")
    assertThat(code).contains("`in` = choiceKey.decode(reader)")
  }

  @Test fun boxedOneofDecodesMessageMembersWithOneCallWhateverTheMemberCount() {
    fun schemaWithMembers(count: Int) = buildSchema {
      val members = (1..count).joinToString("\n") { "|    Leaf member$it = $it;" }
      add(
        "message.proto".toPath(),
        """
        |syntax = "proto2";
        |message Leaf {
        |  repeated int32 values = 1;
        |}
        |message Choices {
        |  oneof choice {
        $members
        |  }
        |}
        """.trimMargin(),
      )
    }

    val sizes = listOf(3, 300).map { count ->
      val code = KotlinWithProfilesGenerator(schemaWithMembers(count))
        .generateKotlin("Choices", oneofMode = OneofMode.BOXED)
      assertThat(code).contains("choice = decodeOneOfOrDefer(choiceKey, reader, choice)")
      assertThat(code).contains("choice = finishOneOfMerge(reader, choice)")
      assertThat(Regex("decodeOneOfOrDefer\\(").findAll(code).count()).isEqualTo(1)
      assertThat(Regex("finishOneOfMerge\\(").findAll(code).count()).isEqualTo(1)
      val decode = code.substringAfter("override fun decode(reader: ProtoReader): Choices").substringBefore("override fun redact")
      decode.lines().size
    }
    // The decode function is as long for 300 members as for 3.
    assertThat(sizes[1]).isEqualTo(sizes[0])
  }

  @Test fun sealedOneofDecodesMessageMembersByMerging() {
    val schema = buildSchema {
      add(
        "message.proto".toPath(),
        """
        |syntax = "proto2";
        |message Leaf {
        |  repeated int32 values = 1;
        |}
        |message Choices {
        |  oneof choice {
        |    Leaf leaf = 1;
        |    string text = 2;
        |  }
        |}
        """.trimMargin(),
      )
    }
    val code = KotlinWithProfilesGenerator(schema).generateKotlin("Choices", oneofMode = OneofMode.SEALED_CLASS)
    assertThat(code).contains("1 -> choice = Choice.Leaf(decodeMessageOrDefer(Leaf.ADAPTER, reader, 1, (choice as? Choice.Leaf)?.value))")
    assertThat(code).contains("2 -> choice = Choice.Text(ProtoAdapter.STRING.decode(reader))")
    assertThat(code).contains("val existing = choice")
    // The merge of a non-null value is never null. The fallback avoids `!!`, which lint checks and
    // warnings-as-errors builds reject.
    assertThat(code).contains("if (existing is Choice.Leaf) choice = Choice.Leaf(finishMerge(reader, 1, Leaf.ADAPTER, existing.value) ?: existing.value)")
    assertThat(code).doesNotContain("!!")
  }

  @Test fun sealedOneofKeepsNullableMemberTypesNullable() {
    val schema = buildSchema {
      add(
        "message.proto".toPath(),
        """
        |syntax = "proto3";
        |import "google/protobuf/struct.proto";
        |message Choices {
        |  oneof choice {
        |    google.protobuf.Value value = 1;
        |    string text = 2;
        |  }
        |}
        """.trimMargin(),
      )
    }
    val code = KotlinWithProfilesGenerator(schema).generateKotlin("Choices", oneofMode = OneofMode.SEALED_CLASS)
    // A null Value must stay null, so the merge result is not forced non-null and has no fallback.
    assertThat(code).contains("choice = Choice.Value(finishMerge(reader, 1, ProtoAdapter.STRUCT_VALUE, existing.value))")
    val decode = code.substringAfter("override fun decode(reader: ProtoReader): Choices").substringBefore("override fun redact")
    assertThat(decode).doesNotContain("?: ")
  }

  @Test fun sealedOneofMergesOnlyBelowTheCodeSizeThreshold() {
    fun decodeLength(count: Int): Pair<String, Int> {
      val schema = buildSchema {
        val members = (1..count).joinToString("\n") { "|    Leaf member$it = $it;" }
        add(
          "message.proto".toPath(),
          """
          |syntax = "proto2";
          |message Leaf {
          |  repeated int32 values = 1;
          |}
          |message Choices {
          |  oneof choice {
          $members
          |  }
          |}
          """.trimMargin(),
        )
      }
      val code = KotlinWithProfilesGenerator(schema).generateKotlin("Choices", oneofMode = OneofMode.SEALED_CLASS)
      return code to code.substringAfter("override fun decode(reader: ProtoReader): Choices").substringBefore("override fun redact").lines().size
    }

    val (small, _) = decodeLength(21)
    assertThat(small).contains("decodeMessageOrDefer(")
    assertThat(small).contains("finishMerge(")

    // Above the threshold the code is the same as before merging: one line per member and last one wins.
    val (large, largeLines) = decodeLength(22)
    assertThat(large).doesNotContain("decodeMessageOrDefer(")
    assertThat(large).doesNotContain("finishMerge(")
    assertThat(large).contains("1 -> choice = Choice.Member1(Leaf.ADAPTER.decode(reader))")

    // The decode body grows by one line per member and nothing else.
    val (larger, largerLines) = decodeLength(220)
    assertThat(larger).doesNotContain("finishMerge(")
    assertThat(largerLines - largeLines).isEqualTo(220 - 22)
  }

  @Test fun sealedAndBoxedOneofsCompileWithMembersNamedLikeGeneratedLocals() {
    // `it`, `x`, `reader` and `existing` are names the decode code uses for its own locals.
    val schema = buildSchema {
      add(
        "message.proto".toPath(),
        """
        |syntax = "proto2";
        |message Leaf {
        |  repeated int32 values = 1;
        |}
        |message Choices {
        |  optional Leaf existing = 5;
        |  oneof it {
        |    Leaf x = 1;
        |    Leaf reader = 2;
        |    string text = 3;
        |  }
        |}
        """.trimMargin(),
      )
    }
    for (mode in listOf(OneofMode.SEALED_CLASS, OneofMode.BOXED)) {
      val code = KotlinWithProfilesGenerator(schema).generateKotlin("Choices", oneofMode = mode)
      // No lambda relies on the implicit `it` parameter in the merge code.
      val decode = code.substringAfter("override fun decode(reader: ProtoReader): Choices").substringBefore("override fun redact")
      assertThat(decode).doesNotContain(".let {")
      assertThat(decode).doesNotContain("it.value")
    }
    val sealed = KotlinWithProfilesGenerator(schema).generateKotlin("Choices", oneofMode = OneofMode.SEALED_CLASS)
    // The local that holds the current member does not clash with the field named `existing`.
    assertThat(sealed).contains("val existing_ = it")
  }

  @Test fun flatOneofRequireEscapesKeywordNames() {
    val code = KotlinWithProfilesGenerator(keywordSchema()).generateKotlin(
      "JwtLocation",
      oneofMode = OneofMode.FLAT,
      escapeKotlinKeywords = true,
    )
    assertThat(code).contains("require(countNonNull(`object`, `is`, cookie) <= 1)")
  }

  @Test fun buildersEscapeKeywordNames() {
    val code = KotlinWithProfilesGenerator(keywordSchema()).generateKotlin(
      "JwtLocation",
      oneofMode = OneofMode.BOXED,
      escapeKotlinKeywords = true,
      buildersOnly = true,
      javaInterop = true,
    )
    assertThat(code).contains("this.`in` = `in`")
    assertThat(code).contains("builder.`in` = choiceKey.decode(reader)")
    // Redacted keyword-named fields and oneofs in the redact() builder chain.
    assertThat(code).contains(".`as`(null)")
    assertThat(code).contains(".`for`(value.`for`.redactOneOf())")
  }

  @Test fun boxedOneofRedactionRedactsMessageMembers() {
    val schema = buildSchema {
      add(
        "message.proto".toPath(),
        """
        |syntax = "proto2";
        |import "google/protobuf/duration.proto";
        |import "google/protobuf/wrappers.proto";
        |import "option_redacted.proto";
        |message Choices {
        |  oneof choice {
        |    google.protobuf.StringValue wrapped = 6;
        |    google.protobuf.Int32Value counter = 7;
        |    Inner inner = 1;
        |    string text = 2;
        |    string secret = 3 [(squareup.protos.redacted_option.redacted) = true];
        |    google.protobuf.Duration duration = 4;
        |    Kind kind = 5;
        |  }
        |}
        |message Inner {
        |  optional string password = 1 [(squareup.protos.redacted_option.redacted) = true];
        |}
        |enum Kind {
        |  A = 0;
        |}
        """.trimMargin(),
      )
      add(
        "option_redacted.proto".toPath(),
        """
        |syntax = "proto2";
        |package squareup.protos.redacted_option;
        |import "google/protobuf/descriptor.proto";
        |extend google.protobuf.FieldOptions {
        |  optional bool redacted = 22200;
        |}
        """.trimMargin(),
      )
    }
    for (buildersOnly in listOf(false, true)) {
      val code = KotlinWithProfilesGenerator(schema).generateKotlin(
        "Choices",
        oneofMode = OneofMode.BOXED,
        buildersOnly = buildersOnly,
        javaInterop = buildersOnly,
      )
      assertThat(code).contains("value.choice.redactOneOf()")
      assertThat(code).doesNotContain("when (choice.key)")
      // Only the redacted member has a redacted key.
      assertThat(Regex("redacted = true").findAll(code).count()).isEqualTo(1)
      assertThat(code).contains("redacted: Boolean = false")
    }
  }

  @Test fun flatOneofRedactWithBuildersOnlyDoesNotClearOtherMembers() {
    val schema = buildSchema {
      add(
        "message.proto".toPath(),
        """
        |syntax = "proto2";
        |import "option_redacted.proto";
        |message Choices {
        |  optional string name = 1;
        |  optional Inner other = 2;
        |  oneof choice {
        |    Inner nested = 3;
        |    string text = 4;
        |    string secret = 5 [(squareup.protos.redacted_option.redacted) = true];
        |  }
        |}
        |message Single {
        |  oneof choice {
        |    Inner nested = 1;
        |  }
        |}
        |message Inner {
        |  optional string password = 1 [(squareup.protos.redacted_option.redacted) = true];
        |}
        """.trimMargin(),
      )
      add(
        "option_redacted.proto".toPath(),
        """
        |syntax = "proto2";
        |package squareup.protos.redacted_option;
        |import "google/protobuf/descriptor.proto";
        |extend google.protobuf.FieldOptions {
        |  optional bool redacted = 22200;
        |}
        """.trimMargin(),
      )
    }
    for (javaInterop in listOf(false, true)) {
      val code = KotlinWithProfilesGenerator(schema).generateKotlin(
        "Choices",
        buildersOnly = true,
        javaInterop = javaInterop,
      )
      // The setter of a oneof member clears the other members, even for null. Only the members
      // that are set are redacted.
      assertThat(code).contains(
        """
        |      override fun redact(`value`: Choices): Choices = Choices(
        |        builder = value.newBuilder()
        |          .other(value.other?.let(Inner.ADAPTER::redact))
        |          .also { builder ->
        |            value.nested?.let { builder.nested(Inner.ADAPTER.redact(it)) }
        |            if (value.secret != null) builder.secret(null)
        |          },
        |        unknownFields = ByteString.EMPTY,
        |      )
        """.trimMargin(),
      )
    }

    // A oneof with one member has no other member to clear.
    val single = KotlinWithProfilesGenerator(schema).generateKotlin(
      "Single",
      buildersOnly = true,
    )
    assertThat(single).contains(".nested(value.nested?.let(Inner.ADAPTER::redact))")
    assertThat(single).doesNotContain("also {")

    // Without `buildersOnly`, `redact` calls `copy()` and no setter.
    val copy = KotlinWithProfilesGenerator(schema).generateKotlin("Choices", javaInterop = true)
    assertThat(copy).contains("secret = null,")
    assertThat(copy).doesNotContain("also {")
  }

  @Test fun boxedOneofRedactIsTheSameSizeForAnyNumberOfMembers() {
    fun redactFunction(memberCount: Int): String {
      val members = (1..memberCount).joinToString("\n") { "    Inner member_$it = $it;" }
      val schema = buildSchema {
        add(
          "message.proto".toPath(),
          """
          |syntax = "proto2";
          |message Choices {
          |  oneof choice {
          |$members
          |  }
          |}
          |message Inner {
          |  optional string text = 1;
          |}
          """.trimMargin(),
        )
      }
      val code = KotlinWithProfilesGenerator(schema).generateKotlin(
        "Choices",
        oneofMode = OneofMode.BOXED,
      )
      val start = code.indexOf("override fun redact(")
      val end = code.indexOf("unknownFields = ByteString.EMPTY", start)
      assertThat(start >= 0 && end > start).isEqualTo(true)
      return code.substring(start, end)
    }

    val small = redactFunction(3)
    val large = redactFunction(3_000)
    assertThat(large).isEqualTo(small)
    assertThat(large).contains("value.choice.redactOneOf()")
    assertThat(large).doesNotContain("when (")
  }

  @Test fun sealedOneofRedactionEscapesKeywordNames() {
    for (buildersOnly in listOf(false, true)) {
      val code = KotlinWithProfilesGenerator(keywordSchema()).generateKotlin(
        "JwtLocation",
        oneofMode = OneofMode.SEALED_CLASS,
        escapeKotlinKeywords = true,
        buildersOnly = buildersOnly,
        javaInterop = true,
      )
      assertThat(code).contains("when (val `for` = value.`for`)")
      assertThat(code).contains("is For.Val -> null")
      assertThat(code).contains("else -> `for`")
    }
  }

  @Test fun sealedOneofRedactionUsesWellKnownAdapters() {
    val schema = buildSchema {
      add(
        "message.proto".toPath(),
        """
        |syntax = "proto2";
        |import "google/protobuf/duration.proto";
        |import "google/protobuf/struct.proto";
        |import "google/protobuf/wrappers.proto";
        |message WellKnownChoice {
        |  oneof choice {
        |    google.protobuf.Duration duration = 1;
        |    google.protobuf.StringValue text = 2;
        |    google.protobuf.Struct object = 3;
        |    google.protobuf.Value value = 4;
        |    google.protobuf.NullValue nothing = 5;
        |  }
        |}
        """.trimMargin(),
      )
    }
    for (buildersOnly in listOf(false, true)) {
      val code = KotlinWithProfilesGenerator(schema).generateKotlin(
        "WellKnownChoice",
        oneofMode = OneofMode.SEALED_CLASS,
        buildersOnly = buildersOnly,
      )
      assertThat(code).contains("Choice.Duration(ProtoAdapter.DURATION.redact(choice.value))")
      assertThat(code).contains("Choice.Text(ProtoAdapter.STRING_VALUE.redact(choice.value))")
      assertThat(code).contains("Choice.Object(ProtoAdapter.STRUCT_MAP.redact(choice.value))")
      assertThat(code).contains("Choice.Value(ProtoAdapter.STRUCT_VALUE.redact(choice.value))")
      assertThat(code).doesNotContain("ProtoAdapter.STRUCT_NULL.redact")
    }
  }

  @Test fun sealedOneofFieldOptionsAppliedAsAnnotationsOnSubtypes() {
    val schema = buildSchema {
      add(
        "options.proto".toPath(),
        """
        |syntax = "proto2";
        |package squareup.test;
        |import "google/protobuf/descriptor.proto";
        |extend google.protobuf.FieldOptions {
        |  optional bool sensitive = 50001;
        |}
        """.trimMargin(),
      )
      add(
        "message.proto".toPath(),
        """
        |syntax = "proto2";
        |import "options.proto";
        |message PaymentMethodChoice {
        |  oneof method {
        |    string card_id = 1 [(squareup.test.sensitive) = true];
        |    string cash = 2;
        |  }
        |}
        """.trimMargin(),
      )
    }
    val code = KotlinWithProfilesGenerator(schema)
      .generateKotlin("PaymentMethodChoice", oneofMode = OneofMode.SEALED_CLASS)
    assertThat(code).contains("@SensitiveOption(true)")
    assertThat(code).contains("public data class CardId(")
    assertThat(code).contains("public data class Cash(")
    assertThat(code).contains(
      """
      |@SensitiveOption(true)
      |public inline val PaymentMethodChoice.Method.card_id: String?
      |  get() = (this as? PaymentMethodChoice.Method.CardId)?.value
      """.trimMargin(),
    )
  }

  @Test fun sealedOneofOptionsAppliedAsAnnotationsOnSealedClass() {
    val schema = buildSchema {
      add(
        "options.proto".toPath(),
        """
        |syntax = "proto2";
        |package squareup.test;
        |import "google/protobuf/descriptor.proto";
        |extend google.protobuf.OneofOptions {
        |  optional string category = 50003;
        |}
        """.trimMargin(),
      )
      add(
        "message.proto".toPath(),
        """
        |syntax = "proto2";
        |import "options.proto";
        |message PaymentMethodChoice {
        |  oneof method {
        |    option (squareup.test.category) = "payment";
        |    string card_id = 1;
        |    string cash = 2;
        |  }
        |}
        """.trimMargin(),
      )
    }
    val code = KotlinWithProfilesGenerator(schema)
      .generateKotlin("PaymentMethodChoice", oneofMode = OneofMode.SEALED_CLASS)
    // @CategoryOption("payment") should appear on the sealed class
    assertThat(code).contains("@CategoryOption(\"payment\")")
    assertThat(code).contains("public sealed class Method")
  }

  @Test fun hashCodeFunctionImplementation() {
    val schema = buildSchema {
      add(
        "text.proto".toPath(),
        """
        |syntax = "proto3";
        |
        |message SomeText {
        |  string stringValue = 1;
        |  int32 intValue=2;
        |  bool boolValue=3;
        |  OtherText other_text = 4;
        |  oneof test_oneof {
        |    string string_oneof = 5;
        |    int32 int_oneof = 6;
        |  }
        |
        |  repeated string list = 7;
        |}
        |
        |message OtherText {
        |  string otherValue = 1;
        |}
        """.trimMargin(),
      )
    }
    val code = KotlinWithProfilesGenerator(schema).generateKotlin("SomeText")
    assertContains(code, "result = result * 37 + stringValue.hashCode()")
    assertContains(code, "result = result * 37 + intValue.hashCode()")
    assertContains(code, "result = result * 37 + boolValue.hashCode()")
    assertContains(code, "result = result * 37 + (other_text?.hashCode() ?: 0)")
    assertContains(code, "result = result * 37 + (string_oneof?.hashCode() ?: 0)")
    assertContains(code, "result = result * 37 + (string_oneof?.hashCode() ?: 0)")
    assertContains(code, "result = result * 37 + (int_oneof?.hashCode() ?: 0)")
    assertContains(code, "result = result * 37 + list.hashCode()")
  }

  @Test fun encodedSizeFunctionWithoutFieldsHasNoLocalVariable() {
    val schema = buildSchema {
      add(
        "message.proto".toPath(),
        """
        |message NoFields {
        |}
        """.trimMargin(),
      )
    }
    val code = KotlinWithProfilesGenerator(schema).generateKotlin("NoFields")
    assertThat(code).contains(
      """
      |      override fun encodedSize(`value`: NoFields): Int = value.unknownFields.size
      """.trimMargin(),
    )
    assertThat(code).doesNotContain("var size")
  }

  @Test
  fun enumConstantConflictingDeclaration() {
    val schema = buildSchema {
      add(
        "text.proto".toPath(),
        """
        |enum ConflictingEnumConstants {
        |  hello = 0;
        |  name = 1;
        |  ordinal = 2;
        |  open = 3;
        |}
        """.trimMargin(),
      )
    }
    val code = KotlinWithProfilesGenerator(schema).generateKotlin("ConflictingEnumConstants")
    assertThat(code).contains(
      """
       |public enum class ConflictingEnumConstants(
       |  override val `value`: Int,
       |) : WireEnum {
       |  hello(0),
       |  @WireEnumConstant(declaredName = "name")
       |  name_(1),
       |  @WireEnumConstant(declaredName = "ordinal")
       |  ordinal_(2),
       |  @WireEnumConstant(declaredName = "open")
       |  open_(3),
       |  ;
      """.trimMargin(),
    )
    assertThat(code).contains(
      """
       |    public fun fromValue(`value`: Int): ConflictingEnumConstants? = when (`value`) {
       |      0 -> hello
       |      1 -> name_
       |      2 -> ordinal_
       |      3 -> open_
       |      else -> null
       |    }
      """.trimMargin(),
    )
  }

  @Test fun packedFieldsUsePresizedLists() {
    val schema = buildSchema {
      add(
        "message.proto".toPath(),
        """
        |message Embedding {
        |	repeated float values = 1 [packed = true];
        |}
        """.trimMargin(),
      )
    }
    val code = KotlinWithProfilesGenerator(schema).generateKotlin("Embedding")
    assertContains(code, "var values: MutableList<Float>? = null")
    assertContains(code, "val minimumByteSize = 4")
    assertContains(code, "values = ArrayList(initialCapacity)")
  }

  @Test fun proto3RepeatedBoolAndEnumArePackedByDefault() {
    val schema = buildSchema {
      add(
        "message.proto".toPath(),
        """
        |syntax = "proto3";
        |
        |message Message {
        |  repeated bool flags = 1;
        |  repeated Color colors = 2;
        |  repeated bool unpacked_flags = 3 [packed = false];
        |  repeated Color unpacked_colors = 4 [packed = false];
        |}
        |
        |enum Color {
        |  COLOR_UNSPECIFIED = 0;
        |  RED = 1;
        |}
        """.trimMargin(),
      )
    }
    val code = KotlinWithProfilesGenerator(schema).generateKotlin("Message")
    assertContains(code, "ProtoAdapter.BOOL.asPacked().encodeWithTag(writer, 1, value.flags)")
    assertContains(code, "Color.ADAPTER.asPacked().encodeWithTag(writer, 2, value.colors)")
    assertContains(code, "ProtoAdapter.BOOL.asRepeated().encodeWithTag(writer, 3, value.unpacked_flags)")
    assertContains(code, "Color.ADAPTER.asRepeated().encodeWithTag(writer, 4, value.unpacked_colors)")
  }

  /**
   * We had a bug where java_package and wire_package were asymmetric. We would lose the
   * wire_package when it was used on the protoPath.
   */
  @Test fun wirePackageInProtoPathHonoredWhenGeneratingCode() {
    val schema = buildSchema {
      addProtoPath(
        "person_proto_package/person_proto3.proto".toPath(),
        """
        |package person_proto_package;
        |import "wire/extensions.proto";
        |
        |option (wire.wire_package) = "wire_package";
        |
        |message Person {
        |	required string name = 1;
        |}
        |
        """.trimMargin(),
      )
      add(
        "employer_proto_package/employer.proto".toPath(),
        """
        |package employer_proto_package;
        |import "person_proto_package/person_proto3.proto";
        |
        |message Employer {
        |	repeated person_proto_package.Person employees = 1;
        |}
        |
        """.trimMargin(),
      )
    }
    val code = KotlinWithProfilesGenerator(schema)
      .generateKotlin("employer_proto_package.Employer")
    assertThat(code).contains("import wire_package.Person")
  }

  @Test
  fun generatesMutableMessages() {
    val schema = buildSchema {
      add(
        "packet.proto".toPath(),
        """
          message Header {
            optional uint64 id = 1;
          }

          message Payload {
            enum Type {
              TYPE_TEXT_PLAIN = 1;
              TYPE_TEXT_HTML = 2;
              TYPE_IMAGE_JPEG = 3;
              TYPE_IMAGE_PNG = 4;
              TYPE_UNKNOWN = 10;
            }
            optional bytes content = 1;
            optional Type type = 2;
          }

          message Packet {
            optional Header header = 1;
            optional Payload payload = 2;
          }
        """.trimIndent(),
      )
    }
    val code = KotlinWithProfilesGenerator(schema).generateKotlin(
      typeName = "Packet",
      mutableTypes = true,
    )
    assertThat(code).contains("class MutablePacket")
    assertThat(code).contains("public var header_: MutableHeader? = null")
    assertThat(code).contains("public var payload: MutablePayload? = null")
    assertThat(code).contains("override var unknownFields: ByteString = ByteString.EMPTY")
    assertThat(code).contains("MutableHeader#ADAPTER") // should refer to adapters of Mutable message types.
    assertThat(code).contains("MutablePayload#ADAPTER")
    // hashCode() is no longer calling super.hashCode(), and it has no redundant initializer.
    assertThat(code).contains("var result = unknownFields.hashCode()")
    assertThat(code).contains(
      "throw UnsupportedOperationException(\"newBuilder() is unsupported for mutable message types\")",
    )
    assertThat(code).contains(
      "throw UnsupportedOperationException(\"redact() is unsupported for mutable message types\")",
    )
  }

  companion object {
    /** A message whose fields and oneofs are all named after Kotlin keywords. */
    private fun keywordSchema() = buildSchema {
      add(
        "message.proto".toPath(),
        """
        |syntax = "proto2";
        |import "option_redacted.proto";
        |message JwtLocation {
        |  oneof in {
        |    string object = 1;
        |    string is = 2;
        |    string cookie = 3;
        |  }
        |  oneof for {
        |    string val = 4 [(squareup.protos.redacted_option.redacted) = true];
        |    string in2 = 5;
        |  }
        |  optional string as = 6 [(squareup.protos.redacted_option.redacted) = true];
        |  optional int32 fun = 7;
        |}
        """.trimMargin(),
      )
      add(
        "option_redacted.proto".toPath(),
        """
        |syntax = "proto2";
        |package squareup.protos.redacted_option;
        |import "google/protobuf/descriptor.proto";
        |extend google.protobuf.FieldOptions {
        |  optional bool redacted = 22200;
        |}
        """.trimMargin(),
      )
    }

    private val pointMessage = """
          |message Point {
          |  optional int32 latitude = 1;
          |  optional int32 longitude = 2;
          |}
    """.trimMargin()

    private val rectangeMessage = """
          |message Rectangle {
          |  optional Point lo = 1;
          |  optional Point hi = 2;
          |}
    """.trimMargin()

    private val featureMessage = """
          |message Feature {
          |  optional string name = 1;
          |  optional Point location = 2;
          |}
    """.trimMargin()

    private val routeNoteMessage = """
          |message RouteNote {
          |  optional Point location = 1;
          |  optional string message = 2;
          |}
    """.trimMargin()

    private val routeSummaryMessage = """
          |message RouteSummary {
          |  optional int32 point_count = 1;
          |  optional int32 feature_count = 2;
          |  optional int32 distance = 3;
          |  optional int32 elapsed_time = 4;
          |}
    """.trimMargin()
  }
}
