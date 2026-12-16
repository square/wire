Change Log
==========

Version 8.0.0-alpha04
---------------------

_2026-12-16_

### Common

* Fix: runtime adapters use less memory. For a runtime adapter and a Moshi adapter of the same message, each field now uses 659 bytes instead of 778. Since 8.0.0-alpha01, each field used three more `lazy` values, and services that keep many adapters could run out of memory. Runtime adapters are what Moshi, Gson, `ProtoAdapter.newMessageAdapter` and Java `compact = true` code use (#3847)

### Kotlin

* Fix: when a boxed oneof receives an enum value that the receiver does not know, the generated decoder stores it in `unknownFields`, as it does for other enum fields. Before, it threw `EnumConstantNotFoundException`. Generate the code again to get the fix (#3845)

### Swift

* Fix: generated code uses the qualified name of a type from another module when a local type has the same simple name. Before, if the file did not refer to the local type, the field kept the bare name. Swift then resolved the name to the local type, so the code compiled but decoded the field as the wrong message. Generate the code again to get the fix (#3843 by [Eric Amorde][amorde])

Version 8.0.0-alpha03
---------------------

_2026-12-03_

### Common

* Fix: generated code for oneofs compiles in two more cases. Generate the code again to get the fixes (#3837)
  * Kotlin: the decoding of a sealed oneof no longer uses `!!` after it merges a message member. It falls back to the existing value, so lint checks that reject `!!` and builds with warnings as errors accept the code. Nullable members, such as `google.protobuf.Value`, still keep a null result.
  * Swift: the JSON decoding of a oneof compiles when the enum of the oneof has the name of a property of the message, for example `oneof PinRelatedData`. Before, Swift reported "ambiguous use" of the enum.

Version 8.0.0-alpha02
---------------------

_2026-12-03_

### Common

* Fix: Moshi and Gson throw an `IllegalArgumentException` when JSON sets two non-null members of one oneof in generated Java code or in flat generated Kotlin code, as Wire 7 did. 8.0.0-alpha01 kept the last member instead. Binary decoding still keeps the last member on the wire (#3824)
* Fix: Moshi and Gson skip a map entry whose enum value is unknown, as they already skip an unknown enum value in a repeated field. Before, they rejected the whole message. An explicit `null` map value is still rejected (#3832 by [Alex Castillo González][pcbeingused33])
* Change: the Gradle plugin aligns each Wire artifact that is already in the dependency graph to at least the plugin version. It uses Gradle dependency constraints, so it adds no artifact, and a higher version still wins. Libraries that apply the plugin publish these constraints in their Gradle module metadata. This fixes builds where an older `wire-bom` or an older published library brings an older `wire-grpc-client` or another Wire artifact. A `strictly` pin of any Wire artifact to an older version now fails to resolve. Before, only a `strictly` pin of `wire-runtime` conflicted with the plugin. The plugin logs a warning when it raises a Wire artifact that the project declares at an older fixed version, and when a pin such as `force`, `eachDependency { useVersion }` or `enforcedPlatform` keeps a Wire artifact below the plugin version (#3831)
* New: the `wire-runtime` jar ships R8 and ProGuard rules at `META-INF/proguard/wire-runtime.pro`. They cover the annotations, the `ADAPTER` fields, the `fromValue` methods of enums and the other classes that the runtime finds by name or by reflection, so apps that shrink their code no longer write these rules. Apps still need their own rules for messages that they convert to JSON and for Java messages generated with `compact = true` (#3835)
* New: `wire-runtime`, `wire-grpc-client`, `wire-schema` and `wire-schema-tests` publish watchOS variants for `watchosArm32`, `watchosArm64`, `watchosDeviceArm64` and `watchosSimulatorArm64`. All four also publish `linuxArm64` variants, which only `wire-runtime` had (#3836)

### Kotlin

* ⚠ Breaking: Moshi and Gson throw an `IllegalArgumentException` when JSON sets two non-null members of one boxed or sealed oneof, like the protobuf JSON parsers from Google. Before, they kept the last member. A `null` member next to a value still keeps the value (#3825)
* Fix: Moshi, Gson and `ProtoAdapter.newMessageAdapter` work for boxed oneofs that are generated without `javaInterop` or `buildersOnly`. Before, they failed with a `NoSuchFieldException`. The generator puts the new `@WireBoxedOneof` annotation on these oneofs. Generate the code again: code from an older Wire fails with an `IllegalStateException` that asks for this (#3827)
* Fix: the generated `redact` of a flat oneof with `buildersOnly = true` keeps the member that is set. Before, it cleared the whole oneof. Generate the code again to get the fix (#3830)
* Fix: generated Kotlin code no longer has needless `!!` operators. With Kotlin 2.3 and later, they caused warnings that broke builds with warnings as errors. Generate the code again to get the fix (#3833 by [Charlotte R][charlie-rbchd])

### Swift

* ⚠ Breaking: JSON decoding of a generated message throws `DecodingError.dataCorrupted` when JSON sets two non-null members of one oneof, like the protobuf runtimes from Google. Before, it kept the first member in declaration order. A `null` member next to a value still keeps the value. Generate the code again: code from older generators keeps the old behavior (#3826)
* Fix: `UnknownFields` is 8 bytes and `ExtensibleUnknownFields` is 16 bytes again, as before 8.0.0-alpha01. In 8.0.0-alpha01, generated messages grew, and deep message graphs could overflow the stack of a thread in debug builds (#3823)

Version 8.0.0-alpha01
---------------------

_2026-11-24_

### Common

* ⚠ Breaking: Wire no longer generates `google.rpc.Status` or the types of `google/rpc/error_details.proto`. Kotlin and Java fields of these types use the new classes in the `com.squareup.wire.rpc` package of `wire-runtime`: `RpcStatus`, `ErrorInfo`, `RetryInfo`, `DebugInfo`, `QuotaFailure`, `PreconditionFailure`, `BadRequest`, `RequestInfo`, `ResourceInfo`, `Help` and `LocalizedMessage`. Their type URLs stay `type.googleapis.com/google.rpc.*`. Replace `com.google.rpc.Status`, `com.google.rpc.ErrorInfo` and the other types, or your own `java_package` classes, with these classes. `RpcStatus` has no Java builder: Java code creates it with its constructor and reads it with getters. Code that an older Wire generated still uses `com.google.rpc.*`, so generate all modules with the same Wire version. The Proto target no longer emits these two files. Swift does not change (#3758, #3759)
* ⚠ Breaking: Wire packs proto3 `repeated bool` and `repeated` enum fields by default, as the proto3 spec and protoc do. The encoded bytes of these fields change, but every protobuf reader accepts both forms. Add `[packed = false]` to a field to keep the unpacked encoding. `wire.use_array` is now rejected on `bool` fields. `SyntaxRules.isPackedByDefault(type, label)` is deprecated in favor of `isPackedByDefault(type, label, isEnum)`. The `@WireField` label of these fields is now `PACKED`, so code that compares the label with `REPEATED` misses them: use `label.isRepeated`, which Wire 7 also has, so this fix can land before the upgrade (#3754)
* ⚠ Breaking: Java `compact = true` code, `ProtoAdapter.newMessageAdapter` and `Schema.protoAdapter` no longer write proto3 implicit-presence fields that hold an identity value, such as `0`, `""` or the zero enum constant. Their bytes now match protoc and generated adapters (#3752)
* ⚠ Breaking: the `.proto` parser rejects the escapes that protoc rejects, such as `\q`, `\8` or `"C:\users"`. An octal escape above `\377` keeps its low eight bits, as in protoc (#3810, #3820)
* New: the `.proto` parser decodes `\u` and `\U` escapes in string literals, as protoc does. Before, it dropped the backslash, so `"caf\u00e9"` became `cafu00e9` (#3810)
* Change: in the default of a `bytes` field, the parser reads a raw char above U+007F, and a `\u` or `\U` escape, as UTF-8 bytes, as protoc does. Before, `[default = "é"]` gave `e9` where protoc gives `c3 a9` (#3814)
* Change: Wire logs a warning for an import with an absolute path or a `..` segment. `WireLogger` has a new `warning` method with a default empty body. The Kotlin and Swift handlers warn when two generated files have paths that differ only by case. If the output file system folds case, the run fails (#3787)
* Change: decoding limits the work and the recursion depth of merged message fields. Merges share a work budget per outermost decode: 512 MiB plus 64 bytes per byte read. Over the budget, decoding fails with a `ProtocolException`. This also protects code from older Wire versions and custom `ProtoReader32` readers (#3779, #3803)
* Change: generated Kotlin and Java decoders, the reflective adapter and the schema adapter merge a repeated singular message field once, after its last tag. The decode time is now proportional to the total size of the occurrences, not to its square. Messages with more than 64 singular message fields keep the old behavior (#3794)
* Fix: the map adapter skips unknown tags and decodes a missing message value as the default value. An entry with an unknown enum value moves to the unknown fields of the parent message (#3785)
* Fix: decoding a `Timestamp` outside years 1 to 9999 throws `ProtocolException`. Moshi and Gson also reject such a timestamp string. JSON encode of such an `Instant` throws `IllegalArgumentException`, like binary encode (#3816)
* Fix: decoding a `Timestamp` or `Duration` with seconds that do not fit throws `ProtocolException`, not `DateTimeException` or `ArithmeticException` (#3792)
* Fix: `ReverseProtoWriter` writes a lone trail surrogate as `?`, like `ProtoWriter`. Before, it merged the surrogate with the previous char, so the bytes did not match `encodedSize` (#3819)
* Fix: reflective adapters, which Java `compact = true` code and `Schema.protoAdapter` use, return null for an unknown enum number, so the caller keeps it as an unknown field. They keep the last oneof member on the wire, and keep null for `NullValue` and an empty `Value` (#3781)
* Fix: `redact` on reflective adapters keeps the fields that are not redacted. Before, it returned an empty message. Wrapper adapters return their value from `redact` instead of throwing `UnsupportedOperationException` (#3784)
* Fix: `FieldBinding` looks up the adapter of a field once, instead of on each read (#3803)
* Fix: `toString()` escapes newlines, carriage returns, tabs, other control characters, Unicode direction controls and the byte order mark. This applies to generated Kotlin and Java code, the reflective adapter, map keys and values, sealed oneof strings and the `AnyMessage` type URL. A string can no longer forge a log line (#3790, #3806)
* Fix: `AnyMessage.toString()` prints the type URL and the size of the value. Before, it printed the packed bytes, which can hold redacted fields (#3780)
* Fix: `STRUCT_MAP.redact` redacts each value. Before, it threw for any non-empty map (#3780)
* Fix: JSON parsing rejects `uint64` and `fixed64` values outside -2^63 to 2^64-1, and `uint32` and `fixed32` values outside -2^31 to 2^32-1. Before, they wrapped around or lost their high bits (#3782)
* Fix: JSON parsing of `uint32`, `fixed32` and `UInt32Value` rejects `NaN`, `Infinity`, hex forms and suffixes such as `5f`. Before, `"NaN"` became 0 and `"5f"` became 5 (#3799)
* Fix: Moshi and Gson map adapters throw `JsonDataException` or `JsonSyntaxException` for bad keys and null values. Gson throws `JsonSyntaxException` when the `@type` of an `Any` is not a string (#3782)
* Fix: Gson throws a `JsonIOException` past 254 levels of nested `Any` when it writes JSON. Before, it could overflow the stack (#3786)
* Fix: `DurationJsonFormatter` formats numbers with `Locale.ROOT`. Parsing rejects signs in the fraction, such as `1.-5s`, and digits that are not ASCII (#3789)
* Fix: `SchemaEncoder` writes a bytes default as the C-escaped text that `descriptor.proto` specifies, and a bytes option value with one byte per char (#3804)
* Fix: the Proto target escapes option map values, reserved names, import paths and bytes defaults. It writes bytes defaults as quoted strings (#3776)
* Fix: `SchemaReflector` returns `NOT_FOUND` for an unknown file name or a symbol without a dot. Before, it threw an unchecked exception (#3788)

### gRPC

* ⚠ Breaking: `GrpcStreamingCall { ... }`, `GrpcClientStreamingCall { ... }` and `GrpcServerStreamingCall { ... }` run their function on the dispatcher of the scope that `executeIn(scope)` receives, not on `Dispatchers.IO`. A scope without a dispatcher still uses `Dispatchers.IO`. Wrap blocking work in `withContext(Dispatchers.IO)`. `executeBlocking()` and `execute()` still use `Dispatchers.IO` (#3569)
* New: `GrpcClient.Builder.maxInboundMessageSize` limits the size of a response message. The default is 64 MiB. The client checks the length prefix and the decompressed message. A message over the limit fails the call with a `GrpcException` that has `GrpcStatus.RESOURCE_EXHAUSTED` (#3783)
* New: `GrpcException.rpcStatus` decodes the `grpc-status-details-bin` trailer. A new constructor creates the exception from an `RpcStatus` (#3758)
* Fix: server streaming calls send the complete request and the half-close before they read responses. Before, a race could delay the responses by about 5 minutes on servers that wait for the half-close. `GrpcMethod` has new `requestStreaming` and `responseStreaming` parameters, and the Kotlin generator sets them. Generate clients again to get the fix for `GrpcStreamingCall` server streaming methods. Server streaming calls also apply the call timeout, the deadline and `maxInboundMessageSize` (#3572)
* Fix: unary calls send `END_STREAM` in the frame of the request message. Before, a separate empty frame could add a round trip on servers that wait for the half-close (#3818 by [Amin Mousavi][aminmsvi])
* Fix: every call style fails with an `IOException` when the response cannot be read, such as for a negative `grpc-status` or a response that fails to decode. Before, the suspend and callback calls never completed. `GrpcStatus` accepts any code (#3777, #3797)

### Kotlin

* Fix: generated decoders merge repeated occurrences of a message member of a boxed or sealed oneof, as protobuf does. Before, the last occurrence replaced the earlier ones. A sealed oneof with more than about 21 message members keeps the old code (#3809)
* Fix: the generated `redact` of a boxed oneof redacts message members through their adapter, and keeps the other members. Before, it cleared the whole oneof (#3774)
* Fix: a string default that ends with a newline keeps it. Before, `"a\n"` became `"a"` (#3821)
* Fix: Moshi and Gson encode and decode `wire.use_array` fields as JSON arrays. `ProtoAdapter.newMessageAdapter` also decodes, redacts and prints these fields like generated code (#3811)

### Swift

* ⚠ Breaking: `UnknownFields` is a struct that keeps all unknown fields in one `Data` value, not a `[UInt32: Data]` typealias. `ExtensibleUnknownFields` is a `Sequence`, not a `Collection`. Dictionary APIs such as indexes, `merge`, `mapValues` and `removeAll` no longer compile on these types. Use `fieldsByTag` to get and set a `[UInt32: Data]`. Decoding many unknown fields uses much less memory. Members of `UnknownFields` now come from the `Wire` module, so with `MemberImportVisibility` on, a file that uses them needs `import Wire`. Debug builds assert that each value holds only complete wire fields with its tag, so test data such as raw text under tag 0 fails the assertion (#3813)
* ⚠ Breaking: the runtime packs proto3 repeated fields by default, and `[packed = false]` on a proto3 repeated field gives unpacked output (#3754)
* Change: merges of repeated message fields in code from older Wire versions have the same work budget as the JVM runtime. Over the budget, decoding throws `ProtoDecoder.Error.invalidStructure`. Generate the code again to remove this cost (#3805)
* Fix: the runtime compiles on Linux (#3762 by [Alex Castillo González][pcbeingused33])
* Fix: map entries decode like protobuf-java and the JVM runtime (#3800)
* Fix: `decodeSizeDelimited` decodes a zero-length element as an empty message and continues. Before, it stopped and dropped every element after it (#3775)
* Fix: decoding JSON into `StructMessage`, `StructValue`, `ListValue` or a recursive generated message throws a `DecodingError` past 65 levels of nesting, the limit of the binary decoder (#3773, #3791)
* Fix: `Duration` and `Timestamp` no longer crash with an arithmetic overflow for extreme values. Values that do not fit in an `Int64` are clamped (#3772)
* Fix: `description` hides redacted fields whose names start or end with `_`. It escapes quotes, backslashes, control characters, Unicode direction controls and the byte order mark in string values (#3778, #3805)
* Fix: generated code compiles for string defaults with `$`, float defaults such as `inf`, `nan` and `1.`, and proto names with a dash or a dot (#3793)
* Fix: required fields with an explicit default compile. JSON always writes required fields, also when they hold the zero value (#3807)
* Fix: generated code writes JSON names that contain `$` or `%` correctly (#3808)
* Fix: generated code compiles for enum constants named `self`, `init`, `Type`, `Protocol` or `Any`. A nested type or a oneof named `Protocol` becomes `Protocol_` (#3812)

Version 7.2.2
---------------------

_2026-11-17_

### Common

* New: `ProtoReader` and `ProtoReader32` accept a `recursionLimit`. It sets the maximum depth of nested messages and groups that the reader decodes. A message nested deeper than the limit fails with an `IOException`. The default stays at 100, as in Google's protobuf runtimes. The new `ProtoReader.DEFAULT_RECURSION_LIMIT` constant holds this value (#3767)

### gRPC

* New: `GrpcClient.Builder.callTimeout` sets the default timeout of each call that the client makes. A call can change or clear it with `GrpcCall.timeout` or `GrpcStreamingCall.timeout` before it executes (#3699)
* Change: the client enforces the timeout and the deadline that are set on `GrpcCall.timeout` and `GrpcStreamingCall.timeout`. Before, the client only sent them in the `grpc-timeout` header, so a server that ignored the header or a stalled connection could keep the call open. The limit applies to the full lifetime of the call, including all the messages of a streaming call. An expired call fails with a `GrpcException` that has `GrpcStatus.DEADLINE_EXCEEDED` (#3699)
* Fix: the `grpc-timeout` header holds the time that remains until the first of the timeout and the deadline expires. Before, the header sent the absolute deadline value as a duration, so a 2-second deadline became about 15 hours. A call with a timeout and a deadline also sent two headers (#3699)

### Swift

* Security: `ProtoReader` releases the unknown-field buffers of a nested message that ends at the wrong offset. Before, each such malformed message leaked memory ([GHSA-w9jg-j89r-wrp7][GHSA-w9jg-j89r-wrp7])

Version 7.2.1
---------------------

_2026-11-12_

### Swift

* Fix: Swift generation adds the `_OneOf` suffix to a oneof enum whose name matches a nested message or enum of the same message. Before, the generated code declared two types with the same name and did not compile (#3761 by [Max Meyers][maxmeyers])

Version 7.2.0
---------------------

_2026-11-10_

### Common

* New: `encodeInTagOrder` option on the `kotlin {}` and `java {}` targets. When it is true, the generated `encode` functions write fields in ascending tag order, so the bytes are the same as protoc. This includes oneof and extension fields. It is false by default, and generated code does not change when it is false. The Gradle plugin rejects `compact` and `encodeInTagOrder` together on a `java {}` target, because compact code encodes by reflection (#3751)
* New: `ProtoAdapter.BYTES` and `ProtoAdapter.STRING` decode a top-level payload that has no length prefix. A gRPC call can use `ProtoAdapter.BYTES` as its response adapter to receive the raw message bytes without decoding them (#3745)
* New: `Schema.protoAdapter` supports map fields. Before, it threw `UnsupportedOperationException` for any message with a map field (#3756)
* Fix: `Schema.protoAdapter` writes `[packed = true]` proto2 fields and proto3 repeated scalars packed, as protoc does. Before, it wrote them unpacked. The descriptor bytes that `SchemaEncoder` and the `wire-reflector` gRPC reflection service return also change when a custom option has a packed field (#3749)
* Fix: the schema enum adapter computes the size of a negative enum value as the 5-byte varint that it writes, as generated enum adapters do. Before, it computed 10 bytes, so a packed field with a negative enum value got a wrong length prefix (#3749)
* Change: the `identity` of a schema enum adapter is now the name of its constant with tag 0, or null if there is none. A map entry without an enum value now decodes to this constant (#3756)
* Fix: generated code and `Schema.protoAdapter` decode `map<K, google.protobuf.NullValue>` entries, and `map<K, google.protobuf.Value>` entries that hold `null_value`. Before, decoding failed with "Map entry with null value" (#3756)
* Fix: decoding ignores a length-delimited payload for a singular numeric, boolean or enum field, as protoc does. Regenerate Java and Kotlin sources to apply this fix to generated adapters (#3740)
* Fix: decoding an empty packed record for a repeated scalar field adds no values. Before, it threw `EOFException`. Regenerate Java and Kotlin sources to apply this fix to generated adapters (#3741)
* Fix: decoding a message field that has the `VARINT`, `FIXED32` or `FIXED64` wire type throws `ProtocolException` instead of `IllegalStateException` (#3739)
* Fix: normalize line terminators in schema paths before Wire writes them into the `// Source:` comment of the `.proto` files it emits (#3735)
* Update the bundled `google/protobuf` well-known type protos to their latest versions (#3747)

### Java

* Fix: generated builder setters accept null elements in repeated and map fields of type `google.protobuf.Value` and `google.protobuf.NullValue`. Before, they threw `NullPointerException`. `build()` still rejects null map keys (#3760)

### Kotlin

* Fix: Kotlin proto3 enums generated with `enumMode = sealed_class` now have a correct `ADAPTER.identity` in any class initialization order. Before, `ADAPTER.identity` could be null when code touched an enum constant before `ADAPTER`. `ProtoAdapter.identity` is now `open` so that the generated adapter can override it (#3755)
* ⚠ Breaking: proto3 sealed enums generated with this version require the matching `wire-runtime` version. With an older runtime, the JVM throws `IncompatibleClassChangeError` when it loads the enum adapter. Proto2 sealed enums and enum class mode do not have this requirement (#3755)
* ⚠ Breaking: Kotlin code generated with this version for fields with `[(wire.use_array) = true]` requires the matching `wire-runtime` version. It calls `com.squareup.wire.internal.beforePossiblyPackedScalar`, which older runtimes do not have, so decoding throws `NoSuchMethodError` (#3741)
* Fix: the generated `fromValue` function follows the per-enum `wire.enum_mode` option. Before, it used the global `enumMode` (#3755)

### Swift

* Fix: `ProtoWriter` writes unknown fields and extensions in ascending tag order. Before, it used dictionary order, so a message with two or more unknown tags encoded to different bytes on each launch (#3750)
* Fix: Swift generation with a module manifest no longer fails with "Missing a zero value" when a proto3 message uses an enum from another module (#3736 by [Matt Van Horn][mvanhorn])

Version 7.1.2
---------------------

_2026-10-27_

### Common

* Security: normalize line terminators in schema paths before emitting Java, Kotlin, and Swift source comments. This prevents source injection in Kotlin and Swift output. Regenerate affected sources with the updated compiler, then rebuild and redistribute affected artifacts ([GHSA-r593-m628-69hh][GHSA-r593-m628-69hh])

### Kotlin

* Security: bound packed-field collection allocation hints to payload bytes already buffered. This prevents excessive allocation from truncated streamed messages. Upgrade the runtime to protect existing generated adapters; source regeneration is not required ([GHSA-568c-w3hc-p2v4][GHSA-568c-w3hc-p2v4])

Version 7.1.1
---------------------

_2026-10-27_

### Kotlin

* Fix: redact nested message values inside sealed `oneof` fields when calling `ProtoAdapter.redact()`. Regenerate Kotlin sources to apply this fix (#3734)
* Change: in a sealed `oneof` that has a redacted option, `ProtoAdapter.redact()` now clears only the redacted options. Before, it cleared the whole `oneof`. It redacts a message option field by field and keeps a scalar or enum option as it is. Mark an option `redacted` if its value must not appear in redacted messages (#3734)

### Swift

* Security: reject truncated nested messages before changing `ProtoReader` state or advancing its frame stack. Error cleanup now visits only initialized frames, preventing crashes or corruption of retained messages ([GHSA-f4vm-4gr7-vrcg][GHSA-f4vm-4gr7-vrcg])

Version 7.1.0
---------------------

_2026-09-28_

### Common

* Fix: reject `null` elements inside repeated fields when decoding JSON, as the ProtoJSON spec
  requires. Moshi throws `JsonDataException` and Gson throws `JsonSyntaxException`, and the message
  names the field. Before, decoding crashed with a raw `IllegalArgumentException` that did not
  explain the rule (#3727)

### Swift

* Security: `ProtoReader` read primitives now throw `ProtoDecoder.Error.invalidStructure` when the
  wire type of the current field does not match the type being read, instead of aborting the
  process with an uncatchable assertion. A `do`/`catch` around `ProtoDecoder.decode` can now handle
  crafted payloads that put a known field number under a different wire type (#3731,
  [GHSA-35ch-cghp-x9g6][GHSA-35ch-cghp-x9g6])

Version 7.0.4
---------------------

_2026-09-25_

### Swift

* Security: Enforce the recursion limit on nested groups in the Swift runtime, so crafted protobuf
  payloads throw `ProtoDecoder.Error.recursionLimitExceeded` instead of overflowing the stack and
  aborting the process (#3723, [GHSA-jmh4-c43f-w43x][GHSA-jmh4-c43f-w43x])
* Fix: an unrecognized enum value no longer overwrites an earlier recognized value of the same
  field, or an earlier decoded `oneof` case, in generated Swift decode. The unrecognized value is
  still kept in unknown fields (#3725 by [Ulugbek Kahramonov][bek-kah])

Version 7.0.3
---------------------

_2026-09-16_

### Common

* Fix: validate the value of the `java_package` and `wire.wire_package` options before emitting it into generated code. Wire emits the value as written, so a value that cannot be a package name produced generated code that did not match the intent of the option. Wire now rejects such a value with an error naming the option, the proto file, and the character at fault. Builds that relied on a package option value carrying `;`, `{`, `}`, `(`, `)`, `/`, `*`, `"`, `\`, whitespace or a control character will now fail (#3718)

Version 7.0.1
---------------------

_2026-09-10_

### Common

* Reverted KotlinPoet 2.4.0 to 2.3.0 as it was pulling Kotlin 2.4 in `wire-schema` (#3716)

Version 7.0.0
---------------------

_2026-09-10_

### Common

* Update the bundled `google/protobuf/descriptor.proto` and `google/protobuf/struct.proto` runtime
  protos to their latest versions (#3713)

Version 7.0.0-RC01
---------------------

_2026-09-03_

### Common

* New: add `wasmJs` and `wasmWasi` targets to `wire-grpc-client` (#3696)

### Gradle plugin

* Fix: generate protos into commonMain again for Kotlin multiplatform projects with an Android target (#3688)

### Kotlin

* Fix: keep generated Kotlin code warning-free under Kotlin 2.1's extra compiler warnings (#3704)

### Swift

* Fix: preserve unknown singular enum values in unknown fields (#3708 by [Logan Blevins][loganblevins])

Version 7.0.0-alpha09
---------------------

_2026-08-25_

### Gradle plugin

* Revert Kotlin to 2.3.21 and pin the JVM module name (#3693)

Version 7.0.0-alpha08
---------------------

_2026-08-24_

### Gradle plugin

* Bump to Kotlin to 2.4.10 (#3681)

### Kotlin

* Fix: Decode oneofs in constant size per field in Kotlin (#3691)

Version 6.4.7
---------------------

_2026-08-24_

### Common

* Fix: parse an option name component that is followed by a parenthesized extension, such as
  protovalidate's `[(buf.validate.field).string.(buf.validate.predefined) = true]` (#3673 by
  [Thomas Manninger][tmanninger])

Version 6.4.6
---------------------

_2026-08-18_

### Gradle plugin

* Register generated Kotlin sources with Kotlin 2.3's `generatedKotlin` API when available (#3573)

Version 7.0.0-alpha07
---------------------

_2026-08-18_

### Common

* Fix: parse an option name component that is followed by a parenthesized extension, such as
  protovalidate's `[(buf.validate.field).string.(buf.validate.predefined) = true]` (#3673 by
  [Thomas Manninger][tmanninger])

### Gradle plugin

* Fix: register generated sources for third-party `WireOutput` subclasses instead of failing with
  "Wire output ... is not supported". This restores the Wire 6 behavior for plugins that add their
  own outputs (#3663)
* Fix: do not register generated sources via Kotlin 2.3's `generatedKotlin` on projects that apply
  KSP. KSP does not see that source directory set, so symbol processors missed Wire's generated
  sources, and KSP tasks lost their task dependency on the Wire task. Wire falls back to
  `kotlin.srcDir()` on such projects (#3665)

### Kotlin

* Fix: escape a oneof named with a Kotlin keyword in the generated `toString()` (#3675)

### Swift

* New: generate `fieldNumber_<name>` and `fieldEncoding_<name>` constants for extension fields, on
  the extended type. They let consumers call `parseUnknownField` and `setUnknownField` without
  hard-coding field numbers. `ProtoIntEncoding` is now `Sendable` so that these constants compile
  under strict concurrency checking (#3676)

Version 7.0.0-alpha06
---------------------

_2026-07-21_

* the Wire Gradle plugin doesn't transitively apply the Kotlin Gradle plugin anymore. (#3661)

Version 7.0.0-alpha05
---------------------

_2026-07-15_

### Common

* Security: Refuse to write generated files outside the configured output directory. Without this
  check, a package option controlled by proto input (such as `java_package`, `kotlin_package`, or
  `wire_package`) resolving to an absolute path or traversing upward with `..` could overwrite
  arbitrary files on the build host (#3657)
* New: Support `google.protobuf.FieldMask` (#3644, #3645, #3646, #3647, #3648, #3649, #3650,
  #3651, #3652, #3654, #3656). Fields of this type map to the new `com.squareup.wire.FieldMask`
  class and are encoded with `ProtoAdapter.FIELD_MASK`. JSON uses the spec's string encoding
  (`"user.displayName,photo"`), including when a field mask is packed in a `google.protobuf.Any`.
  `ProtoAdapter.FIELD_MASK` is registered by default in `WireJsonAdapterFactory` and
  `WireTypeAdapterFactory` for use with `AnyMessage`. If your build previously supplied its own
  `google/protobuf/field_mask.proto`, Wire's bundled copy now takes precedence: the `FieldMask`
  message class is no longer generated, fields reference `com.squareup.wire.FieldMask` instead,
  `Schema.protoAdapter(...)` decodes such fields to `FieldMask` instances instead of maps, and
  JSON switches from an object to the specification's string encoding.
* New: `AnyMessage.pack(adapter, value)` packs values whose adapters aren't generated message
  adapters, such as `ProtoAdapter.FIELD_MASK` (#3648).
* Behavior change: `ProtoAdapter.newMessageAdapter(Class)`, `Schema.protoAdapter(...)`, and the
  moshi/gson runtime adapters now merge duplicated occurrences of a singular message field per the
  protobuf specification, instead of keeping only the last occurrence (#3652, #3656). This includes
  fields of well-known types that map to platform types, such as `google.protobuf.Duration` and the
  wrapper types, and repeated occurrences of the same message member of a oneof. Generated
  Java/Kotlin code already behaved this way for singular message fields, and now also merges
  repeated occurrences of the same oneof message member (#3656).

### Swift

* New: Support `google.protobuf.FieldMask` via the new `FieldMask` struct, with proto and Codable
  (JSON) encodings (#3645, #3646, #3650, #3652). `AnyMessage` values whose type URL is
  `type.googleapis.com/google.protobuf.FieldMask` now use the specification's string encoding for
  their JSON `value` instead of base64 data.
* Behavior change: generated code now merges duplicated occurrences of a singular message field
  per the protobuf specification, instead of keeping only the last occurrence (#3652, #3656). This
  matches generated Java/Kotlin code, and also applies to repeated occurrences of the same message
  member of a oneof. The new `ProtoReader.decode(_:mergingInto:)` implements the merge, and proto2
  required-field validation is deferred until all occurrences are merged.

Version 7.0.0-alpha04
---------------------

_2026-06-29_

### Common

* Security: Validate scalar and enum literals in default values and options during schema linking,
  preventing invalid literals from being emitted into generated code (#3633)
* Security: Reject oversized lengths and fixed-width values that exceed the current reader limit in
  Java/Kotlin and Swift runtimes (#3635, [GHSA-9rm7-3qhh-h2mc][GHSA-9rm7-3qhh-h2mc] reported by
  Ta Duc Thien and Duc Anh Nguyen)

### Gradle plugin

* Fix generated Kotlin source registration in Android projects so KSP can see sources that import
  Wire types (#3611)

### Java

* Security: Escape Java Unicode escapes in generated Javadocs, preventing injected source from
  being hidden inside comments (#3622)
* Fix naming collisions when generated message types are named `Builder` or have nested message
  types named `Builder` (#3639 by [Eyüp Can Akman][eyupcanakman])

### Kotlin

* Add accessor properties for sealed-class oneof values (#3594)
* Set redacted proto3 enum fields to their identity value instead of `null` (#3610)
* Fix naming collisions when generated message types are named `Builder` or have nested message
  types named `Builder` (#3639 by [Eyüp Can Akman][eyupcanakman])
* Remove trailing spaces in generated Kotlin types (#3599)

### Swift

* Security: Reject negative lengths when skipping groups in Swift, so crafted protobuf payloads
  throw `ProtocolException` instead of unchecked runtime exceptions (#3616,
  [GHSA-86wm-r4c5-2rc9][GHSA-86wm-r4c5-2rc9], reported by [tonghuaroot][tonghuaroot])
* Fix generated Swift proto3 singular extension accessors to be optional (#3629)

Version 6.4.5
---------------------

_2026-06-29_

### Common

* Security: Reject oversized lengths and fixed-width values that exceed the current reader limit in
  Java/Kotlin and Swift runtimes (#3635, [GHSA-9rm7-3qhh-h2mc][GHSA-9rm7-3qhh-h2mc] reported by
  Ta Duc Thien and Duc Anh Nguyen)

Version 6.4.4
---------------------

_2026-06-23_

### Common

* Security: Reject negative lengths when skipping groups in Swift, so crafted protobuf payloads
  throw `ProtocolException` instead of unchecked runtime exceptions (#3616,
  [GHSA-86wm-r4c5-2rc9][GHSA-86wm-r4c5-2rc9], reported by [tonghuaroot][tonghuaroot])

Version 6.4.0
---------------------

_2026-05-15_

### Common

* Security: Escape comment delimiters in generated documentation for Java, Kotlin, and Swift,
  preventing malicious proto documentation from injecting source code into generated files (#3600)

Version 7.0.0-alpha03
---------------------

_2026-05-14_

### Common

* Security: Reject negative lengths when skipping groups in Java/Kotlin, so crafted protobuf
  payloads throw `ProtocolException` instead of unchecked runtime exceptions (#3597,
  [GHSA-7xpr-hc2w-34m9][GHSA-7xpr-hc2w-34m9], reported by [TrekLaps][TrekLaps])

Version 6.3.0
---------------------

_2026-05-13_

### Common

* Security: Reject negative lengths when skipping groups, so crafted protobuf payloads throw
  `ProtocolException` instead of unchecked runtime exceptions (#3597,
  [GHSA-7xpr-hc2w-34m9][GHSA-7xpr-hc2w-34m9], reported by [TrekLaps][TrekLaps])

Version 7.0.0-alpha02
---------------------

_2026-05-11_

### Kotlin

* ⚠ Breaking: CamelCase for generated oneof's as sealed classes (#3592)

Version 7.0.0-alpha01
---------------------

_2026-05-06_

### Common

* ⚠ Breaking: Correctly merge singular embedded message fields when the same field appears multiple
  times on the wire (#3538)
  Previously, the last value would have won.
* Fix parsing of trailing comments on Windows (#2908)
* Avoid mixed path separators in `Location` (#3576)

### Gradle plugin

* ⚠ Breaking: Gradle plugin now requires Gradle 8.2+.
* ⚠ Breaking: Expose Wire extension and output configuration as Gradle `Property`,
  `ListProperty`, and `MapProperty` values so the DSL can use provider-backed configuration
  (#3570, #3582 by [Stephen Edwards][steve-the-edwards])
  In Kotlin DSL, migrate provider-backed output and custom target assignments to `set(...)`.

  ```kotlin
  // Before.
  wire {
    protoLibrary = true

    kotlin {
      out = "$buildDir/generated/wire"
    }

    custom {
      includes = listOf("com.example.pizza.*")
      excludes = listOf("com.example.sales.*")
      exclusive = false
      options = mapOf("mode" to "lite")
      schemaHandlerFactoryClass = "com.example.CustomSchemaHandlerFactory"
    }
  }

  // After.
  wire {
    protoLibrary.set(true)

    kotlin {
      out.set(layout.buildDirectory.dir("generated/wire").map { it.asFile.path })
    }

    custom {
      includes.set(listOf("com.example.pizza.*"))
      excludes.set(listOf("com.example.sales.*"))
      exclusive.set(false)
      options.set(mapOf("mode" to "lite"))
      schemaHandlerFactoryClass.set("com.example.CustomSchemaHandlerFactory")
    }
  }
  ```

* Register generated Kotlin sources with Kotlin 2.3's `generatedKotlin` API when available
  (#3573)
* Avoid duplicate generated sources in Android Kotlin source release jars (#3566)

### Kotlin

* Add `oneofMode` for Kotlin oneof generation (#3581)
  The supported options are:

  * `flat`: the default. Generate each oneof field as a separate nullable property on the message
    class, honoring `boxOneOfsMinSize`.
  * `boxed`: generate every oneof as boxed `OneOf` values, as if `boxOneOfsMinSize = 1`.
  * `sealed_class`: generate one nullable property of a nested sealed class type, with one data
    class subtype per oneof field.

### Swift

* Support Swift 6 source compatibility (#3232)

### Dependencies

* Update Gradle to 9.5.0 and Android Gradle Plugin to 9.2.1.
* Update Kotlin to 2.3.21, KotlinPoet to 2.3.0, JavaPoet to 0.15.0 and Gson to 2.14.0.

Version 6.2.0
---------------------

_2026-03-27

### Common

* Fix NPE in `Options.retainAll` when map option entry omits value (#3536 by [Joe Hansche][jhansche])

Version 6.1.0
---------------------

_2026-03-24_

### Common

* Validate Timestamp during serialization that values are within spec's range (#3550)
* Read quoted string when expecting an import (#3554)

### Gradle plugin

* Don't override proto target when `protoLibrary` is true (#3549)

### Swift

* Add `google.protobuf.Struct` support to Swift runtime (#3544 by [Alan Zhang][alanjzhang])

Version 6.0.0
---------------------

_2026-03-13_

### Common

* Correctly decode packed zero length uint (#3529)
* Support for multi-line type definition (#3535 by [Joe Hansche][jhansche])

### Kotlin

* Removed `!!` on some non-nullable fields. Should reduce warnings (#3533 by [Alexandre Leblanc][mrtryhard])

### Gradle plugin

* Bumped to Gradle `9.3`.
* Okio to `3.17.0`.

Version 5.5.1
---------------------

_2026-03-05_

### Kotlin

* Add option to avoid making immutable copies for Kotlin generations (#3513 by [Jeff Gulbronson][JGulbronson])
  If set to false, Wire will not use immutable copies for repeated or map fields.

```kotlin
wire {
  kotlin {
    makeImmutableCopies = false
  }
}
 ```

Version 6.0.0-alpha03
---------------------

_2026-03-03_

### Common

* Fix support for big tag values (#3509 by [xi0yu][xi0yu])

### Kotlin

* Add option to avoid making immutable copies for Kotlin generations (#3513 by [Jeff Gulbronson][JGulbronson])
  If set to false, Wire will not use immutable copies for repeated or map fields.

```kotlin
wire {
  kotlin {
    makeImmutableCopies = false
  }
}
 ```

### Swift

* Memory management fixes (#3514 by [Jamie Quadri][jamieQ])

### JSON

* Add `preservingProtoFieldNames` option (#3521 by [Jacob P][jdbp-classpass])
  For JSON serialisation with either Moshi or Gson, you can set `preservingProtoFieldNames` to true
  when instantiating `WireJsonAdapterFactory` or `WireTypeAdapterFactory` respectively, if you want
  to keep the field names unchanged from their protobuf schema definition.

Version 6.0.0-alpha02
---------------------

_2026-01-26_

### Gradle plugin

* Refactor to Factory pattern and use modern Android Variant API (#3503 by [Omar Ismail][omarismail94])
* Migrate to new Android Gradle Plugin DSL (#3504 by [Omar Ismail][omarismail94])
* Ensure compatibility with older Kotlin consumers (#3505 by [Omar Ismail][omarismail94])

Version 5.5.0
---------------------

_2026-01-12_

### Common

* Escape quoted strings when printing option values (#3433)

Version 6.0.0-alpha01
---------------------

_2025-10-23_

### Gradle plugin

* Breaking: the Wire Gradle plugin doesn't transitively apply the Kotlin Gradle plugin anymore. You'll have to manually add it if your project requires it and didn't explicitly apply until now. (#3375)

### Common

* `SchemaHandler.Context` has now access to the full schema, before partitioning. (#3422 by [Dimitris Koutsogiorgas][dnkoutso])
* Escape quoted strings when printing option values (#3433)
* Best effort to store unknown repeated enums in JSON (#3434)
* Improve ProtocolException's message (#3439)

### Swift

* Delete redundant proto3 enum check for default value (#3421 by [Dimitris Koutsogiorgas][dnkoutso])
* Fix edge case for disambiguating messages with same name (#3443 by [Dimitris Koutsogiorgas][dnkoutso])

Version 5.4.0
---------------------

_2025-09-02_

### Gradle plugin

* Support `android.builtInKotlin=true` and experimental plugin (#3367 by [Omar Ismail][omarismail94])

Version 5.3.11
---------------------

_2025-08-18_

### Swift

* Fix a naming collision if a oneof is called `container` (#3364 by [John Szumski][jszumski])

Version 5.3.10
---------------------

_2025-08-13_

### Swift

* Breaking: revert "mark generated enums with `@objc`" (#3361 by [Dimitris Koutsogiorgas][dnkoutso])

Version 5.3.8 / 5.3.9
---------------------

_2025-08-08_

### Swift

* Fix edge case for oneof field named `self` (#3360 by [Dimitris Koutsogiorgas][dnkoutso])

Version 5.3.7
---------------------

_2025-08-07_

### Swift

* Correctly disambiguate types that exist across multiple modules (#3358 by [Dimitris Koutsogiorgas][dnkoutso])
* Improve performance of topological sort algorithm for partitions (#3359 by [Dimitris Koutsogiorgas][dnkoutso])

Version 5.3.6
---------------------

_2025-08-05_

### CLI

* New CLI option `--ignore_unused_roots_and_prunes` (#3354)

### JVM

* Fix: Handle negative hexadecimal in default values (#3355)
* Optimization: Avoid copying of repeated and map types when mutableTypes are being used (#3352 by [Rahul Ravikumar][tikurahul])

### Swift

* Fix: Properly disambiguate OneOf enum if it has the same name as enclosing type (#3350 by [Dimitris Koutsogiorgas][dnkoutso])

Version 5.3.5
---------------------

_2025-07-09_

### gRPC Client

* Fix: use correct class loader for clients and builder (#3347 by [Stuart Douglas][stuartwdouglas])

Version 5.3.4
---------------------

_2025-07-08_

### Common

* In-development snapshots are now published to the Central Portal Snapshots repository at https://central.sonatype.com/repository/maven-snapshots/.

### Wire Compiler

* Add Kotlin enum mode as a compiler arg (#3339 by [Justin Bisignano][JustinBis])

### Swift

* Mark generated enums with @objc (#3190 by [Dimitris Koutsogiorgas][dnkoutso])

Version 5.3.3
---------------------

_2025-06-05_

### Gradle plugin

* Support for Gradle `14.1` which fixed a bug (#3303) introduced in Wire `5.3.0` when we removed internal Gradle APIs (#3293)

Version 5.3.2
---------------------

_2025-06-03_

### Common

* Adding wasm target to wire runtime (#3304 by [Michael Pawliszyn][mpawliszyn])
* Fix crash when inlined option map values have multiple fields (#3314 by [Tejas Gupta][tejasna])

### Gradle plugin

* Update InputLocation to be more cache-friendly (#3313 by [Kartikaya Gupta][staktrace])

### Java

* Include oneOfs in `constructorTakesAllFields()` and fix null check in `generateOptionType` (#3310 by [Bruno Freitas][brunofrts])

Version 5.3.1
---------------------

_2025-03-05_

### Gradle plugin

* Better remote cache support (#3295)
* Avoid eagerly resolving the configuration (#3302 by [Kartikaya Gupta][staktrace])

Version 5.3.0
---------------------

_2025-02-14_

### Common

* Add support for weak imports in ProtoParser and ProtoFileElement (#3247 by [paul35621][paul35621])
* Add Gradle and CLI options to load the protobuf schema exhaustively (#3254 by [Damian Wieczorek][damianw])

### Swift

* Fix conformance to ProtoMessage for heap allocated protos (#3260 by [Dimitris Koutsogiorgas][dnkoutso])

### Gradle plugin

* Removed usage of internal Gradle APIs in the Wire Gradle plugin which were crashing in Gradle `8.13`.

Version 5.2.1
---------------------

_2025-01-07_

### JVM generation

* Fix support for mutable messages in Wire's Kotlin Generator. (#3233 by [Rahul Ravikumar][tikurahul])

Version 5.2.0
---------------------

_2025-01-06_

### Common

* Enforce recursion limit when parsing nested groups. (#3119)

### CLI `wire-compiler`

* It is now possible to set multiple targets. (#3106 & #3107)
* The option `opaque_types` introduced in `4.9.2` for the Wire Gradle plugin is now available on CLI. (#3147)

### JVM generation

* [KotlinPoet has been updated to `2.0.0`](https://square.github.io/kotlinpoet/changelog/#version-200) which dramatically changes how generated Kotlin files are wrapped. This is neither a source nor a binary breaking changes.
* A new `@WireEnclosingType` annotation is now applied to generated types so R8 doesn't prune too much. (#3123)
* Split the redact method into chunks when a type has more than 100 fields to avoid compilation error. (#3214 by [Damian Wieczorek][damianw])
* Add support for mutable messages in Wire's Kotlin Generator. (#3217 by [Rahul Ravikumar][tikurahul])
  * You can opt-in by adding `mutableTypes = true` on your Kotlin target. This is unsafe and we do not recommend that you use it unless you have a sound use-case for it.
* Wire is now using Palantir's JavaPoet instead of Square's JavaPoet.

### Swift

* Fix buffer overflow and data corruption when a type has more than 5 layers of nesting (#3203 by [Eric Amorde][amorde])

Version 4.9.11
---------------------

_2024-10-09_

### Common

* Fix Gradle project isolation issue when reading a property (#3078 by [Aurimas][liutikas])

Version 5.1.0
---------------------

_2024-09-11_

### Common

* Support for Kotlin `2.0.20`. (#3093)
* `srcDir(String)` has been undeprecated. (#3039)
* Some loggings now happen at the debug level, instead of info. (#3041)
* Remove some unactionable warnings on Kotlin/JS (#3047)
* Propagate the deprecated flag on EnumType after pruning by wire-gradle-plugin (#3076 by [Aaron Edwards][aaron-edwards])
* Introduce `ProtoReader32`, a specialization for Kotlin/JS (#3077)
    This is an alternative to `ProtoReader`, which uses `Long` as a cursor. It originates as an optimization for Kotlin/JS, where `Long` cursors are prohibitively expensive.
* Fix Gradle project isolation issue when reading a property (#3078 by [Aurimas][liutikas])
* Change the recursion limit to match grpc's default (#3091)

### Kotlin

* New enum option `enum_mode` to take precedence over the `enumMode` option added in `5.0.0-alpha02`. Use this if you want to migrate your enums granularly. (#2993)
* Don't throw if reading trailers fail (#3087)

### Swift

* Avoid crash when parsing an empty repeated `[packed=true]` for fixed-length types. (#3044 by [Sasha Weiss][sashaweiss-signal])

Version 5.0.0
---------------------

_2024-07-15_

### Common

* Prevent conflicts for options of different types but with similar names (#3005)
* Support all Gradle entries for file collections (#2946)
  * `srcDir(String)` has been deprecated in favor of `srcDir(Any)` which better leverages Gradle to
  handle dependencies.

Version 5.0.0-alpha04
---------------------

_2024-06-21_

### Common

* Don't crash with inlined map options (#2997)

### Swift

* Escape `error` names in some cases (#2999 by [Adam Lickel][lickel])

Version 5.0.0-alpha03
---------------------

_2024-06-19_

### JSON

* A performance degradation in JSON serialization was added in the previous `5.0.0` alphas. This
  change has been reverted.

Version 5.0.0-alpha02
---------------------

_2024-06-17_

### Common

* ⚠ Paths and Definitions are properly claims by a SchemaHandler only when it generated something (#2943)
* No eager source access on Task for the Wire Gradle plugin (#2923)
* Fix the UTF-32 BOM in SchemaLoader (#2937 by [Endeavour233][Endeavour233])
* Add support for parsing extensionRangeOptions (#2966)

### Kotlin

* expose the grpc url when converting Response to GrpcException (#2920 by [Travis Johnson][traviscj])
* Support very long field names with builders (#2959)
* New `enumMode` option added to Kotlin targets in order to generate enum types as sealed classes.
  Its value can be either `enum_class` (default value) or `sealed_class`. `enum_class` will generate
  enum types as Kotlin enum classes, which is the current behavior. `sealed_class` will generate enum
  types as Kotlin sealed classes, generated each constant of the enum type as data objects. On top of
  those constants, the sealed class will contain a `Unrecognized` data class which will contain the
  real decoded value for this enum if the runtime didn't have any constant matching it. This is the
  analogue feature of protoc generating a `UNRECOGNIZED(-1)` constant for enums on proto3. Note
  however that Wire doesn't limit this option to proto3 enums, this can be used for proto2 enums
  too.

  ```kotlin
  wire {
    kotlin {
      enumMode = "sealed_class"
    }
  }
  ```

  Switching to generating sealed class for enums can break the call-site for your consumers. In
  order to allow gradual migration of enum generation from/to sealed classes, a Protobuf enum option
  has also been created. This, when set in the `.proto` file, takes precedence over the global enum
  mode.

  ```protobuf
  import "wire/extensions.proto";

  enum Period {
    option (wire.enum_mode) = "sealed_class"; // or `enum_class`.
    CRETACEOUS = 1;
    JURASSIC = 2;
    TRIASSIC = 3;
  }
  ```

Version 5.0.0-alpha01
---------------------

_2024-04-16_

### Common

* ⚠ Reject unused prunes and roots by default (#2846)
    This behavior used to be opt-in, now it’s opt-out. You can opt out with `rejectUnusedRootsOrPrunes = false`
    in your `wire { }` block.
* ⚠ Remove deprecated `SchemaHandler#create` method (#2851)
    Override the other method `create(includes, excludes, exclusive, outDirectory, options): SchemaHandler` instead if you were not already doing it.
* ⚠ Adding a project dependency via `srcJar` used to work but not anymore. Use `srcProject(":my-project")` instead.
* Don't warn about an unused emitting rule, when that rule is '*' (#2829)
* The internal of our Wire Gradle plugin has been refactored where behavior changes should not be
    expected. If you see anything different, please [let us know](https://github.com/square/wire/issues).
* Allow custom options to be passed in WireCompiler (#2909)

### Kotlin

* Propagates Request timeout as grpc-timeout (#2840 by [Francisco Rojas][frojasg])
* Don't override RealGrpcCall.timeout when it's manually set (#2893 by [Jeff Gulbronson][JGulbronson])
* Publish the gRPC Dispatcher (#2872)
    A new helper class [GrpcDispatcher](https://github.com/square/wire/blob/master/wire-grpc-mockwebserver/src/main/java/com/squareup/wire/mockwebserver/GrpcDispatcher.kt#L64) for gRPC testing is available under `com.squareup.wire:wire-grpc-mockwebserver`.
    Note that it does not support streaming calls. If you want to contribute, please do!

### Swift

* ⚠ Refactored how extensions are emitted and provides a new API to get/set extension fields.
    Due to the refactor above, Codable fields that are defined in extensions will now break as part of this change.
    All done by [Dimitris Koutsogiorgas][dnkoutso] and [Adam Lickel][lickel]!

### wire-grpc-server

* ⚠ `wire-grpc-server` has been moved into its own repo: https://github.com/square/wire-grpc-server.
    If you were using it, you can see how migration is to happen by checking these [instructions](https://github.com/square/wire/blob/master/docs/wire_grpc.md#wire-grpc-server).

### Version bumps

* kotlin -> `1.9.23`
* kotlinpoet -> `1.16.0`
* okhttp -> `5.0.0-alpha.12`
* okio -> `3.9.0`

Version 4.9.9
-------------

_2024-04-02_

### Common

* Backport JSON serialization for Android SDK below 26 (#2881 by [Damian Wieczorek][damianw])

Version 4.9.8
-------------

_2024-03-18_

### Common

* Retain imports for types used in maps (#2864)

Version 4.9.7
-------------

_2024-02-12_

### Common

* Support all struct types for JSON encoding (#2824 by [Arnaud Frugier][quanturium])

Version 4.9.6
-------------

_2024-02-02_

### Common

* Add public dependencies when encoding the schema (#2801 by [Michael Peyper][mpeyper])

### Kotlin

* Fix RealGrpcCall timeout (#2816 by [Jeff Gulbronson][JGulbronson])

Version 4.9.5
-------------

_2024-01-27_

### Common

* Fix over pruning imports when only option types are being extended in a file (#2800 by [Michael Peyper][mpeyper])

Version 4.9.4
-------------

_2024-01-26_

### Common

* Added `linuxArm64` target to wire-runtime module (#2733 by [Shay Oinif][ShayOinif])
* Add `ProtoReader` API for length-delimited stream reads (#2747 by [Jake Wharton][JakeWharton])
  * You can now call `ProtoReader#nextLengthDelimited` to read and return the length of the next message in a length-delimited stream.
* Ensure `ConsoleWireLogger` does not print anything if in quiet mode (#2754 by [Dimitris Koutsogiorgas][dnkoutso])
* Provide a built in public `EmptyWireLoggerFactory` class (#2776 by [Dimitris Koutsogiorgas][dnkoutso])
* Stop logging includes and excludes (#2777)
* Implement equals/hash for Duration and Instant on native and JS (#2781)
* Prune imports no longer used by retained entities in the schema (#2797 by [Michael Peyper][mpeyper])

### Kotlin

* Generate Grpc `SERVICE_NAME` as const (#2773 by [Marius Volkhart][MariusVolkhart])
* Use `%N` in `KotlinGenerator` to ensure names are escaped (#2784 by [Egor Andreevich][Egorand])
* Add `escapeKotlinKeywords` parameter to Kotlin target (#2785 by [Egor Andreevich][Egorand])
  * You can now set `escapeKotlinKeywords = true` within our `kotlin {}` targets to escape Kotlin keywords with backticks rather than having them suffixed with an `_`.
* Don't retransmit a `PipeDuplexRequestBody` (#2791)
  * We had crashes that occurred when OkHttp attempted to retry sending the request body of a gRPC streaming connection.

### Swift

* Remove deprecated cruft (#2721 by [Adam Lickel][lickel])
* Always qualify names for types that conflict with common Swift types (#2764 by [Dimitris Koutsogiorgas][dnkoutso])
* Fix edge case for heap based messages using a redacted description field (#2772 by [Dimitris Koutsogiorgas][dnkoutso])
* Change `unknownFields` type to `[UInt32: Data]` from just `Data`. (#2789 by [Dimitris Koutsogiorgas][dnkoutso])
* Introduce a `ProtoExtensible` protocol that all messages that have been extended conform to. (#2790 by [Dimitris Koutsogiorgas][dnkoutso])

### Announcement

Wire 5.0 is happening soon. This will happen:

* `SchemaHandler.Factory#create()` will be removed. Override its counterpart for painless migration `SchemaHandler.Factory#create(includes: List<String>, excludes: List<String>, exclusive: Boolean, outDirectory: String, options: Map<String, String>)`.
* The module `wire-grpc-server` will be extracted into its own repository: https://github.com/square/wire-grpc-server/
  * Here is how one should migrate: // TODO

Version 4.9.3
-------------

_2023-11-23_

* Breaking: Encoding and decoding of negative `Int32`s was broken in Swift and did not match protobuf spec.
    Negative `Int32`s are now correctly encoded as unsigned `Int64`s. Prior versions of Wire that have
    serialized a proto containing negative `Int32` fields will not be correctly decoded using this
    version onwards.
* Fix: Swift `ProtoDefaulted` was incorrectly applied in cross-module contexts
* Fix: Message's Builder won't break compilation on multiplatform projects.
* Fix: No hanging anymore on gRPC when receiving an unexpected response.

Version 4.9.2
-------------

_2023-11-13_

* New: Opaque types. You can now specify types you want Wire to evaluate as being of type `bytes`.
    On code generation, the fields of such types will be using the platform equivalent of `bytes`,
    like `okio.ByteString` for the JVM. Use this if there's a dependency heavy type which you do
    not use. Note that scalar types cannot be opaqued.
* New: Adds a closure into generate types allowing the creation of an instance via the Kotlin DSL.
* Fix: Don't arbitrarily prune `oneOf` options.
* Change: Swift `Defaulted` has been renamed `CustomDefaulted`
* New: Swift `ProtoDefaulted` property wrapper and `ProtoDefaultedValue` protocol
  * Similar to `CustomDefaulted, this adds as projection of the protocol defined default value
  * This should not take up any additional storage
  * This is attached to optional scalar values and messages with entirely optional values
* New: `ProtoDefaulted` and `CustomDefaulted` include setter support
  * This enables you to do something like `Foo().$bar.$baz += 1`
* Change: Swift `ProtoEnum` types now have a raw value of `Int32`.
  * The runtime and generated code both need to be updated to reflect this.

Version 4.9.1
-------------

_2023-09-26_

* Fix: Missing Swift imports.

Version 4.9.0
-------------

_2023-09-20_

* Fix: Swift generates all Storage properties. This mitigates performance issues with dynamicMemberLookup
* Change: Swift codegen was reordered for readability
* Change: the type of the Wire option `use_array` has been changed from `string` to `bool`, and its tag has changed from 1180 to 1185.
* New: Swift propertyWrapper @CopyOnWrite. @Heap is now deprecated and will be removed in November 2024.
* New: Wildcards are supported when pruning members such as `my.namespace.Type#another.namespace.*`. This is handy if one wants to prune extension fields.
* New: Adds warning when one defines a protoLibrary without source sets, which happens on native and JavaScript platforms.
* New: `project(..)` dependencies are now explicitly limited to the JVM, for otherwise Wire isn't able to pick the correct platform to resolve them.
* New: Wire runtime proto files, such as `google/protobuf/descriptor.proto` or `wire/extensions.proto` will not be emitted anymore when `protoLibrary = true`.
* New: A custom logger can now be configured via the WireCompiler.
* New: `wire-schema`, and `wire-schema-tests` are now available on JavaScript and native platforms.
* Update: Okio to `3.5.0`. All `java.nio` file systems should now be supported when using Wire.
* Update: Kotlin to `1.9.10`, Gradle to `8.x`, and many others to most recent versions.

Version 4.8.1
-------------

_2023-08-17_

* New: Swift messages now have the form `init(REQUIRED FIELDS, (inout Storage) -> Void)`
* New: Swift, the member-wise initializer has been removed by default. It can be re-enabled by defining `WIRE_INCLUDE_MEMBERWISE_INITIALIZER`; however, it will be removed in November 2024. See https://github.com/square/wire/pull/2561 for details
* Fix: Correctly define sources folders vs. resources folders for Wire generated code.
* Fix: Generated `.proto` are correctly added to the built artifact.
* New: All options of KotlinTarget available on CLI.

Version 4.8.0
-------------

_2023-07-21_

* Fix: JSON to Kotlin deserialization is now _really_ bullet-proofed against
  `Class.getDeclaredFields` random ordering.
* Fix: proto3 types (`Duration`, `Struct`, etc) are now supported when doing dynamic serialization.
* Fix: `GrpcStatus` is now serializable which enables `GrpcException` serialization.
* New: `GrpcClient` is now abstract. You can customize how network calls are implemented.
* New: You can now pass an [event listener][event_listener] to receive metric events.
* New: New option for the Wire Gradle plugin. `rejectUnusedRootsOrPrunes = true` will fail the build if
  any roots or prunes are not used when refactoring the schema. This can help discover incorrect
  configurations early and avoid mis-expectations about the built schema.
* New: `OneOf`'s options are now loaded to the schema.
* New: Wire will now fail if it detects a type name collision which can happen if a same file is loaded from different paths.
* New: `wire-schema-tests` is now multiplatform.
* New: `SchemaHandler.Factory` can now receive payload set within the Wire Gradle plugin. Implement
  the method `fun create(includes, excludes, exclusive, outDirectory. options): SchemaHandler` to receive it.
* New: custom targets can now pass custom payloads to their `SchemaHandler.Factory`. The `custom {}`
  takes a map<string, string> to its new field `options`.
* Swift: Default values are now generated via a `Defaulted` property wrapper.
* Swift: Fully-qualify `Foundation.Data` to prevent name collisions with messages named `Data`.
* Move: Some types have been moved from `wire-compiler` to `wire-run`: `WireRun`, `Target`, `DirectedAcyclicGraph`, `PartitionedSchema`.
* Dependency: KotlinPoet has been bumped to `1.14.2`.

Version 4.7.2
-------------

_2023-06-18_

* Swift: Resolve Redactable regression.

Version 4.7.1
-------------

_2023-06-16_

* Swift: Heap types should use `DynamicMemberLookup` for storage.
* Fix: Don't drop the wire_package in a `protoPath`.
* Fix: Normalize conflict strategy for boxed `oneof` field names.
* Fix: Support all the scalar types in `SchemaEncoder`.

Version 4.7.0
-------------

_2023-05-24_

* New: Add a dry run option. If enabled, the compiler will just emit the names of the source files that would be
  otherwise * generated to stdout. You can use the flag `--dry_run` with the Wire compiler or define the option with
  Gradle as the following:

  ```kotlin
  wire {
    dryRun = true
  }
  ```
* Fix: Correctly set task dependencies on `processResources` if `protoLibrary` is set to true.
* Fix: If a valid grpc-status header is present, raise a GrpcException rather than an IOException.

Version 4.6.2
-------------

_2023-05-11_

* Fix: Explicitly adds `jvm` variants of multiplatform artifacts into the BOM.
* Fix: Produce Descriptors for messages without fields after pruning.

Version 4.6.1
-------------

_2023-05-10_

* Fix: Handle length-prefixed messages of length 0.
* Swift: Bump to `1.5`.

Version 4.6.0
-------------

_2023-05-01_

* Fix: the version `4.5.6` had a breaking change which has been reverted in `4.6.0` without losing
  any functionality.
* Update `descriptor.proto` from the `7dbe742` version of `protocolbuffers/protobuf`.

Version 4.5.6 (Note that this holds a breaking change, update directly to `4.6.0` to avoid it.)
-------------

_2023-04-25_

* Fix: JSON serialization is now bullet-proofed against `Class.getDeclaredFields` random ordering.
* Perf: Add option `wire.use_array` to use primitive arrays for packed scalars. This should improve
  performances as it avoids autoboxing on the JVM. It will use the appropriate array type, for
  example `repeated float` would be represented as a `FloatArray`.

Version 4.5.5
-------------

_2023-04-12_

* Perf: Optimize packed scalar list sizes in initial allocation.

Version 4.5.4
-------------

_2023-03-31_

* Kotlin: bump to `1.8.20`.

Version 4.5.3
-------------

_2023-03-23_

* Swift: fix proto3 messages not always omitting fields with default values.
* Multiplatform: Builders and their methods are now generated if the configuration requires it.
* Multiplatform: No more duplicate generations, or wrong tasks naming. Task dependencies are fixed.
* Multiplatform: Added `mingwX64` target.
* Kotlin: bump to `1.8.20RC`.

Version 4.5.2
-------------

_2023-03-06_

* Fix: Use `rawType`'s classloader when accessing `ProtoAdapter`s.
* gRPC: Decode `grpc-status-details-bin` and add it to `GrpcException`.
* Swift: Fix base64url decoding when string length is a multiple of 4.
* JSON: Support deserialization of proto3 default param when absent.

Version 4.5.1
-------------

_2023-02-11_

* Fix swift Copy-on-Write behavior.
* Support deserialization of camelCased fields in proto2.

Version 4.5.0
-------------

_2023-02-02_

* Add support for `tvOS`.
* Add ability to supply custom schema handler from command line.

### Swift

* Add `Sendable` conformance to all generated types.
* Improved support for Proto3 types such as `Struct`, `Any`, `Duration`, and `Timestamp`.
* `@JsonString` has been deprecated and will be removed in a future release.
* Codable conformance has been completely rewritten and should be much more compliant to the spec.
    * This is a somewhat breaking change and heavily dependent upon the types you were using.
    * Notably: Dictionaries with non-string keys are not forwards compatible with new models.
    * The corrected encoding are not backwards compatible with old models.
    * Encoding fixes:
        * `unknownFields` should never be encoded any more.
        * Don't encode default values by default (configurable).
        * Encode field names in camelCase by default (configurable).
        * Encode Enums as Strings by default (configurable).
        * Maps will now always encode their keys as Strings.
    * Decoding fixes:
        * Data now supports both base64 and base64url binary formats.
        * Enums can now be decoded from either String or UInt32 values.
        * Unknown Enum values can optionally be skipped.
        * Both camelCase and snake_case key names are accepted. camelCase is preferred.

Version 4.4.3
-------------

_2022-10-26_

* Fix: No more NPEs when the building project uses Kotlin `1.7.20`.

Version 4.4.2
-------------

_2022-10-06_

* Fix: Use KotlinProjectExtension to access source sets.
* Fix: Improve support for ZIP artifacts.
* Fix: When set to true, `buildersOnly` will take precedence over `javaInterop` when generating Kotlin.
* Fix: Support nested extensions in a message.

Version 4.4.1
-------------

_2022-08-05_

* New: Check HTTP2 protocol is set for passed client to `GrpcClient`.
* New: Add buildersOnly option for Java and Kotlin target, setting it to true will change the
  visibility of generate types' constructor to non-public.
* Fix: Properly define api dependency for `okio` in `wire-schema`.
* Fix: Sort input locations so they match on all platforms.
* Fix: Avoid NPEs with kotlin `1.7.20` around source sets.
* Update: Bumped KotlinPoet to `1.12.0`.

Version 4.4.0
-------------

_2022-06-07_

* New: Custom schema handlers! Wire lets you now plug in your own logic to deal with the protobuf
    schema the way you want. Check [our documentation][custom-handlers-doc] for details. You can
    also check our [recipe directory][custom-handlers-recipes] for examples.
    Note that this API obsoletes the `CustomHandlerBeta` type Wire had until now.
* New: You can now easily create an in-memory protobuf schema with the new `SchemaBuilder` class.
    This lives in the new `wire-schema-tests` artifact. For usage examples, check the tests in
    [custom handler recipes][custom-handlers-recipes].
* Breaking: the `wire-profiles` artifact has been removed and is now inlined in `wire-schema`.
* Breaking: `CoreLoader` 's `isWireRuntimeProto` methods are now static.
* Breaking: `SchemaLoader` and related classes have been moved from `wire-compiler` to
    `wire-schema`.
* New: Support packed and map fields when converting to/from JSON with Kotlin.
* New: Support typesafe accessors and version catalogs in Wire plugin.
* New: Generate annotations for repeated options.
* New: Allow parsing of `oneof` options.
* New: Support map fields in options.
* New: Add macosArm64 support to the KMP projects supporting mac.
* Fix: Properly deal with maps of scalar types, deserializing missing scala key/value into identity.
* Fix: Fix a crash where ProtoMember was populated with the wrong data.

Version 4.3.0
-------------

_2022-03-24_

* New: reserved tags and names in enum types are now honoured by Wire.
* Fix: `max` keyword is now correctly parsed for enum types.
* Fix: Wire now writes minus double zeros and minus float zeros on proto3.
* Fix: Wire doesn't write google wrappers types' identity values anymore.
* Fix: `CoreLoader` correctly loads `.proto` files present in the resources of the project.
* Fix: Propagate `GrpcExceptions` in `GrpcCalls`.
* Fix: Change `GrpcCall.isCanceled` to honor OkHttp cancellations.

Version 4.2.0
-------------

_2022-02-17_

 * New: Publish a [bill of materials (BOM)][bom] for Wire. Depend on this from Gradle or Maven to
   keep all of your Wire artifacts on the same version, even if they're declared via transitive
   dependencies. You can even omit versions when declaring other Wire dependencies.

    ```kotlin
    dependencies {
      implementation(platform("com.squareup.wire:wire-bom:4.2.0"))
      implementation("com.squareup.wire:wire-compiler")      // No version!
      implementation("com.squareup.wire:wire-gradle-plugin") // No version!
      implementation("com.squareup.wire:wire-grpc-client")   // No version!
      // Etc.
    }
    ```

Version 4.1.1
-------------

_2022-02-15_

 * Fix: Print target name in `ConsoleWireLogger`.
 * Fix: Throw early when field or constant names start with a digit.
 * Update: Bumped SwiftPoet to `1.3.1`.
 * Fix: Wire will not generate annotations for `repeated` options.

Version 4.1.0
-------------

_2022-01-28_

 * New: When using Wire JSON factories, you can now override the proto3 behavior of skipping default
   values when writing JSON. Set `writeIdentityValues` to true for either `WireJsonAdapterFactory`
   or `WireTypeAdapterFactory` to enable it.
 * Breaking: WireLogger methods has been refactored to remove platform dependencies and allow more
   precise callbacks. We might add new methods in the future for better logging still.
 * Removal: The `dry-run` option on `WireCompiler` has been removed.
 * Swift: WireCompiler podspec is now backup by a jar so consumers will not have to locally build it
    on `pod install`.

Version 4.0.1
-------------

_2021-12-07_

 * Fix: Don't fail at compilation when an enum is in a `oneof` for Swift generation.

Version 4.0.0
----------------------

_2021-12-03_

 * New: Add 'nameSuffix' parameter for configuring generated service-class names in Kotlin.
 * New: Define `oneofName` in `@WireField`.
 * New: Enable iosSimulatorArm64 for Kotlin multiplatform.
 * New: Expose the source `.proto` file at `ProtoAdaper.sourceFile`. This is null for built-in types
   and types generated prior to this release.
 * New: Generate Kotlin code whose members match the declaration order of the corresponding `.proto`
   files. In previous releases, generated members were sorted by kind (fields, oneofs), then by
   declaration order. With this update only declaration order is used. **Note that this will change
   the encoded-bytes of these messages.** This change is both forwards and backwards-compatible.
   Identical encoding of equal messages across Wire releases is typical but not guaranteed, and this
   is a rare release that changes that encoding. If you do cryptographic hashes on encoded proto
   messages, you will notice that the hashes are different in this release.
 * New: Option in `SchemaLoader` to exhaustively load imported files. By default we only load what's
   immediately necessary to generate code; this new option loads everything reachable into the
   schema.
 * New: Programmatic API to prune schemas. See `Pruner` in wire-schema.
 * New: SchemaLoader doesn't extend the `Closeable` interface anymore.
 * New: Support `rpcRole = 'none'` in the Gradle plugin to generate neither client nor server code.
 * New: Support for Android variants.
 * New: Support for glob syntax in srcJar includes.
 * New: Support for special float literals.
 * New: Swift support `Timestamp` and `Duration`.
 * New: The Wire plugin requires an output to be set. Before, it would generate Java code by
   default; it will now throw if there are no [output][wire-customizing-output] defined.
 * New: The default value of `emitAppliedOptions` for our Java and Kotlin target is now set to true.
 * New: Wire should build and execute properly on Windows.
 * New: `@WireRpc` has a new `sourceFile` attribute.
 * New: `GrpcClient.Builder.minMessageToCompress()` configures which messages are compressed. This
   will completely disable compression if the size is `Long.MAX_VALUE`. We've seen problems where
   some Golang gRPC servers don't support compression; setting this to `MAX_VALUE` is necessary to
   interop with them.
 * New: `SchemaReflector` is our initial implementation of the
   [gRPC Server Reflection Protocol][reflect]. Note that although we implement the business logic of
   gRPC reflection, we don't offer a gRPC server built into Wire.
 * New: `wire-reflector` bundles gRPC's `reflection.proto` which it is built upon.
 * New: `wire-runtime` exposes a `com.squareup.wire.VERSION` constant reflecting the project version.
 * New: change the Gradle plugin so that (unstable) custom handlers can be configured with instance
   instead of with a class name.
 * Fix: Be more aggressive about loading transitive files with `SchemaLoader.loadExhaustively`.
 * Fix: Bugs in JSON serialization of builder-less Kotlin types have been addressed.
 * Fix: Compile Kotlin/JS with both LEGACY and IR compilers.
 * Fix: Deep copy metadata on `GrpcCall.clone()`.
 * Fix: Don't break task caching by using absolute paths in the Gradle plugin. Wire now uses
   project-relative paths in any attribute that is used as a cache key.
 * Fix: Don't crash encoding schemas when an option contains a repeated field, an enum, or a double.
 * Fix: Don't depend on moshi-kotlin in wire-moshi. This caused a transitive dependency on
   kotlin-reflect, which we neither needed nor wanted.
 * Fix: Don't generate invalid code when an enum constant is named `name` or `ordinal`.
 * Fix: Don't re-use the cache if protobuf inputs have changed.
 * Fix: Emitting proper protobuf format for option values defined as a list of enum constants.
 * Fix: Explicitly defined Wire gRPC server generation as experimental: the feature isn't complete.
 * Fix: Generate `@Deprecated` annotations on deprecated messages, fields, enums, and enum
   constants.
 * Fix: Handle out of order proto fields when initializing Kotlin constructors.
 * Fix: Handle writing/reading exceptions for duplex calls in Wire gRPC.
 * Fix: In Java, rename instances to avoid field and class name conflicts.
 * Fix: Locate files in the root package when importing.
 * Fix: Memory fixes found with Address Sanitizer in Swift.
 * Fix: Permit values other than `0` and `1` when decoding protobuf-encoded booleans. Previously we
   threw an `IOException` for other values; now all non-zero values are true.
 * Fix: Redact boxed `OneOf` fields.
 * Fix: Redacted Kotlin scalars now respect nullability.
 * Fix: Retain field order when emitting a schema as `.proto` files.
 * Fix: Reverse the topological sort of dependent files in `SchemaReflector`. We had problems with
   `grpc-curl` which expects the requested file to be listed first.
 * Fix: Support Kotlin-generated annotations on Java fields.
 * Fix: Support for serializing builder-less Kotlin generated classes to JSON.
 * Fix: Support reporting errors in `CustomHandlerBeta`.
 * Fix: Suppress deprecation warnings on generated enum's `fromValue` method in Kotlin.
 * Fix: Swift adapters will throw an error when encountering an unexpected
   `ProtoReader.beginMessage()` rather than calling `fatalError()`.
 * Fix: Update the Wire Gradle plugin to clear the output directory before generating code. This
   prevents the need to do a clean build after removing a message type.
 * Fix: Update the Wire Gradle plugin to register generated `.java` sources with the Java compiler.
   Previously this was broken if the Kotlin plugin was installed.
 * Fix: Use Gradle's logging mechanism to reduce output when Wire generates code.
 * Fix: Use correct type when referencing a custom adapter in Kotlin generated code.
 * Fix: Use relative path sensitivity and file collection.
 * Fix: Validate enum constant uniqueness for the entire package.
 * Fix: Wire Gradle plugin tasks have been modernized with configuration caching support.
 * Fix: Wire will not generate respective built-in types for Java, Kotlin, and Swift generation.
   Those are usually the google types for which Wire will provide its own implementation.
 * Upgrade: Update KotlinPoet to `1.8.0`.
 * Upgrade: [OkHttp 4.9.3][okhttp_4_9_3].
 * Upgrade: [Okio 3.0.0][okio_3_0_0]. We now use Okio 3's `FileSystem` in `SchemaLoader`, which
   makes it easier to load `.proto` files from the classpath. This is binary-incompatible with the
   Okio 3.0 alpha releases.
 * Bye: Drop support for emitKotlinxSerialization.

Version 3.7.1
-------------

_2021-11-03_

 * Fix: Properly load schema located at root without packages.

Version 3.7.0
-------------

_2021-03-25_

 * New: `srcProject(":project-name")` makes it easier to depend on `.proto` files of other projects.
 * Fix: Don't require source that `.proto` directories exist at Gradle plugin configuration time.
   This was preventing Wire from using other tasks' outputs as its inputs.
 * Fix: Don't fail if options have a `.` prefix.

Version 3.6.1
-------------

_2021-03-09_

 * Fix: The Wire Gradle plugin now supports Java only Android projects.
 * Fix: In the Wire Gradle plugin, `sourcePath` will now include only protos defined with `include`
   if the option is present. It used to include all existing `.proto` files even if `include` was
   used.
 * New: Full support Optional Int64 and UInt64 for JSONString in Swift.

Version 3.6.0
-------------

_2021-02-08_

 * New: Automatically add a dependency when a `protoPath` or `protoSource` depends on a project.
 * New: `protoPath` and `protoSource` dependencies are now *not* transitive by default.
 * New: New protoLibrary option for the Wire Gradle plugin. Configuring a project as a protoLibrary
   will cause the generated `.jar` file to include `.proto` sources.
 * New: Code generation for plain gRPC server. The Kotlin target now has a new
   `grpcServerCompatible` option which if set to `true` will generate gRPC server-compatible
   classes.
 * New: Introduce `GrpcException`.
 * New: Add GrpcMethod tag to the request.
 * New: Adds redacting support for Moshi JSON adapters.
 * New: Publish plugin marker for Gradle plugin.
 * Fix: Escape square brackets in Kotlin generated code documentation.
 * Fix: Improved proto parsing performance.

Version 3.5.0
-------------

_2020-10-27_

 * New: Wire Gradle plugin improvements:
   - A task is now created for each available sources (main, Android variants, etc).
   - The `wire-runtime` dependency is automatically added.
   - Generated code directories are automatically added into their module's source sets.
 * New: Wire's proto parser now knows about `oneOfOptions`.
 * New: Wire will throw when two enum constants are ambiguous, like `ZERO` and `zero`.
 * New: Bytes options are not eligible anymore as annotation members.
 * Fix: Optional fields in proto3 are now generated as nullable fields.
 * Fix: JSON camel-casing is updated to fit latest protobuf specifications.
 * Fix: Exception messages when gRPC fails have been improved.
 * Fix: Allow `;` as entry separator in option maps.
 * Fix: Enum constants are now properly escaped when conflicting with keywords of their generated
 target platform.
 * Fix: Update to KotlinPoet 1.7.2 which makes a lot of change in how Kotlin code is generated.

Version 3.4.0
-------------

_2020-09-24_

 * New: Stop emitting enum constant options as fields for Kotlin.
 * New: The Wire Gradle plugin task is now cacheable.
 * New: New GrpcCall function to help implement fakes.
 * New: Change GrpcStreamingCall.execute() to support structured concurrency.

Version 3.3.0
-------------

_2020-09-14_

 * New: Proto3 support! This includes the new behaviors, the new types, and the JSON.
 * New: Swift support for proto2 schemas. The details are in our [blog post][swiftblogpost].
 * New: Wire will now throw an error when:
   * two generated files end up overriding each other,
   * imports form a cycle,
   * packages form a cycle. This can be turned off with the flag `permitPackageCycles`,
   * an option within the source set cannot be resolved,
   * there are name duplications of members in a message, or of rpcs in a service,
   * a map is used as an extension.
 * New: Support for the `json_name` pseudo option.
 * New: The `wire_package` file option allows one to set the JVM package where classes generated
   from the concerned file will be placed. `wire_package` takes precedence over `java_package`.
 * New: Lists and maps in Kotlin generated code are now immutable.
 * New: Support UTF-8 with BOM in proto files.
 * New: `wire.since` and `wire.until` have been renamed with the prefix `constant_` for
   `EnumValueOptions`.
 * New: Wire generates 1) annotations for options which 2) gets assigned to the generated code where
   appropriate. Both behavior can be turn on or off via the flags:
   * `emitDeclaredOptions`: True to emit types for options declared on messages, fields, etc.
     Default to true,
   * `emitAppliedOptions`: True to emit annotations for options applied on messages, fields, etc.
     Default to false.
 * Fix: Recursive map values.
 * Fix: Long expressions in equals and encodedSize functions.

Version 3.2.2
-------------

_2020-05-15_

 * Fix: JSON serialization correctly emits all values.

Version 3.2.1
-------------

_2020-05-02_

 * New: `onlyVersion` option on the Wire Gradle plugin to target a unique version. By and large,
   service code that supports many clients would target ranges via `sinceVersion` and
   `untilVersion`, while client code would target a unique version via `onlyVersion`.
 * New: Support for optional fields in Proto3.
 * Fix: Restored the `GrpcClient.create` API to create implementations for gRPC interfaces.

Version 3.2.0
-------------

_2020-04-23_

 * New: `wire.since` and `wire.until` options on members and enum values. You can prune fields or
   constants using these two options. When generating code with the Wire Gradle plugin, define
   `sinceVersion` and/or `untilVersion` to scope the generated code.
 * New: Messages' `toString` method on Kotlin and Java now escape string values for easy parsing.
 * Fix: Link the entire `descriptor.proto` every time when building the `Schema`.
 * Fix: Properly handle members named after keywords of the target language for both Java and
   Kotlin.
 * Fix: Use the declared name for keys in JSON when emitting/reading keyword named members.
 * Fix: Generated Kotlin code is malformed for long identifiers.
 * Fix: Make the Wire Gradle plugin compatible with instant execution.

Version 3.1.0
-------------

_2020-02-06_

This release includes major non-backwards-compatible API changes to the `wire-schema` module. This
will break tools that use Wire's schema modeling as a standalone library. We are making big changes
to this component and we sacrificed API compatibility to accelerate these improvements.

 * New: `proto { ... }` target in the Wire Gradle plugin. Use this to perform basic source code
   transformations on collections of `.proto` files. We use it to prune large collections of protos
   to just the subset used by the application.
 * Fix: Support all forms of reserved extensions, such as `extensions 1, 3 to 5, 7;`.
 * Fix: Don't re-generate source files when their `.proto` files haven't changed.
 * New: `includes`, `excludes`, `root`, and `prune` give precedence to the most precise rule.
   Previously `excludes` always took precedence over `includes`, and `prune` always took precedence
   over `root`.
 * Fix: Generate non-instantiable class for enclosing types in Kotlin. These are emitted when a
   nested type is retained but its enclosing type is pruned.
 * Fix: Do not fail to build when the profile cannot find a dependency.


Version 3.0.3
-------------

_2019-12-23_

Starting with this version the Wire Maven plugin is no longer maintained and has been removed from
the repository.

 * New: Support for custom options in Kotlin.
 * New: Kotlin 1.3.61.
 * New: Add support for custom targets in `WireRun` and the Gradle plugin.
 * New: Improve schema evaluation algorithm when loading separate `sourcePath` and `protoPath`.
 * New: Lazy loading of `protoPath` contents.
 * New: Make it possible to customize Gradle plugin's configurations.
 * New: Make it possible to customize Gradle plugin's `generateProtos` task.
 * Fix: Use correct `ProtoAdapter` for packed fields in Kotlin.
 * Fix: Properly handle name clashes between fields and enclosing types.
 * Fix: Preserve the package name on files loaded from `protoPath`.
 * Fix: ProtoPruner: Properly evaluate Pruner's reachable objects.
 * Fix: ProtoPruner: Ensure `--excludes` properly prunes options.
 * Fix: ProtoPruner: Keep used `ServiceOptions` and `MethodOptions` when pruning.

Version 3.0.2
-------------

_2019-11-22_

 * Fix: Generate correct unknownFields code if a message field's name is a Kotlin keyword.
 * Fix: Properly handle unknown enum values in Kotlin.
 * Fix: ProtoPruner: retain used extends.
 * Fix: ProtoPruner: retain only used imports.
 * Fix: ProtoPruner: use NewSchemaLoader that correctly loads google.protobuf.descriptor.
 * Fix: ProtoPruner: print default values for scalar types for proto target within the options.
 * Fix: ProtoPruner: fix handling of options.
 * Fix: ProtoPruner: print default values for enums.

Version 3.0.1
-------------

_2019-10-18_

 * Fix: Use the correct adapter path for gRPC endpoints that customize the Java package.
 * Fix: Preserve documentation in generated services.
 * Fix: Fail to generate code if the source directory doesn't exist.
 * Fix: Make Kotlin consistent with Java for unknown enum constants. We now treat these as unknown
   fields rather than failing to decode the enclosing message.

Version 3.0.0
-------------

_2019-10-07_

 * Update: All gRPC networking calls are encoded in gzip.

Version 3.0.0-rc03
------------------

_2019-10-04_

 * Fix: Update dependency to a stable version, `2.4.1` of Okio.

Version 3.0.0-rc02
------------------

_2019-10-01_

### Kotlin

 * Fix: Nullify other oneof fields in Builder setters in Kotlin interop.
 * Fix: Use unknownFields in `hashCode()`.
 * Fix: Remove `withoutUnknownFields()` from Kotlin.

### gRPC

 * Update: Total rewrite of the generated interfaces for clients:

   Introduce two interfaces, `GrpcCall` for simple RPCs, and `GrpcStreamingCall` fox duplex ones. Both
   will provide blocking and suspending API, including a reference to the underlying
   [OkHttp](https://github.com/square/okhttp)
   [Call](https://square.github.io/okhttp/4.x/okhttp/okhttp3/-call/) object and its timeout.

 * Fix: Send stream cancels from clients.

### Misc

 * New: Changes printing of options and enums:
   * No empty lines between options and fields for enums.
   * Print options on new lines only when more than one.
 * Fix: Don't cache Message's hash code on Native.
 * Fix: Fix handling of map values in `FieldBinding`.
 * Fix: Fix import fails on windows due to path separator.
 * Fix: Don't emit proto2 sources for proto3 syntax.

Version 3.0.0-rc01
------------------

_2019-08-02_

### Compiler + Gradle plugin

 * New: Support includes on Maven coordinate dependencies.
 * New: Track includes separately for source vs proto paths.
 * New: Follow symlinks when building.
 * New: Change the Gradle plugin to track targets as a list.
 * New: Includes and Excludes for Wire targets.
 * New: Print errors on ambiguous and missing imports.
 * Fix: Fix a bug where protopath Maven resources weren't working.
 * Fix: Don't reuse source dependencies as protopath dependencies.
 * Fix: Fix `equals()` implementation for messages with no fields.

### Kotlin

 * New: Move Wire.kt into `jvmMain` to discourage its use in common Kotlin code.
 * New: Make `Message.adapter` a `val`.
 * New: Optimize `decode()` code for protos with no fields.
 * New: Update supported Native platforms.
 * New: Make `Message.unknownFields` property non-nullable.
 * New: Make `Message.unknownFields` a `val`.
 * Fix: Don't use `KClass.simpleName` to avoid needing `kotlin-reflect` dependency.
 * Fix: Use `kotlin.UnsupportedOperationException` in generated code.

### gRPC

 * New: Introduce `MessageSource` and `MessageSink` interfaces in `wire-runtime`.
 * New: Honor Java package names in Wire gRPC services.
 * New: Make `PipeDuplexRequestBody` internal.
 * Fix: Workaround for `@Generated` annotation on Java 9+.
 * Fix: Fix types for blocking APIs.

### Misc

 * Fix: Fix deserializing null values in Gson adapter.
 * Fix: Change `wire-runtime` artifact names to preserve 2.x compatibility.

Version 3.0.0-alpha03
---------------------

_2019-06-22_

 * Similar to alpha02, but with proper `wire-runtime` multiplatform artifacts.

Version 3.0.0-alpha02
---------------------

_2019-06-21_

 * New: Experimental multiplatform runtime.

   Starting with this version, `wire-runtime` is published as a multiplatform Kotlin artifact. While
   the JVM artifact is binary- and behavior-compatible with 3.0.0-alpha01, artifacts for other
   platforms may not work correctly at this point. The artifact name for the JVM artifact has been
   changed to `wire-runtime-jvm`: now, in order to depend on the multiplatform runtime, use the
   following Gradle dependency declaration:

   ```groovy
   api "com.squareup.wire:wire-runtime:3.0.0-alpha02"
   ```

   and if you want to depend on the JVM artifact only, use the following declaration:

   ```groovy
   api "com.squareup.wire:wire-runtime-jvm:3.0.0-alpha02"
   ```

 * New: Generate RPCs as Single Abstract Methods.
 * New: Add "singleMethod" Gradle plugin configuration for services.
 * New: Add "blockingServices" Gradle plugin configuration for services.
 * New: Support packageless services code generation.
 * New: Remove sealed classes-based oneof implementation.
 * New: Don't generate a Builder for non-interop Kotlin messages.
 * Fix: Kotlin Generator correctly generates code for Protobuf services.
 * Fix: Improved formatting of generated Kotlin code.
 * Fix: Generate correct adapter names for WireField annotation.
 * Fix: Generate labels for WireField annotation.
 * Fix: Wrap oneof error message properly.

Version 3.0.0-alpha01
---------------------

_2019-03-14_

 * New: Kotlin Generator

   Wire 3 can generate Kotlin data classes. To enable this feature via the command line API, pass in
   the `--kotlin_out` parameter that should specify the output directory for the generated `*.kt`
   files.
   Given the following simple proto:

   ```proto
   message Person {
     required string name = 1;
     required int32 id = 2;
     optional string email = 3;
   }
   ```

   the generated Kotlin code will look like the following:

   ```kotlin
   data class Person(
     @field:WireField(tag = 1, adapter = "com.squareup.wire.ProtoAdapter#STRING")
     val name: String,
     @field:WireField(tag = 2, adapter = "com.squareup.wire.ProtoAdapter#INT32")
     val id: Int,
     @field:WireField(tag = 3, adapter = "com.squareup.wire.ProtoAdapter#STRING")
     val email: String? = null,
     val unknownFields: ByteString = ByteString.EMPTY
   ) : Message<Person, Person.Builder>(ADAPTER, unknownFields) {
     companion object {
       @JvmField
       val ADAPTER: ProtoAdapter<Person> = ... // code omitted for brevity
   ```

   The `copy()` method of a data class replaces most usages of the builder. If your code relies on
   the `Builder`, you can enable full `Builder` generation by passing the `--java_interop` parameter
   to the compiler.

 * New: gRPC support

   In addition to generating Kotlin code from proto messages, Wire can now generate code for gRPC
   endpoints. Here's an example schema:

   ```proto
   service RouteGuide {
     // A simple RPC.
     //
     // Obtains the feature at a given position.
     //
     // A feature with an empty name is returned if there's no feature at the given
     // position.
     rpc GetFeature(Point) returns (Feature) {}
   }
   ```

   The generated code will look like the following (message protos, referenced by the schema, are
   omitted):

   ```kotlin
   interface RouteGuide : Service {
     @WireRpc(
         path = "/routeguide.RouteGuide/GetFeature",
         requestAdapter = "routeguide.Point#ADAPTER",
         responseAdapter = "routeguide.Feature#ADAPTER"
     )
     suspend fun GetFeature(request: Point): Feature
   }
   ```

   All four gRPC modes are supported: the generated code uses suspendable functions to implement
   non-blocking asynchronous execution. In streaming modes, `ReceiveChannel` and `SendChannel` are
   used to listen to asynchronous data in a non-blocking fashion.

   This feature works out of the box in Wire 3 compiler as long as the input file contains a gRPC
   schema.

 * New: Gradle plugin

   Here's an example Gradle configuration:

   ```groovy
   apply plugin: 'com.squareup.wire'

   wire {
     // Keeps only 'Dinosaur#name' as the root of the object graph
     roots 'squareup.dinosaurs.Dinosaur#name'

     // Keeps all fields, except 'name', in 'Dinosaur'
     prunes 'squareup.dinosaurs.Dinosaur#name'

     // Both roots and prunes in an external file
     rules 'rules.txt'

     kotlin {
       javaInterop true
       out "${buildDir}/generated/custom"
     }
   }
   ```

   The `wire` extension introduces the concept of compilation targets, such as `kotlin` and `java`,
   where each target has its own configuration properties. Multiple targets can be supplied, which
   benefits use cases such as migrating Java protos to Kotlin.

  * New: Decouple the option of using Android annotations for nullability from the option of having messages implement Parcelable.
  * New: Wire Moshi adapter for serializing proto JSON representation using the Moshi library.
  * New: Implement support for custom enum types.
  * New: Generate AndroidX nullability annotations instead of old support library annotations.
  * New: Import JSR 305 and use it to mark nullability of public API.
  * New: Allow inline multiline comments.
  * New: Generate an empty class when a nested message is retained but its parent was pruned.
  * New: Support rendering a `ProtoFile` to its schema.
  * New: Support hexadecimal numeric literals.
  * New: Allow custom types to be constrained with a 'with' clause.
  * New: Generate a constructor which takes in a `Message.Builder` instead of all fields separately.
  * New: Add location to the error message about unsupported group elements.
  * New: Permit single files to be used on the proto path.
  * Fix: Emit '=' for syntax declaration.
  * Fix: Don't crash when a comment has a dollar sign.
  * Fix: Return subclass type instead of abstract parameterized type for newBuilder.
  * Fix: Validate enum namespace in file context are unique.

Version 2.2.0
-------------

_2016-06-17_

 * New: Support for `map` type in the schema, compiler, and runtime!
 * New: `AndroidMessage` base class consolidates everything required for supporting Android and will
   now be used for generating code with `--android`.
 * New: `stream` keyword in RPC definitions is now parsed and exposed in the schema.
 * Fix: Nested types which are retained no longer cause their enclosing type to be retained. Instead,
   non-instantiable empty types will be generated for pruned enclosing types.
 * Fix: Remove per-type `Parcelable.Creator` classes and instead use a single type which delegates
   to the message's `ProtoAdapter`.
 * Fix: Retain information on redacted fields even when options were pruned.
 * Fix: Do not generate code for handling `null` from list types (and now map types) which are
   guaranteed to never be `null`.


Version 2.1.2
-------------

_2016-04-15_

 * Fix: Gson type adapter now deserializes JSON null literals to empty list for repeated fields.


Version 2.1.1
-------------

_2016-02-01_

 * New: `reserved` keyword is now supported and enforced.
 * Fix: Defer reflection-based lookup of enum method until first use to avoid
   class loading race conditions.
 * Fix: Support single-quoted string literals.
 * Fix: Adjacent string literals are not correctly concatenated.


Version 2.1.0
-------------

_2016-01-18_

 * **Empty lists of packed values were being encoded incorrectly.** In Wire 2.0.x our message
   adapters incorrectly included empty lists for `[packed=true]` rather than omitting them. This is
   now fixed.
 * New: `Message.encode()` to concisely encode a message.
 * New: `MessageAdapter.decode(ByteString)` to decode a message from a byte string without an
   intermediate byte array.
 * New: Wire now includes a sample code generation for service interfaces.


Version 2.0.3
-------------

_2016-01-04_

 * New: `ProtoAdapter.get` overload which returns an adapter given an instance of a message.
 * New: `@Nullable` annotations are emitted for `optional` fields when using `--android`.
 * Fix: Remove the need for `javac` to generate synthetic accessor methods in the generated code.
   This results in smaller code size and less method references (for Android users).


Version 2.0.2
-------------

_2015-12-14_

 * Fix: Exclude unknown fields when encoding JSON and drop unknown fields when parsing JSON.
 * Fix: Ensure JSON encoding and decoding works in the default generation mode (not just
   `--compact`) by always adding `@WireField` metadata to message fields.
 * Fix: Update to JavaPoet 1.4 for more accurate generation of valid Java code.


Version 2.0.1
-------------

_2015-11-12_

 * Fix: Do not emit `case` statements for aliased enum constant values. The first constant for a
   value will be returned when deserializing.
 * Fix: Emit `@Deprecated` annotation on deprecated enum constants.
 * Fix: Correctly prune dependencies of excluded message, enum, or service members. Previously
   the dependencies of an excluded member were retained despite the member itself being omitted.


Version 2.0.0
-------------

_2015-10-23_

Wire 2 is a backwards-incompatible release. It makes breaking changes to the compiler, runtime,
extensions, and generated code. These changes aren’t made lightly as we’ve endured the upgrade in
our own projects! We believe the cost of migration is worth the benefits.

**We’ve created the `wire-schema` library that models `.proto` schema definitions.** This is a
capable library that packs several neat features. You can load a `Schema` from `.proto` files
located on the local file system, a ZIP or JAR file, or any `java.nio.FileSystem` like
[Jimfs][jimfs]. You can prune this schema with includes or excludes, allowing you to reuse `.proto`
definitions with minimal code. And you can decode data directly from a schema: no code generation
is necessary!

**We’ve flattened extensions.** Wire 2.0 combines the fields defined directly on messages with
fields defined far away in extensions. In the generated code, extension fields look just like every
other field! One limitation of this approach is that it’s no longer possible to compile extensions
separately from the messages they extend. For this reason we now recommend always generating all
Wire code in a single step.

**We’ve rearranged the runtime.** Types related to the protocol buffers format are now prefixed
`Proto` and types related to our implementation are prefixed `Wire`. To encode and decode messages
you must first get an adapter either from the `ADAPTER` constant or from `ProtoAdapter.get()`. You
no longer need a `Wire` instance!

#### Runtime

 * New `ADAPTER` constant on most messages gives access to encode & decode values. This replaces
   the encoding and decoding methods on `Wire`.
 * Guard against null lists. Code that passes `null` to builder methods expecting a `List` used to
   accept that; now Wire throws a `NullPointerException`. Similarly list elements must also be
   non-null.
 * New `Message.newBuilder()` API. This replaces the previous copy constructor on `Builder`.
 * New: `Message.withoutUnknownFields()` strips unknown fields.
 * Fix: Always throw `ProtocolException` when there are decoding problems.
 * Fix: Stricter checking for oneof fields. Previously it was possible to create instances with
   multiple values set!
 * Fix: Improve redacting of repeated fields.
 * Fix: `ProtoReader` now silently unpacks packed values.
 * Fix: `ProtoReader` doesn’t return groups to callers.

#### Schema & Java Generator

 * The Java generator is now standalone. Use these APIs programmatically to build plugins without
   delegating to the command line interface.
 * New: Prune schemas using includes and excludes. The `IdentifierSet` can be used to configure
   which types and members are retained and which are pruned.
 * New: Encode and decode values directly from the schema.
 * New: Improved error messages for validation.
 * Fix: Strict imports.
 * Fix: Detect and forbid conflicts on extension tags.

#### Compiler

 * New: Always use Wire’s bundled `descriptor.proto`. Previously to define custom options you
   needed to import a potentially-inconsistent descriptor.
 * New: Emit all types when no `.proto` files are explicitly specified.
 * New: Generate code for encoding and decoding messages. The previous, reflection-based
   encoder and decoder are accessible with `--compact`.
 * New: `ServiceFactory` has been removed. To generate code for your services, load a schema with
   `wire-schema` and then use a library like [JavaPoet][javapoet] to generate your own code. The
   `JavaGenerator` class can be used to look up Java names of message types.
 * New: Compiler will load all `.proto` files if none are explicitly specified.
 * New: Load `.proto` files from ZIP and JAR files.
 * New: The `--android` flag causes Wire messages to implement `Parcelable`.
 * New: Support multiple `--proto_path` arguments
 * New: The `--named_files_only` flag limits which `.proto` files yield `.java` files. This was the
   default in Wire 1.x.
 * New: The `--no_options` flag has been deleted. Use `--excludes=google.protobuf.*` instead.

#### Extensions

 * Extensions have been flattened.
 * Fix: Better field resolution for options.
 * Fix: Extension fields must not be `required`.


Version 1.8.0
-------------

_2015-06-27_

 * New: `oneof` support!
 * Fix: Correct serialization of repeated unknown fields.
 * Fix: Removed superfluous `private` modifier on enum constructor.
 * Warning: The 'protoparser' library was updated to version 4.0. This changes the type passed to
   any `ServiceWriter` implementations.

Version 1.7.0
-------------

_2015-03-05_

 * New: Messages implement `Serializable`. The serialized form follows protobuf encoding, so
   renaming fields is safe as long as tags are consistent. (Renaming classes is unsafe, however).
   Note that extension fields are deserialized as unknown fields.

Version 1.6.1
-------------

_2015-01-16_

 * New: `--quiet` and `--dry-run` command-line arguments.
 * Fix: Handle an extension registry with zero or only one item.
 * Okio dependency bumped to 1.2.0.


Version 1.6.0
-------------

_2014-10-23_

 * Fix: Correctly throw `IOException` when parsing bad input fails.
 * Fix: Ensure emitted code references to `Arrays.asList` correctly compiles in some edge cases.
 * '__UNDEFINED__' enum value has been removed.


Version 1.5.2
-------------

_2014-09-15_

 * New: '__UNDEFINED__' enum value represents values that the generated code is unable to handle.
 * New: Service writer implementation can now be specified on the command-line.


Version 1.5.1
-------------

_2014-06-18_

 * New: Generate interface definition for a `Service` with a partial list of methods.
 * Okio dependency bumped to 1.0.0.


Version 1.5.0
-------------

_2014-04-22_

 * New: Options on enums and enum values are now supported.
 * New: Options ending with `.redacted` on fields will omit values from `toString`.
 * New: `Redactor` creates copies of messages with redacted fields omitted.
 * Various internal serialization improvements and memory reduction.
 * Okio dependency bumped to 0.9.0.


Version 1.4.0
-------------

_2014-04-22_

 * Replace Wire's ByteString class with the one from Okio (https://github.com/square/okio).
   **This is a breaking API change**.

 * Add a new static method `Wire.parseFrom(okio.Source input, Class<M> messageClass)`.

 * Reimplement Wire's input handling to use Okio internally.

 * Provide basic support for generating code from service declarations (see README.md).

 * Improve deserialization performance.

 * Fix a bug where no some extension dependencies were not detected.


Version 1.3.3
-------------

_2014-03-28_

 * New: Support service declarations as roots. The request and response types of their methods will
   be included.


Version 1.3.2
-------------

_2014-03-27_

 * Fix: Enum value duplicate check now correctly looks at names instead of values.


Version 1.3.1
-------------

_2014-03-25_

 * New: Automatically add Maven plugin's generated source as a compilation root.
 * Fix: Correct Maven plugin's 'no arguments' flag to work properly.
 * Fix: Support extend declarations nested inside message types.


Version 1.3.0
-------------

_2014-03-21_

 * New: Empty repeated fields are now initialized to an empty collection.
 * New: Emit field options. Use `--no_options` flag to disable.
 * New: `@Deprecated` is now added to fields and setters on the builder.
 * New: Maven plugin for running the compiler as part of a build.
 * Fix: Treat empty and null repeated fields the same in `equals()` and `hashCode()`.

Note: This version is not backwards compatible with code generated from previous versions.

Version 1.2.0
-------------

_2013-11-01_

 * New: `--registry_class` compiler argument emits a class with a list of extensions suitable for
   passing to the `Wire` constructor.
 * Fix: Ensure all trailing whitespace is trimmed on documentation.


Version 1.1.1
-------------

_2013-10-23_

 * Fix: Correct parsing and emission of multi-line documentation.


Version 1.1.0
-------------

_2013-10-22_

 * New: Support for message options.
 * New: Check for duplicate field tag numbers.
 * New: Emit Javadoc on messages, enum values, and builder methods.
 * Fix: Emit imports for extension fields and classes outside of package.
 * Fix: Correctly generate sources for protos with the same basename.
 * Fix: Do not generate default constants for message types.
 * Fix: Avoid shadowing fields named "result", "other", or "o".


Version 1.0.1
-------------

_2013-08-27_

 * New: Support reading directly from `InputStream`.
 * New: Add '`other == this`' shortcut in generated `equals()` methods.


Version 1.0.0
-------------

_2013-08-23_

Initial version.


 [Egorand]: https://github.com/Egorand
 [Endeavour233]: https://github.com/Endeavour233
 [GHSA-7xpr-hc2w-34m9]: https://github.com/square/wire/security/advisories/GHSA-7xpr-hc2w-34m9
 [GHSA-9rm7-3qhh-h2mc]: https://github.com/square/wire/security/advisories/GHSA-9rm7-3qhh-h2mc
 [GHSA-86wm-r4c5-2rc9]: https://github.com/square/wire/security/advisories/GHSA-86wm-r4c5-2rc9
 [GHSA-568c-w3hc-p2v4]: https://github.com/square/wire/security/advisories/GHSA-568c-w3hc-p2v4
 [GHSA-r593-m628-69hh]: https://github.com/square/wire/security/advisories/GHSA-r593-m628-69hh
 [GHSA-35ch-cghp-x9g6]: https://github.com/square/wire/security/advisories/GHSA-35ch-cghp-x9g6
 [GHSA-f4vm-4gr7-vrcg]: https://github.com/square/wire/security/advisories/GHSA-f4vm-4gr7-vrcg
 [GHSA-jmh4-c43f-w43x]: https://github.com/square/wire/security/advisories/GHSA-jmh4-c43f-w43x
 [GHSA-w9jg-j89r-wrp7]: https://github.com/square/wire/security/advisories/GHSA-w9jg-j89r-wrp7
 [JGulbronson]: https://github.com/JGulbronson
 [JakeWharton]: https://github.com/JakeWharton
 [JustinBis]: https://github.com/JustinBis
 [MariusVolkhart]: https://github.com/MariusVolkhart
 [ShayOinif]: https://github.com/ShayOinif
 [TrekLaps]: https://github.com/TrekLaps
 [tmanninger]: https://github.com/tmanninger
 [tonghuaroot]: https://github.com/tonghuaroot
 [eyupcanakman]: https://github.com/eyupcanakman
 [aaron-edwards]: https://github.com/aaron-edwards
 [aminmsvi]: https://github.com/aminmsvi
 [amorde]: https://github.com/amorde
 [bek-kah]: https://github.com/bek-kah
 [bom]: https://docs.gradle.org/6.2/userguide/platforms.html#sub:bom_import
 [brunofrts]: https://github.com/brunofrts
 [charlie-rbchd]: https://github.com/charlie-rbchd
 [custom-handlers-doc]: https://square.github.io/wire/wire_compiler/#custom-handlers
 [custom-handlers-recipes]: https://github.com/square/wire/tree/c3c5f559556ad9d41582a0e0a025679b5493f7aa/wire-library/wire-schema-tests/src/test/java/com/squareup/wire/recipes
 [damianw]: https://github.com/damianw
 [dnkoutso]: https://github.com/dnkoutso
 [event_listener]: https://github.com/square/wire/blob/3e300c492a74e80260581e3aee624d9cf3e5b1f8/wire-schema/src/commonMain/kotlin/com/squareup/wire/schema/EventListener.kt#L105-L111
 [frojasg]: https://github.com/frojasg
 [jamieQ]: https://github.com/jamieQ
 [javapoet]: https://github.com/square/javapoet
 [jdbp-classpass]: https://github.com/jdbp-classpass
 [jhansche]: https://github.com/jhansche
 [alanjzhang]: https://github.com/alanjzhang
 [jimfs]: https://github.com/google/jimfs
 [jszumski]: https://github.com/jszumski
 [lickel]: https://github.com/lickel
 [liutikas]: https://github.com/liutikas
 [loganblevins]: https://github.com/loganblevins
 [manus-use]: https://github.com/manus-use
 [maxmeyers]: https://github.com/maxmeyers
 [mpawliszyn]: https://github.com/mpawliszyn
 [mpeyper]: https://github.com/mpeyper
 [mrtryhard]: https://github.com/mrtryhard
 [mvanhorn]: https://github.com/mvanhorn
 [okhttp_4_9_3]: https://github.com/square/okhttp/blob/master/CHANGELOG.md#version-493
 [okio_3_0_0]: https://square.github.io/okio/changelog/#version-300
 [okio_3_0_0_a_3]: https://square.github.io/okio/changelog/#version-300-alpha3
 [omarismail94]: https://github.com/omarismail94
 [paul35621]: https://github.com/paul35621
 [pcbeingused33]: https://github.com/pcbeingused33
 [quanturium]: https://github.com/quanturium
 [reflect]: https://github.com/grpc/grpc/blob/master/doc/server-reflection.md
 [sashaweiss-signal]: https://github.com/sashaweiss-signal
 [staktrace]: https://github.com/staktrace
 [steve-the-edwards]: https://github.com/steve-the-edwards
 [stuartwdouglas]: https://github.com/stuartwdouglas
 [swiftblogpost]: https://cashapp.github.io/2020-08-19/wire-support-for-swift-part-1
 [tejasna]: https://github.com/tejasna
 [tikurahul]: https://github.com/tikurahul
 [traviscj]: https://github.com/traviscj
 [wire-customizing-output]: https://square.github.io/wire/wire_compiler/#customizing-output
 [xi0yu]: https://github.com/xi0yu
