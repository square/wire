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

import com.squareup.kotlinpoet.ANY
import com.squareup.kotlinpoet.AnnotationSpec
import com.squareup.kotlinpoet.AnnotationSpec.UseSiteTarget.FIELD
import com.squareup.kotlinpoet.BOOLEAN
import com.squareup.kotlinpoet.ClassName
import com.squareup.kotlinpoet.CodeBlock
import com.squareup.kotlinpoet.DOUBLE
import com.squareup.kotlinpoet.FLOAT
import com.squareup.kotlinpoet.FunSpec
import com.squareup.kotlinpoet.INT
import com.squareup.kotlinpoet.KModifier
import com.squareup.kotlinpoet.KModifier.ABSTRACT
import com.squareup.kotlinpoet.KModifier.CONST
import com.squareup.kotlinpoet.KModifier.DATA
import com.squareup.kotlinpoet.KModifier.INLINE
import com.squareup.kotlinpoet.KModifier.INTERNAL
import com.squareup.kotlinpoet.KModifier.OVERRIDE
import com.squareup.kotlinpoet.KModifier.PRIVATE
import com.squareup.kotlinpoet.KModifier.PUBLIC
import com.squareup.kotlinpoet.LONG
import com.squareup.kotlinpoet.LambdaTypeName
import com.squareup.kotlinpoet.MemberName
import com.squareup.kotlinpoet.MemberName.Companion.member
import com.squareup.kotlinpoet.NOTHING
import com.squareup.kotlinpoet.NameAllocator
import com.squareup.kotlinpoet.ParameterSpec
import com.squareup.kotlinpoet.ParameterizedTypeName
import com.squareup.kotlinpoet.ParameterizedTypeName.Companion.parameterizedBy
import com.squareup.kotlinpoet.PropertySpec
import com.squareup.kotlinpoet.STAR
import com.squareup.kotlinpoet.STRING
import com.squareup.kotlinpoet.TypeName
import com.squareup.kotlinpoet.TypeSpec
import com.squareup.kotlinpoet.TypeVariableName
import com.squareup.kotlinpoet.asClassName
import com.squareup.kotlinpoet.asTypeName
import com.squareup.kotlinpoet.buildCodeBlock
import com.squareup.kotlinpoet.joinToCode
import com.squareup.wire.EnumAdapter
import com.squareup.wire.FieldEncoding
import com.squareup.wire.GrpcCall
import com.squareup.wire.GrpcClient
import com.squareup.wire.GrpcClientStreamingCall
import com.squareup.wire.GrpcMethod
import com.squareup.wire.GrpcServerStreamingCall
import com.squareup.wire.GrpcStreamingCall
import com.squareup.wire.Message
import com.squareup.wire.MessageSink
import com.squareup.wire.MessageSource
import com.squareup.wire.ProtoAdapter
import com.squareup.wire.ProtoReader
import com.squareup.wire.ProtoReader32
import com.squareup.wire.ProtoWriter
import com.squareup.wire.ReverseProtoWriter
import com.squareup.wire.Syntax
import com.squareup.wire.WireBoxedOneof
import com.squareup.wire.WireEnclosingType
import com.squareup.wire.WireEnum
import com.squareup.wire.WireEnumConstant
import com.squareup.wire.WireField
import com.squareup.wire.WireOneofField
import com.squareup.wire.WireRpc
import com.squareup.wire.WireSealedOneof
import com.squareup.wire.internal.DoubleArrayList
import com.squareup.wire.internal.FloatArrayList
import com.squareup.wire.internal.IntArrayList
import com.squareup.wire.internal.LongArrayList
import com.squareup.wire.internal.boxedOneOfClassName
import com.squareup.wire.internal.boxedOneOfKeyFieldName
import com.squareup.wire.internal.boxedOneOfKeysFieldName
import com.squareup.wire.kotlin.EnumMode.ENUM_CLASS
import com.squareup.wire.kotlin.EnumMode.SEALED_CLASS
import com.squareup.wire.schema.EnclosingType
import com.squareup.wire.schema.EnumConstant
import com.squareup.wire.schema.EnumType
import com.squareup.wire.schema.Extend
import com.squareup.wire.schema.Field
import com.squareup.wire.schema.Field.EncodeMode
import com.squareup.wire.schema.MessageType
import com.squareup.wire.schema.OneOf
import com.squareup.wire.schema.Options
import com.squareup.wire.schema.Options.Companion.ENUM_OPTIONS
import com.squareup.wire.schema.Options.Companion.ENUM_VALUE_OPTIONS
import com.squareup.wire.schema.Options.Companion.FIELD_OPTIONS
import com.squareup.wire.schema.Options.Companion.MESSAGE_OPTIONS
import com.squareup.wire.schema.Options.Companion.METHOD_OPTIONS
import com.squareup.wire.schema.Options.Companion.ONEOF_OPTIONS
import com.squareup.wire.schema.Options.Companion.SERVICE_OPTIONS
import com.squareup.wire.schema.Profile
import com.squareup.wire.schema.ProtoFile
import com.squareup.wire.schema.ProtoMember
import com.squareup.wire.schema.ProtoType
import com.squareup.wire.schema.Rpc
import com.squareup.wire.schema.Schema
import com.squareup.wire.schema.Service
import com.squareup.wire.schema.Type
import com.squareup.wire.schema.internal.GOOGLE_RPC_ERROR_DETAILS_PACKAGE
import com.squareup.wire.schema.internal.GOOGLE_RPC_ERROR_DETAILS_TYPES
import com.squareup.wire.schema.internal.NameFactory
import com.squareup.wire.schema.internal.annotationName
import com.squareup.wire.schema.internal.builtInAdapterString
import com.squareup.wire.schema.internal.eligibleAsAnnotationMember
import com.squareup.wire.schema.internal.hasEponymousType
import com.squareup.wire.schema.internal.javaPackage
import com.squareup.wire.schema.internal.legacyQualifiedFieldName
import com.squareup.wire.schema.internal.optionValueToInt
import com.squareup.wire.schema.internal.optionValueToLong
import java.util.Locale
import kotlinx.coroutines.channels.ReceiveChannel
import kotlinx.coroutines.channels.SendChannel
import okio.ByteString
import okio.ByteString.Companion.encode

class KotlinGenerator private constructor(
  val schema: Schema,
  private val typeToKotlinName: Map<ProtoType, TypeName>,
  private val memberToKotlinName: Map<ProtoMember, TypeName>,
  private val profile: Profile,
  private val emitAndroid: Boolean,
  private val javaInterOp: Boolean,
  private val emitDeclaredOptions: Boolean,
  private val emitAppliedOptions: Boolean,
  private val rpcCallStyle: RpcCallStyle,
  private val rpcRole: RpcRole,
  private val boxOneOfsMinSize: Int,
  private val nameSuffix: String?,
  private val buildersOnly: Boolean,
  private val escapeKotlinKeywords: Boolean,
  private val enumMode: EnumMode,
  private val oneofMode: OneofMode,
  private val emitProtoReader32: Boolean,
  private val mutableTypes: Boolean,
  private val explicitStreamingCalls: Boolean,
  private val makeImmutableCopies: Boolean,
  private val encodeInTagOrder: Boolean,
) {
  @Deprecated(level = DeprecationLevel.HIDDEN, message = "Obsolete, for compiled code before oneofMode was added.")
  private constructor(
    schema: Schema,
    typeToKotlinName: Map<ProtoType, TypeName>,
    memberToKotlinName: Map<ProtoMember, TypeName>,
    profile: Profile,
    emitAndroid: Boolean,
    javaInterOp: Boolean,
    emitDeclaredOptions: Boolean,
    emitAppliedOptions: Boolean,
    rpcCallStyle: RpcCallStyle,
    rpcRole: RpcRole,
    boxOneOfsMinSize: Int,
    nameSuffix: String?,
    buildersOnly: Boolean,
    escapeKotlinKeywords: Boolean,
    enumMode: EnumMode,
    emitProtoReader32: Boolean,
    mutableTypes: Boolean,
    explicitStreamingCalls: Boolean,
    makeImmutableCopies: Boolean,
  ) : this(
    schema = schema,
    typeToKotlinName = typeToKotlinName,
    memberToKotlinName = memberToKotlinName,
    profile = profile,
    emitAndroid = emitAndroid,
    javaInterOp = javaInterOp,
    emitDeclaredOptions = emitDeclaredOptions,
    emitAppliedOptions = emitAppliedOptions,
    rpcCallStyle = rpcCallStyle,
    rpcRole = rpcRole,
    boxOneOfsMinSize = boxOneOfsMinSize,
    nameSuffix = nameSuffix,
    buildersOnly = buildersOnly,
    escapeKotlinKeywords = escapeKotlinKeywords,
    enumMode = enumMode,
    oneofMode = OneofMode.FLAT,
    emitProtoReader32 = emitProtoReader32,
    mutableTypes = mutableTypes,
    explicitStreamingCalls = explicitStreamingCalls,
    makeImmutableCopies = makeImmutableCopies,
    encodeInTagOrder = false,
  )

  private val nameAllocatorStore = mutableMapOf<Type, NameAllocator>()
  private val sealedSubclassNameAllocatorStore = mutableMapOf<OneOf, NameAllocator>()

  private val jvmAnnotationPackage: String = if (javaInterOp) "kotlin.jvm" else "com.squareup.wire.internal"
  private val useJavaInterop: Boolean = javaInterOp || buildersOnly

  @Suppress("RecursivePropertyAccessor")
  private val ProtoType.typeName: TypeName
    get() {
      return if (isMap) {
        Map::class.asTypeName()
          .parameterizedBy(keyType!!.typeName, valueType!!.typeName)
      } else {
        profile.kotlinTarget(this) ?: typeToKotlinName.getValue(this)
      }
    }
  private val ProtoType.isEnum
    get() = schema.getType(this) is EnumType
  private val ProtoType.isMessage
    get() = schema.getType(this) is MessageType
  private val ProtoType.isStruct
    get() = this == ProtoType.STRUCT_MAP ||
      this == ProtoType.STRUCT_LIST ||
      this == ProtoType.STRUCT_VALUE ||
      this == ProtoType.STRUCT_NULL
  private val ProtoType.isStructNull
    get() = this == ProtoType.STRUCT_NULL
  private val Type.typeName
    get() = type.typeName
  private val Service.serviceName
    get() = type.typeName
  private val Field.primitiveArrayClassForType
    get() = when (type!!.typeName) {
      LONG -> LongArray::class
      INT -> IntArray::class
      FLOAT -> FloatArray::class
      DOUBLE -> DoubleArray::class
      else -> throw IllegalArgumentException("No Array type for $type")
    }
  private val Field.emptyPrimitiveArrayForType
    get() = when (type!!.typeName) {
      LONG -> CodeBlock.of("longArrayOf()")
      INT -> CodeBlock.of("intArrayOf()")
      FLOAT -> CodeBlock.of("floatArrayOf()")
      DOUBLE -> CodeBlock.of("doubleArrayOf()")
      else -> throw IllegalArgumentException("No Array type for $type")
    }
  private val Field.arrayListClassForType
    get() = when (type!!.typeName) {
      LONG -> LongArrayList::class
      INT -> IntArrayList::class
      FLOAT -> FloatArrayList::class
      DOUBLE -> DoubleArrayList::class
      else -> throw IllegalArgumentException("No ArrayList type for $type")
    }

  private val Field.arrayAdapterForType
    get() = when (type!!) {
      ProtoType.INT32 -> CodeBlock.of("%T.INT32_ARRAY", ProtoAdapter::class)
      ProtoType.UINT32 -> CodeBlock.of("%T.UINT32_ARRAY", ProtoAdapter::class)
      ProtoType.SINT32 -> CodeBlock.of("%T.SINT32_ARRAY", ProtoAdapter::class)
      ProtoType.FIXED32 -> CodeBlock.of("%T.FIXED32_ARRAY", ProtoAdapter::class)
      ProtoType.SFIXED32 -> CodeBlock.of("%T.SFIXED32_ARRAY", ProtoAdapter::class)
      ProtoType.INT64 -> CodeBlock.of("%T.INT64_ARRAY", ProtoAdapter::class)
      ProtoType.UINT64 -> CodeBlock.of("%T.UINT64_ARRAY", ProtoAdapter::class)
      ProtoType.SINT64 -> CodeBlock.of("%T.SINT64_ARRAY", ProtoAdapter::class)
      ProtoType.FIXED64 -> CodeBlock.of("%T.FIXED64_ARRAY", ProtoAdapter::class)
      ProtoType.SFIXED64 -> CodeBlock.of("%T.SFIXED64_ARRAY", ProtoAdapter::class)
      ProtoType.FLOAT -> CodeBlock.of("%T.FLOAT_ARRAY", ProtoAdapter::class)
      ProtoType.DOUBLE -> CodeBlock.of("%T.DOUBLE_ARRAY", ProtoAdapter::class)
      else -> throw IllegalArgumentException("No Array adapter for $type")
    }

  private val Rpc.clientStreaming: Boolean
    get() = requestStreaming && !responseStreaming

  private val Rpc.serverStreaming: Boolean
    get() = !requestStreaming && responseStreaming

  private val Rpc.bidirectionalStreaming: Boolean
    get() = requestStreaming && responseStreaming

  private val Rpc.streaming
    get() = requestStreaming || responseStreaming

  /** Returns the full name of the class generated for [type].  */
  fun generatedTypeName(type: Type) = type.typeName as ClassName

  /** Returns the full name of the class generated for [member].  */
  fun generatedTypeName(member: ProtoMember) = memberToKotlinName[member] as ClassName

  /**
   * Returns the full name of the class generated for [service]#[rpc]. This returns a name like
   * `RouteGuideClient` or `RouteGuideGetFeatureBlockingServer`.
   */
  fun generatedServiceName(
    service: Service,
    rpc: Rpc? = null,
    isImplementation: Boolean = false,
  ): ClassName {
    val typeName = service.serviceName as ClassName
    val simpleName = buildString {
      if (isImplementation) {
        append("Grpc")
      }
      append(typeName.simpleName)
      if (rpc != null) {
        append(rpc.name)
      }
      append(serviceNameSuffix)
    }
    return typeName.peerClass(simpleName)
  }

  private val serviceNameSuffix: String
    get() {
      // nameSuffix, if given, overrides both call-style and rpc-role suffixes.
      if (nameSuffix != null) {
        return nameSuffix
      }

      return buildString {
        when (rpcCallStyle) {
          RpcCallStyle.SUSPENDING -> Unit // Suspending is implicit.
          RpcCallStyle.BLOCKING -> {
            if (rpcRole == RpcRole.SERVER) append("Blocking")
          }
        }

        when (rpcRole) {
          RpcRole.CLIENT -> append("Client")
          RpcRole.SERVER -> append("Server")
          RpcRole.NONE -> Unit
        }
      }
    }

  fun generateType(type: Type): TypeSpec {
    check(type.type != ProtoType.ANY)
    return when (type) {
      is MessageType -> generateMessage(type)
      is EnumType -> generateEnum(type)
      is EnclosingType -> generateEnclosing(type)
      else -> error("Unknown type $type")
    }
  }

  fun generateSealedOneOfAccessors(type: Type): List<PropertySpec> {
    if (oneofMode != OneofMode.SEALED_CLASS) return listOf()

    return when (type) {
      is MessageType -> type.sealedOneOfAccessors()
      is EnclosingType -> type.nestedTypes.flatMap(::generateSealedOneOfAccessors)
      is EnumType -> listOf()
    }
  }

  /**
   * Generates all [TypeSpec]s for the given [Service].
   *
   * If [onlyRpc] isn't null, this will generate code only for this onlyRpc; otherwise, all RPCs of
   * the [service] will be code generated.
   */
  fun generateServiceTypeSpecs(service: Service, onlyRpc: Rpc? = null): Map<ClassName, TypeSpec> {
    val result = mutableMapOf<ClassName, TypeSpec>()

    val (interfaceName, interfaceSpec) = generateService(service, onlyRpc, isImplementation = false)
    result[interfaceName] = interfaceSpec

    if (rpcRole == RpcRole.CLIENT) {
      val (implementationName, implementationSpec) = generateService(
        service,
        onlyRpc,
        isImplementation = true,
      )
      result[implementationName] = implementationSpec
    }

    return result
  }

  private fun generateService(
    service: Service,
    onlyRpc: Rpc?,
    isImplementation: Boolean,
  ): Pair<ClassName, TypeSpec> {
    check(rpcRole == RpcRole.CLIENT || !isImplementation) {
      "only clients may generate implementations"
    }
    val interfaceName = generatedServiceName(service, onlyRpc, isImplementation = false)
    val implementationName = generatedServiceName(service, onlyRpc, isImplementation = true)
    val builder = if (!isImplementation) {
      TypeSpec.interfaceBuilder(interfaceName)
        .addSuperinterface(com.squareup.wire.Service::class)
    } else {
      TypeSpec.classBuilder(implementationName)
        .primaryConstructor(
          FunSpec.constructorBuilder()
            .addParameter("client", GrpcClient::class)
            .build(),
        )
        .addProperty(
          PropertySpec.builder("client", GrpcClient::class, PRIVATE)
            .initializer("client")
            .build(),
        )
        .addSuperinterface(interfaceName)
    }
    builder
      .apply {
        if (service.documentation.isNotBlank()) {
          addKdoc("%L\n", service.documentation.sanitizeKdoc())
        }
        if (!isImplementation) {
          for (annotation in optionAnnotations(service.options)) {
            addAnnotation(annotation)
          }
        }
      }

    val rpcs = if (onlyRpc == null) service.rpcs else listOf(onlyRpc)
    for (rpc in rpcs) {
      builder.addFunction(
        generateRpcFunction(
          rpc,
          service.name,
          service.type.enclosingTypeOrPackage,
          isImplementation,
        ),
      )
    }

    val key = if (isImplementation) implementationName else interfaceName
    return key to builder.build()
  }

  private fun generateRpcFunction(
    rpc: Rpc,
    serviceName: String,
    servicePackageName: String?,
    isImplementation: Boolean,
  ): FunSpec {
    val packageName = if (servicePackageName.isNullOrBlank()) "" else "$servicePackageName."
    val funSpecBuilder = FunSpec.builder(rpc.name)
      .apply {
        if (rpc.documentation.isNotBlank()) {
          addKdoc("%L\n", rpc.documentation.sanitizeKdoc())
        }
        if (!isImplementation) {
          for (annotation in optionAnnotations(rpc.options)) {
            addAnnotation(annotation)
          }
        }
      }

    val requestType = rpc.requestType!!.typeName
    val responseType = rpc.responseType!!.typeName

    if (rpcRole == RpcRole.SERVER) {
      val wireRpcAnnotationSpec = AnnotationSpec.builder(WireRpc::class.asClassName())
        .addMember("path = %S", "/$packageName$serviceName/${rpc.name}")
        .addMember("requestAdapter = %S", rpc.requestType!!.adapterString())
        .addMember("responseAdapter = %S", rpc.responseType!!.adapterString())
        .addMember("sourceFile = %S", rpc.location.path)
        .build()
      funSpecBuilder
        .addAnnotation(wireRpcAnnotationSpec)
        .addModifiers(ABSTRACT)
      if (rpcCallStyle == RpcCallStyle.SUSPENDING) {
        funSpecBuilder.addModifiers(KModifier.SUSPEND)
      }
      when {
        rpc.bidirectionalStreaming -> {
          funSpecBuilder
            .addParameter("request", readableStreamOf(requestType))
            .addParameter("response", writableStreamOf(responseType))
        }
        rpc.clientStreaming -> {
          funSpecBuilder
            .addParameter("request", readableStreamOf(requestType))
            .returns(responseType)
        }
        rpc.serverStreaming -> {
          funSpecBuilder
            .addParameter("request", requestType)
            .addParameter("response", writableStreamOf(responseType))
        }
        else -> {
          funSpecBuilder
            .addParameter("request", requestType)
            .returns(responseType)
        }
      }
    } else {
      val grpcMethod = CodeBlock.builder()
        .addStatement("%T(⇥⇥", GrpcMethod::class)
        .addStatement("path = %S,", "/$packageName$serviceName/${rpc.name}")
        .addStatement("requestAdapter = %L,", rpc.requestType!!.getAdapterName())
        .apply {
          val streamingArguments = buildList {
            if (rpc.requestStreaming) add("requestStreaming = true")
            if (rpc.responseStreaming) add("responseStreaming = true")
          }
          val responseAdapterSuffix = if (streamingArguments.isEmpty()) "" else ","
          addStatement("responseAdapter = %L$responseAdapterSuffix", rpc.responseType!!.getAdapterName())
          for ((index, argument) in streamingArguments.withIndex()) {
            val suffix = if (index == streamingArguments.lastIndex) "" else ","
            addStatement("$argument$suffix")
          }
        }
        .add("⇤⇤)")
        .build()
      when {
        // if explicitStreamingCalls is false use the GrpcStreamingCall for every streaming call (legacy).
        // Otherwise, use it just for bidirectional streaming.
        (rpc.streaming && !explicitStreamingCalls) || rpc.bidirectionalStreaming -> {
          funSpecBuilder
            .returns(
              GrpcStreamingCall::class.asClassName().parameterizedBy(requestType, responseType),
            )
          if (isImplementation) {
            funSpecBuilder
              .addModifiers(OVERRIDE)
              .addStatement("return client.newStreamingCall(%L)", grpcMethod)
          } else {
            funSpecBuilder.addModifiers(ABSTRACT)
          }
        }
        rpc.clientStreaming -> {
          funSpecBuilder
            .returns(
              GrpcClientStreamingCall::class.asClassName().parameterizedBy(requestType, responseType),
            )
          if (isImplementation) {
            funSpecBuilder
              .addModifiers(OVERRIDE)
              .addStatement("return client.newClientStreamingCall(%L)", grpcMethod)
          } else {
            funSpecBuilder.addModifiers(ABSTRACT)
          }
        }
        rpc.serverStreaming -> {
          funSpecBuilder
            .returns(
              GrpcServerStreamingCall::class.asClassName().parameterizedBy(requestType, responseType),
            )
          if (isImplementation) {
            funSpecBuilder
              .addModifiers(OVERRIDE)
              .addStatement("return client.newServerStreamingCall(%L)", grpcMethod)
          } else {
            funSpecBuilder.addModifiers(ABSTRACT)
          }
        }

        else -> {
          funSpecBuilder
            .returns(
              GrpcCall::class.asClassName().parameterizedBy(requestType, responseType),
            )
          if (isImplementation) {
            funSpecBuilder
              .addModifiers(OVERRIDE)
              .addStatement("return client.newCall(%L)", grpcMethod)
          } else {
            funSpecBuilder.addModifiers(ABSTRACT)
          }
        }
      }
    }

    return funSpecBuilder.build()
  }

  private fun writableStreamOf(typeName: TypeName): ParameterizedTypeName = when (rpcCallStyle) {
    RpcCallStyle.SUSPENDING -> SendChannel::class.asClassName().parameterizedBy(typeName)
    RpcCallStyle.BLOCKING -> MessageSink::class.asClassName().parameterizedBy(typeName)
  }

  private fun readableStreamOf(typeName: TypeName): ParameterizedTypeName = when (rpcCallStyle) {
    RpcCallStyle.SUSPENDING -> ReceiveChannel::class.asClassName().parameterizedBy(typeName)
    RpcCallStyle.BLOCKING -> MessageSource::class.asClassName().parameterizedBy(typeName)
  }

  private fun nameAllocator(message: Type): NameAllocator = nameAllocatorStore.getOrPut(message) {
    NameAllocator(preallocateKeywords = !escapeKotlinKeywords).apply {
      when (message) {
        is EnumType -> {
          newName("ADAPTER", "ADAPTER")
          newName("ENUM_OPTIONS", "ENUM_OPTIONS")
          message.constants.forEach { constant ->
            val constantName = when (constant.name) {
              // `name` and `ordinal` are private fields of all Kotlin enums. We are escaping them
              // manually because KotlinPoet does not escape them.
              "name", "ordinal" -> constant.name + "_"
              else -> constant.name
            }
            newName(constantName, constant)
          }
        }
        is MessageType -> {
          newName("unknownFields", "unknownFields")
          newName("ADAPTER", "ADAPTER")
          newName("adapter", "adapter")
          newName("reader", "reader")
          newName("Builder", "Builder")
          newName("builder", "builder")
          newName("MESSAGE_OPTIONS", "MESSAGE_OPTIONS")

          if (emitAndroid) {
            newName("CREATOR", "CREATOR")
          }
          for (fieldOrOneOf in message.fieldsAndFlatOneOfFieldsAndBoxedOneOfs()) {
            when (fieldOrOneOf) {
              is Field -> {
                if (fieldOrOneOf.name == fieldOrOneOf.type!!.simpleName ||
                  hasEponymousType(schema, fieldOrOneOf)
                ) {
                  newName(legacyQualifiedFieldName(fieldOrOneOf), fieldOrOneOf)
                } else {
                  newName(fieldOrOneOf.name, fieldOrOneOf)
                }
              }
              is OneOf -> {
                val fieldName = newName(fieldOrOneOf.name, fieldOrOneOf)
                newName(oneOfClassName(fieldOrOneOf), boxedOneOfClassName(fieldOrOneOf.name))
                if (oneofMode != OneofMode.SEALED_CLASS) {
                  val keysFieldName = boxedOneOfKeysFieldName(fieldName)
                  check(newName(keysFieldName) == keysFieldName) {
                    "unexpected name collision for keys set of boxed one of, ${fieldOrOneOf.name}"
                  }
                  fieldOrOneOf.fields.forEach { field ->
                    val keyFieldName = boxedOneOfKeyFieldName(fieldOrOneOf.name, field.name)
                    newName(keyFieldName, keyFieldName)
                  }
                }
              }
              else -> throw IllegalArgumentException("Unexpected element: $fieldOrOneOf")
            }
          }
        }
        else -> {}
      }
    }
  }

  private fun generateMessage(type: MessageType): TypeSpec {
    val className = type.typeName as ClassName
    val builderClassName = className.nestedClass("Builder")
    val nameAllocator = nameAllocator(type)
    val adapterName = nameAllocator["ADAPTER"]
    val unknownFields = nameAllocator["unknownFields"]
    val rawSuperclass = when {
      emitAndroid -> ANDROID_MESSAGE
      else -> MESSAGE
    }
    val superclass = when {
      useJavaInterop -> rawSuperclass.parameterizedBy(className, builderClassName)
      else -> rawSuperclass.parameterizedBy(className, NOTHING)
    }

    val companionBuilder = TypeSpec.companionObjectBuilder()

    addDefaultFields(type, companionBuilder, nameAllocator)
    addAdapter(type, companionBuilder)
    if (useJavaInterop) addBuildFunction(type, companionBuilder, builderClassName)

    val classBuilder = TypeSpec.classBuilder(className)
      .apply {
        if (type.documentation.isNotBlank()) {
          addKdoc("%L\n", type.documentation.sanitizeKdoc())
        }
        for (annotation in optionAnnotations(type.options)) {
          addAnnotation(annotation)
        }
        if (type.isDeprecated) {
          addAnnotation(
            AnnotationSpec.builder(Deprecated::class)
              .addMember("message = %S", "${className.simpleName} is deprecated")
              .build(),
          )
        }
      }
      .superclass(superclass)
      .addSuperclassConstructorParameter(adapterName)
      .addSuperclassConstructorParameter(unknownFields)
      .addFunction(generateNewBuilderMethod(type, builderClassName))
      .addFunction(generateEqualsMethod(type, nameAllocator))
      .addFunction(generateHashCodeMethod(type, nameAllocator))
      .addFunction(generateToStringMethod(type, nameAllocator))
      .apply {
        if (buildersOnly || mutableTypes) {
          // buildersOnly: We expect consumers to use the `newBuilder` method instead of the `copy` method.
          // mutableTypes: The messages are already mutable, so no need to generate a `copy` method.
          return@apply
        }
        addFunction(generateCopyMethod(type, nameAllocator))
      }
      .apply {
        if (useJavaInterop) {
          addType(generateBuilderClass(type, className, builderClassName))
        }
      }
    if (emitAndroid) {
      addAndroidCreator(type, companionBuilder)
    }

    if (buildersOnly) {
      addBuilderOnlyConstructor(type, classBuilder)
    } else {
      addMessageConstructor(type, classBuilder)
    }

    if (type.flatOneOfs().isNotEmpty()) {
      classBuilder.addInitializerBlock(generateInitializerFlatOneOfBlock(type))
    }

    for (oneOf in type.boxOneOfs()) {
      val boxClassName = className.nestedClass(nameAllocator[boxedOneOfClassName(oneOf.name)])
      classBuilder.addType(oneOfBoxType(boxClassName, oneOf))
      addOneOfKeys(companionBuilder, oneOf, boxClassName, nameAllocator)
    }

    for (oneOf in type.sealedOneOfs()) {
      val sealedClassName = className.nestedClass(nameAllocator[boxedOneOfClassName(oneOf.name)])
      classBuilder.addType(sealedOneOfClass(sealedClassName, oneOf))
    }

    companionBuilder.addProperty(
      PropertySpec.builder("serialVersionUID", LONG, PRIVATE, CONST)
        .initializer("0L")
        .build(),
    )

    classBuilder.addType(companionBuilder.build())

    type.nestedTypes.forEach { classBuilder.addType(generateType(it)) }

    type.nestedExtendList.forEach { extend ->
      extend.fields.forEach {
        val optionType = generateOptionType(extend, it)
        if (optionType != null) {
          classBuilder.addType(optionType)
        }
      }
    }

    return classBuilder.build()
  }

  private fun generateInitializerFlatOneOfBlock(type: MessageType): CodeBlock = buildCodeBlock {
    val nameAllocator = nameAllocator(type)
    type.flatOneOfs()
      .filter { oneOf -> oneOf.fields.size >= 2 }
      .forEach { oneOf ->
        val countNonNull = MemberName("com.squareup.wire.internal", "countNonNull")
        // FIXME(egor): Revert back to function reference once KotlinPoet compiled with Kotlin
        // 1.4 is released. See https://youtrack.jetbrains.com/issue/KT-37435.
        val fieldNames = oneOf.fields.map { field -> nameAllocator[field] }
        val placeholders = fieldNames.joinToString(", ") { "%N" }
        beginControlFlow(
          "require(%M($placeholders)·<=·1)",
          countNonNull,
          *fieldNames.toTypedArray(),
        )
        addStatement("%S", "At most one of ${fieldNames.joinToString(", ")} may be non-null")
        endControlFlow()
      }
  }

  private fun generateNewBuilderMethod(type: MessageType, builderClassName: ClassName): FunSpec {
    val funBuilder = FunSpec.builder("newBuilder")
      .addModifiers(OVERRIDE)

    if (mutableTypes || !useJavaInterop) {
      val codeBlock = buildCodeBlock {
        if (mutableTypes) {
          addStatement(
            "throw %T(%S)",
            ClassName("kotlin", "UnsupportedOperationException"),
            "newBuilder() is unsupported for mutable message types",
          )
        } else {
          addStatement(
            "throw %T(%S)",
            ClassName("kotlin", "AssertionError"),
            "Builders are deprecated and only available in a javaInterop build; see https://square.github.io/wire/wire_compiler/#kotlin",
          )
        }
      }

      return funBuilder
        .addAnnotation(
          AnnotationSpec.builder(Deprecated::class)
            .addMember("message = %S", "Shouldn't be used in Kotlin")
            .addMember("level = %T.%L", DeprecationLevel::class, DeprecationLevel.HIDDEN)
            .build(),
        )
        .returns(NOTHING)
        .addCode(codeBlock)
        .build()
    }

    funBuilder.returns(builderClassName)

    val nameAllocator = nameAllocator(type)

    funBuilder.addStatement("val builder = Builder()")

    for (fieldOrOneOf in type.fieldsAndFlatOneOfFieldsAndBoxedOneOfs()) {
      when (fieldOrOneOf) {
        is Field -> {
          val fieldName = nameAllocator[fieldOrOneOf]
          funBuilder.addStatement("builder.%1N·= %1N", fieldName)
        }
        is OneOf -> {
          val fieldName = nameAllocator[fieldOrOneOf]
          funBuilder.addStatement("builder.%1N·= %1N", fieldName)
        }
        else -> throw IllegalArgumentException("Unexpected element: $fieldOrOneOf")
      }
    }

    return funBuilder
      .addStatement("builder.addUnknownFields(unknownFields)")
      .addStatement("return builder")
      .build()
  }

  // Example:
  //
  // override fun equals(other: Any?): Boolean {
  //   if (other === this) return true
  //   if (other !is SimpleMessage) return false
  //   if (unknownFields != other.unknownFields) return false
  //   if (optional_int32 != other.optional_int32) return false
  //   return true
  // }
  private fun generateEqualsMethod(type: MessageType, nameAllocator: NameAllocator): FunSpec {
    val localNameAllocator = nameAllocator.copy()
    val otherName = localNameAllocator.newName("other")
    val kotlinType = type.typeName
    val result = FunSpec.builder("equals")
      .addModifiers(OVERRIDE)
      .addParameter(otherName, ANY.copy(nullable = true))
      .returns(BOOLEAN)

    val body = buildCodeBlock {
      addStatement("if (%N === this) return·true", otherName)
      addStatement("if (%N !is %T) return·false", otherName, kotlinType)
      addStatement("if (unknownFields != %N.unknownFields) return·false", otherName)

      for (fieldOrOneOf in type.fieldsAndFlatOneOfFieldsAndBoxedOneOfs()) {
        when (fieldOrOneOf) {
          is Field -> {
            val fieldName = localNameAllocator[fieldOrOneOf]
            if (fieldOrOneOf.useArray) {
              addStatement("if (!%1N.contentEquals(%2N.%1N)) return·false", fieldName, otherName)
            } else {
              addStatement("if (%1N != %2N.%1N) return·false", fieldName, otherName)
            }
          }

          is OneOf -> {
            val fieldName = localNameAllocator[fieldOrOneOf]
            addStatement("if (%1N != %2N.%1N) return·false", fieldName, otherName)
          }

          else -> throw IllegalArgumentException("Unexpected element: $fieldOrOneOf")
        }
      }
      addStatement("return true")
    }
    result.addCode(body)

    return result.build()
  }

  // Example:
  //
  // override fun hashCode(): Int {
  //   var result = super.hashCode
  //   if (result == 0) {
  //     result = unknownFields.hashCode()
  //     result = result * 37 + f?.hashCode()
  //     super.hashCode = result
  //   }
  //   return result
  // }
  //
  // For repeated fields, the final "0" in the example above changes to a "1"
  // in order to be the same as the system hash code for an empty list.
  //
  private fun generateHashCodeMethod(type: MessageType, nameAllocator: NameAllocator): FunSpec {
    val localNameAllocator = nameAllocator.copy()
    val resultName = localNameAllocator.newName("result")
    val result = FunSpec.builder("hashCode")
      .addModifiers(OVERRIDE)
      .returns(INT)

    if (type.fieldsAndOneOfFields.isEmpty()) {
      result.addStatement("return unknownFields.hashCode()")
      return result.build()
    }

    val body = buildCodeBlock {
      if (!mutableTypes) {
        addStatement("var %N = super.hashCode", resultName)
        beginControlFlow("if (%N == 0)", resultName)
        addStatement("%N = unknownFields.hashCode()", resultName)
      } else {
        addStatement("var %N = unknownFields.hashCode()", resultName)
      }

      for (fieldOrOneOf in type.fieldsAndFlatOneOfFieldsAndBoxedOneOfs()) {
        when (fieldOrOneOf) {
          is Field -> {
            val fieldName = localNameAllocator[fieldOrOneOf]
            add("%1N = %1N * 37 + ", resultName)
            if (fieldOrOneOf.useArray) {
              addStatement("%N.contentHashCode()", fieldName)
            } else if (fieldOrOneOf.isRepeated || fieldOrOneOf.isRequired || fieldOrOneOf.isMap || !fieldOrOneOf.acceptsNull) {
              addStatement("%N.hashCode()", fieldName)
            } else {
              addStatement("(%N?.hashCode() ?: 0)", fieldName)
            }
          }
          is OneOf -> {
            val fieldName = localNameAllocator[fieldOrOneOf]
            add("%1N = %1N * 37 + ", resultName)
            addStatement("(%N?.hashCode() ?: 0)", fieldName)
          }
          else -> throw IllegalArgumentException("Unexpected element: $fieldOrOneOf")
        }
      }

      if (!mutableTypes) {
        addStatement("super.hashCode = %N", resultName)
        endControlFlow()
      }
      addStatement("return %N", resultName)
    }
    result.addCode(body)

    return result.build()
  }

  // Example:
  //
  // fun copy(
  //   name: String = this.name,
  //   id: Int = this.id,
  //   email: String? = this.email,
  //   phone: List<PhoneNumber> = this.phone,
  //   unknownFields: ByteString = this.unknownFields
  // ): Person {
  //   return Person(name, id, email, phone, unknownFields)
  // }
  private fun generateCopyMethod(type: MessageType, nameAllocator: NameAllocator): FunSpec {
    val className = generatedTypeName(type)
    val result = FunSpec.builder("copy")
      .returns(type.typeName)
    val fieldNames = mutableListOf<String>()
    for (fieldOrOneOf in type.fieldsAndFlatOneOfFieldsAndBoxedOneOfs()) {
      when (fieldOrOneOf) {
        is Field -> {
          val fieldName = nameAllocator[fieldOrOneOf]
          result.addParameter(
            ParameterSpec.builder(fieldName, fieldOrOneOf.typeNameForMessageField)
              .defaultValue("this.%N", fieldName)
              .build(),
          )
          fieldNames += fieldName
        }
        is OneOf -> {
          val fieldName = nameAllocator[fieldOrOneOf]
          val fieldClass = type.oneOfClassFor(fieldOrOneOf, nameAllocator)
          result.addParameter(
            ParameterSpec.builder(fieldName, fieldClass)
              .defaultValue("this.%N", fieldName)
              .build(),
          )
          fieldNames += fieldName
        }
        else -> throw IllegalArgumentException("Unexpected element: $fieldOrOneOf")
      }
    }
    result.addParameter(
      ParameterSpec.builder("unknownFields", ByteString::class)
        .defaultValue("this.unknownFields")
        .build(),
    )
    fieldNames += "unknownFields"
    result.addStatement(
      "return %L",
      fieldNames
        .map { CodeBlock.of("%N", it) }
        .joinToCode(prefix = className.simpleName + "(", suffix = ")"),
    )
    return result.build()
  }

  private fun generateBuilderClass(
    type: MessageType,
    className: ClassName,
    builderClassName: ClassName,
  ): TypeSpec {
    val builder = TypeSpec.classBuilder("Builder")
      .superclass(
        Message.Builder::class.asTypeName()
          .parameterizedBy(className, builderClassName),
      )

    if (!useJavaInterop) {
      return builder
        .primaryConstructor(
          FunSpec.constructorBuilder()
            .addParameter("message", className)
            .build(),
        )
        .addProperty(
          PropertySpec.builder("message", className)
            .addModifiers(PRIVATE)
            .initializer("message")
            .build(),
        )
        .addFunction(
          FunSpec.builder("build")
            .addModifiers(OVERRIDE)
            .returns(className)
            .addStatement("return message")
            .build(),
        )
        .build()
    }

    val nameAllocator = nameAllocator(type)
    val builderClass = className.nestedClass("Builder")

    val returnBody = buildCodeBlock {
      add("return %T(⇥\n", className)
      if (buildersOnly) {
        add("builder = this,\n")
      } else {
        val missingRequiredFields = MemberName("com.squareup.wire.internal", "missingRequiredFields")
        for (fieldOrOneOf in type.fieldsAndFlatOneOfFieldsAndBoxedOneOfs()) {
          when (fieldOrOneOf) {
            is Field -> {
              val fieldName = nameAllocator[fieldOrOneOf]

              val throwExceptionBlock = if (!fieldOrOneOf.isRepeated && fieldOrOneOf.isRequired) {
                CodeBlock.of(" ?: throw %1M(%2N, %2S)", missingRequiredFields, nameAllocator[fieldOrOneOf])
              } else {
                CodeBlock.of("")
              }

              addStatement("%1N·= %1N%2L,", fieldName, throwExceptionBlock)
            }
            is OneOf -> {
              val fieldName = nameAllocator[fieldOrOneOf]
              addStatement("%1N·= %1N,", fieldName)
            }
            else -> throw IllegalArgumentException("Unexpected element: $fieldOrOneOf")
          }
        }
      }
      add("unknownFields = buildUnknownFields()")
      add("⇤\n)\n") // close the block
    }

    for (fieldOrOneOf in type.fieldsAndFlatOneOfFieldsAndBoxedOneOfs()) {
      when (fieldOrOneOf) {
        is Field -> {
          val fieldName = nameAllocator[fieldOrOneOf]

          val propertyBuilder = PropertySpec.builder(fieldName, fieldOrOneOf.typeNameForBuilderField)
            .mutable(true)
            .initializer(fieldOrOneOf.identityValue)
            .jvmFieldIf(useJavaInterop, jvmAnnotationPackage)

          builder.addProperty(propertyBuilder.build())
        }
        is OneOf -> {
          val fieldName = nameAllocator[fieldOrOneOf]
          val fieldClass = type.oneOfClassFor(fieldOrOneOf, nameAllocator)

          val propertyBuilder = PropertySpec.builder(fieldName, fieldClass)
            .mutable(true)
            .initializer(CodeBlock.of("null"))
            .jvmFieldIf(useJavaInterop, jvmAnnotationPackage)

          builder.addProperty(propertyBuilder.build())
        }
        else -> throw IllegalArgumentException("Unexpected element: $fieldOrOneOf")
      }
    }

    // TODO(Benoit) Order builder setters in the same order as the fields.
    type.fields.forEach { field ->
      builder.addFunction(builderSetter(field, nameAllocator, builderClass, oneOf = null))
    }

    type.flatOneOfs().forEach { oneOf ->
      oneOf.fields.forEach { field ->
        builder.addFunction(builderSetter(field, nameAllocator, builderClass, oneOf))
      }
    }
    for (boxOneOf in type.boxOneOfs()) {
      builder.addFunction(
        boxOneOfBuilderSetter(
          type,
          boxOneOf,
          nameAllocator,
          builderClass,
        ),
      )
    }
    for (sealedOneOf in type.sealedOneOfs()) {
      builder.addFunction(
        boxOneOfBuilderSetter(
          type,
          sealedOneOf,
          nameAllocator,
          builderClass,
        ),
      )
    }

    val buildFunction = FunSpec.builder("build")
      .addModifiers(OVERRIDE)
      .returns(className)
      .addCode(returnBody)
      .build()

    return builder.addFunction(buildFunction)
      .build()
  }

  private fun builderSetter(
    field: Field,
    nameAllocator: NameAllocator,
    builderType: TypeName,
    oneOf: OneOf?,
  ): FunSpec {
    val fieldName = nameAllocator[field]
    val funBuilder = FunSpec.builder(fieldName)
      .addParameter(fieldName, field.typeNameForBuilderSetter())
      .returns(builderType)
    if (field.documentation.isNotBlank()) {
      funBuilder.addKdoc("%L\n", field.documentation.sanitizeKdoc())
    }
    if (field.isDeprecated) {
      funBuilder.addAnnotation(
        AnnotationSpec.builder(Deprecated::class)
          .addMember("message = %S", "$fieldName is deprecated")
          .build(),
      )
    }
    if (field.isRepeated && !field.useArray) {
      val checkElementsNotNull = MemberName("com.squareup.wire.internal", "checkElementsNotNull")
      funBuilder.addStatement("%M(%N)", checkElementsNotNull, fieldName)
    }

    return funBuilder
      .addStatement("this.%1N·= %1N", fieldName)
      .apply {
        if (oneOf != null) {
          for (other in oneOf.fields) {
            if (field != other) {
              addStatement("this.%N·= null", nameAllocator[other])
            }
          }
        }
      }
      .addStatement("return this")
      .build()
  }

  private fun boxOneOfBuilderSetter(
    type: MessageType,
    oneOf: OneOf,
    nameAllocator: NameAllocator,
    builderType: TypeName,
  ): FunSpec {
    val fieldClass = type.oneOfClassFor(oneOf, nameAllocator)

    val fieldName = nameAllocator[oneOf]
    val funBuilder = FunSpec.builder(fieldName)
      .addParameter(fieldName, fieldClass)
      .returns(builderType)
    if (oneOf.documentation.isNotBlank()) {
      funBuilder.addKdoc("%L\n", oneOf.documentation.sanitizeKdoc())
    }

    return funBuilder
      .addStatement("this.%1N = %1N", fieldName)
      .addStatement("return this")
      .build()
  }

  /**
   * Example
   * ```
   * class Person(
   *   val name: String,
   *   val email: String? = null,
   *   val phone: List<PhoneNumber> = emptyList(),
   *   unknownFields: ByteString = ByteString.EMPTY
   * )
   * ```
   */
  private fun addMessageConstructor(message: MessageType, classBuilder: TypeSpec.Builder) {
    val constructorBuilder = FunSpec.constructorBuilder()
    val nameAllocator = nameAllocator(message)
    val byteClass = ProtoType.BYTES.typeName

    val parametersAndProperties = parametersAndProperties(message, nameAllocator)
    for ((parameter, property) in parametersAndProperties) {
      constructorBuilder.addParameter(parameter)
      classBuilder.addProperty(property)
    }

    val unknownFields = nameAllocator["unknownFields"]
    constructorBuilder.addParameter(
      ParameterSpec.builder(unknownFields, byteClass)
        .defaultValue("%T.EMPTY", byteClass)
        .build(),
    )
    if (mutableTypes) {
      classBuilder.addProperty(
        PropertySpec.builder(unknownFields, byteClass)
          .addModifiers(OVERRIDE)
          .mutable(true)
          .initializer(unknownFields)
          .build(),
      )
    }
    classBuilder.primaryConstructor(constructorBuilder.build())
  }

  /**
   * Example
   * ```
   * class Person private constructor(
   *   val builder: Person.Builder,
   *   unknownFields: ByteString = ByteString.EMPTY,
   * )
   * ```
   */
  private fun addBuilderOnlyConstructor(message: MessageType, classBuilder: TypeSpec.Builder) {
    val constructorBuilder = FunSpec.constructorBuilder()
    val nameAllocator = nameAllocator(message)
    val byteClass = ProtoType.BYTES.typeName

    constructorBuilder.addModifiers(PRIVATE)
    val className = message.typeName as ClassName
    val builderClassName = className.nestedClass("Builder")

    val parametersAndProperties = parametersAndProperties(message, nameAllocator)
    for ((_, property) in parametersAndProperties) {
      classBuilder.addProperty(property)
    }
    constructorBuilder.addParameter(
      ParameterSpec.builder("builder", builderClassName).build(),
    )

    val unknownFields = nameAllocator["unknownFields"]
    constructorBuilder.addParameter(
      ParameterSpec.builder(unknownFields, byteClass)
        .defaultValue("%T.EMPTY", byteClass)
        .build(),
    )

    classBuilder.primaryConstructor(constructorBuilder.build())
  }

  private fun parametersAndProperties(
    message: MessageType,
    nameAllocator: NameAllocator,
  ): List<Pair<ParameterSpec, PropertySpec>> {
    val result = mutableListOf<Pair<ParameterSpec, PropertySpec>>()

    var schemaIndex = 0
    for (fieldOrOneOf in message.fieldsAndFlatOneOfFieldsAndBoxedOneOfs()) {
      when (fieldOrOneOf) {
        is Field -> result.add(
          constructorParameterAndProperty(
            message = message,
            field = fieldOrOneOf,
            nameAllocator = nameAllocator,
            schemaIndex = schemaIndex++,
          ),
        )
        is OneOf -> result.add(
          constructorParameterAndProperty(
            message = message,
            oneOf = fieldOrOneOf,
            nameAllocator = nameAllocator,
            schemaIndex = schemaIndex++,
          ),
        )
        else -> throw IllegalArgumentException("Unexpected element: $fieldOrOneOf")
      }
    }

    return result
  }

  private fun constructorParameterAndProperty(
    message: MessageType,
    field: Field,
    nameAllocator: NameAllocator,
    schemaIndex: Int?,
  ): Pair<ParameterSpec, PropertySpec> {
    val fieldClass = field.typeNameForMessageField
    val fieldName = nameAllocator[field]

    val parameterSpec = ParameterSpec.builder(fieldName, fieldClass)
    if (!field.isRequired) {
      parameterSpec.defaultValue(field.identityValue)
    }

    val initializer = when {
      field.type!!.valueType?.isStruct == true -> {
        CodeBlock.of(
          if (buildersOnly) "%M(%S, builder.%N)" else "%M(%S, %N)",
          MemberName("com.squareup.wire.internal", "immutableCopyOfMapWithStructValues"),
          fieldName,
          fieldName,
        )
      }
      field.type!!.isStruct -> {
        CodeBlock.of(
          if (buildersOnly) "%M(%S, builder.%N)" else "%M(%S, %N)",
          MemberName("com.squareup.wire.internal", "immutableCopyOfStruct"),
          fieldName,
          fieldName,
        )
      }
      field.isPacked && field.isScalar && field.useArray -> {
        CodeBlock.of(if (buildersOnly) "builder.$fieldName" else fieldName)
      }
      field.isRepeated || field.isMap -> {
        if (mutableTypes || !makeImmutableCopies) {
          // For mutable types, don't bother using immutableCopyOf(...)
          CodeBlock.of("%N", fieldName)
        } else {
          CodeBlock.of(
            if (buildersOnly) "%M(%S, builder.%N)" else "%M(%S, %N)",
            MemberName("com.squareup.wire.internal", "immutableCopyOf"),
            fieldName,
            fieldName,
          )
        }
      }
      !field.isRepeated && !field.isMap && field.isRequired && buildersOnly -> {
        CodeBlock.of("builder.%N!!", fieldName)
      }
      else -> CodeBlock.of(if (buildersOnly) "builder.%N" else "%N", fieldName)
    }

    val propertySpec = PropertySpec.builder(fieldName, fieldClass)
      .mutable(mutableTypes)
      .initializer(initializer)
      .apply {
        if (field.isDeprecated) {
          addAnnotation(
            AnnotationSpec.builder(Deprecated::class)
              .addMember("message = %S", "$fieldName is deprecated")
              .build(),
          )
        }
        for (annotation in optionAnnotations(field.options)) {
          addAnnotation(annotation)
        }
        addAnnotation(wireFieldAnnotation(message, field, schemaIndex))
        jvmFieldIf(useJavaInterop, jvmAnnotationPackage)
        if (field.documentation.isNotBlank()) {
          addKdoc("%L\n", field.documentation.sanitizeKdoc())
        }
        if (field.isExtension) {
          addKdoc(
            "Extension source: %L\n",
            field.location.withPathOnly().toString().sanitizeKdoc(),
          )
        }
      }
    return parameterSpec.build() to propertySpec.build()
  }

  private fun constructorParameterAndProperty(
    message: MessageType,
    oneOf: OneOf,
    nameAllocator: NameAllocator,
    schemaIndex: Int,
  ): Pair<ParameterSpec, PropertySpec> {
    val fieldClass = message.oneOfClassFor(oneOf, nameAllocator)
    val fieldName = nameAllocator[oneOf]

    val parameterSpec = ParameterSpec.builder(fieldName, fieldClass)
    parameterSpec.defaultValue(CodeBlock.of("null"))

    val propertySpec = PropertySpec.builder(fieldName, fieldClass)
      .mutable(mutableTypes)
      .initializer(CodeBlock.of(if (buildersOnly) "builder.%N" else "%N", fieldName))
      .jvmFieldIf(useJavaInterop, jvmAnnotationPackage)
      .apply {
        if (!buildersOnly) {
          // The reflective builder uses the schema index to place the oneof in the constructor.
          val annotationClass = if (oneOf in message.sealedOneOfs()) WireSealedOneof::class else WireBoxedOneof::class
          addAnnotation(
            AnnotationSpec.builder(annotationClass)
              .useSiteTarget(AnnotationSpec.UseSiteTarget.FIELD)
              .addMember("schemaIndex = %L", schemaIndex)
              .build(),
          )
        }
        if (oneOf.documentation.isNotBlank()) {
          addKdoc("%L\n", oneOf.documentation.sanitizeKdoc())
        }
      }

    return parameterSpec.build() to propertySpec.build()
  }

  private fun wireFieldAnnotation(
    message: MessageType,
    field: Field,
    schemaIndex: Int?,
  ): AnnotationSpec = AnnotationSpec.builder(WireField::class)
    .useSiteTarget(FIELD)
    .addMember("tag = %L", field.tag)
    .apply {
      if (field.type!!.isMap) {
        addMember("keyAdapter = %S", field.type!!.keyType!!.adapterString())
        addMember("adapter = %S", field.type!!.valueType!!.adapterString())
      } else {
        addMember("adapter = %S", field.type!!.adapterString(field.useArray))
      }
    }
    .apply {
      val wireFieldLabel: WireField.Label? =
        when (field.encodeMode!!) {
          EncodeMode.REQUIRED -> WireField.Label.REQUIRED
          EncodeMode.OMIT_IDENTITY -> {
            // Wrapper types don't omit identity values on JSON as other proto3 messages would.
            if (field.type!!.isWrapper) {
              null
            } else {
              WireField.Label.OMIT_IDENTITY
            }
          }
          EncodeMode.REPEATED -> WireField.Label.REPEATED
          EncodeMode.PACKED -> WireField.Label.PACKED
          EncodeMode.MAP,
          EncodeMode.NULL_IF_ABSENT,
          -> null
        }
      if (wireFieldLabel != null) {
        addMember("label = %T.%L", WireField.Label::class, wireFieldLabel)
      }
    }
    .apply { if (field.isRedacted) addMember("redacted = true") }
    .apply {
      val generatedName = nameAllocator(message)[field]
      if (generatedName != field.name) {
        addMember("declaredName = %S", field.name)
      }
    }
    .apply {
      if (field.jsonName != field.name) {
        addMember("jsonName = %S", field.jsonName!!)
      }
    }
    .apply {
      if (field.isOneOf) {
        val oneofName = message.oneOfs.first { it.fields.contains(field) }.name
        addMember("oneofName = %S", oneofName)
      }
    }
    .apply {
      if (schemaIndex != null) {
        addMember("schemaIndex = %L", schemaIndex)
      }
    }
    .build()

  private fun wireEnumConstantAnnotation(enum: EnumType, constant: EnumConstant): AnnotationSpec? {
    return AnnotationSpec.builder(WireEnumConstant::class)
      .apply {
        val generatedName = nameAllocator(enum)[constant]
        if (generatedName == constant.name) return null

        addMember("declaredName = %S", constant.name)
      }
      .build()
  }

  private fun generateToStringMethod(type: MessageType, nameAllocator: NameAllocator): FunSpec {
    val sanitizeMember = MemberName("com.squareup.wire.internal", "sanitize")
    val localNameAllocator = nameAllocator.copy()
    val className = generatedTypeName(type)
    val fieldsAndOneOfs = type.fieldsAndFlatOneOfFieldsAndBoxedOneOfs()
    val body = buildCodeBlock {
      if (fieldsAndOneOfs.isEmpty()) {
        addStatement("return %S", className.simpleName + "{}")
      } else {
        val resultName = localNameAllocator.newName("result")
        addStatement("val %N = mutableListOf<%T>()", resultName, STRING)

        for (fieldOrOneOf in fieldsAndOneOfs) {
          when (fieldOrOneOf) {
            is Field -> {
              val fieldName = localNameAllocator[fieldOrOneOf]
              when {
                fieldOrOneOf.isRepeated || fieldOrOneOf.isMap -> {
                  add("if (%N.isNotEmpty()) ", fieldName)
                }
                fieldOrOneOf.acceptsNull -> {
                  add("if (%N != null) ", fieldName)
                }
              }
              addStatement(
                "%N += %P",
                resultName,
                buildCodeBlock {
                  add(fieldName)
                  if (fieldOrOneOf.isRedacted) {
                    add("=$DOUBLE_FULL_BLOCK")
                  } else {
                    if (fieldOrOneOf.type == ProtoType.STRING) {
                      if (mutableTypes && !fieldOrOneOf.isRepeated) {
                        add("=\${%M(%N!!)}", sanitizeMember, fieldName)
                      } else {
                        add("=\${%M(%N)}", sanitizeMember, fieldName)
                      }
                    } else if (fieldOrOneOf.isMap &&
                      (fieldOrOneOf.type!!.keyType!!.printsStrings || fieldOrOneOf.type!!.valueType!!.printsStrings)
                    ) {
                      add("=\${%M(%N)}", sanitizeMember, fieldName)
                    } else if (fieldOrOneOf.type!!.printsNestedStrings) {
                      add("=\${%M(%N)}", MemberName("com.squareup.wire.internal", "sanitizeAny"), fieldName)
                    } else if (fieldOrOneOf.useArray) {
                      add("=\${")
                      add("%N", fieldName)
                      add(".contentToString()")
                      add("}")
                    } else {
                      add("=\$")
                      add("%N", fieldName)
                    }
                  }
                },
              )
            }
            is OneOf -> {
              val fieldName = localNameAllocator[fieldOrOneOf]
              add("if (%N != null) ", fieldName)
              addStatement(
                "%N += %P",
                resultName,
                buildCodeBlock {
                  add(fieldName)
                  if (fieldOrOneOf.fields.any { it.isRedacted }) {
                    add("=$DOUBLE_FULL_BLOCK")
                  } else {
                    add("=\$")
                    add("%N", fieldName)
                  }
                },
              )
            }
            else -> throw IllegalArgumentException("Unexpected element: $fieldOrOneOf")
          }
        }

        addStatement(
          "return %N.joinToString(prefix = %S, separator = %S, postfix = %S)",
          resultName,
          className.simpleName + "{",
          ", ",
          "}",
        )
      }
    }
    return FunSpec.builder("toString")
      .addModifiers(OVERRIDE)
      .returns(String::class)
      .addCode(body)
      .build()
  }

  private fun addDefaultFields(
    type: MessageType,
    companionBuilder: TypeSpec.Builder,
    nameAllocator: NameAllocator,
  ) {
    for (field in type.fieldsAndFlatOneOfFieldsAndBoxedOneOfs().filterIsInstance<Field>()) {
      val default = field.default ?: continue

      val fieldName = "DEFAULT_" + nameAllocator[field].uppercase(Locale.US)
      val fieldType = field.typeNameForMessageField.copy(nullable = false)
      val fieldValue = defaultFieldInitializer(field.type!!, default)
      companionBuilder.addProperty(
        PropertySpec.builder(fieldName, fieldType)
          .apply {
            if (field.type!!.isScalar && field.type != ProtoType.BYTES) {
              addModifiers(CONST)
            } else {
              addAnnotation(ClassName(jvmAnnotationPackage, "JvmField"))
            }
          }
          .initializer(fieldValue)
          .build(),
      )
    }
  }

  /**
   * Returns a string literal for [this]. A surrogate that has no partner is written as a `\u`
   * escape, as `%S` would write it as is and a source file in UTF-8 cannot hold it.
   *
   * The result is a block that holds the literal as its only argument. KotlinPoet removes the
   * trailing newlines of the last `String` argument of a property initializer. A nested block is
   * not changed, so a default that ends with a newline keeps it.
   */
  private fun String.toStringLiteral(): CodeBlock = CodeBlock.of("%L", toStringLiteralParts())

  private fun String.toStringLiteralParts(): CodeBlock {
    val parts = mutableListOf<CodeBlock>()
    val text = StringBuilder()
    var i = 0
    while (i < length) {
      val c = this[i]
      when {
        c.isHighSurrogate() && i + 1 < length && this[i + 1].isLowSurrogate() -> {
          text.append(c).append(this[i + 1])
          i += 2
        }

        c.isSurrogate() -> {
          if (text.isNotEmpty()) parts += CodeBlock.of("%S", text.toString())
          text.clear()
          parts += CodeBlock.of("%L", "\"\\u" + c.code.toString(16).padStart(4, '0') + "\"")
          i++
        }

        else -> {
          text.append(c)
          i++
        }
      }
    }
    if (parts.isEmpty()) return CodeBlock.of("%S", this)
    if (text.isNotEmpty()) parts += CodeBlock.of("%S", text.toString())
    return parts.joinToCode("·+·")
  }

  private fun defaultFieldInitializer(
    protoType: ProtoType,
    defaultValue: Any,
    annotation: Boolean = false,
  ): CodeBlock {
    val typeName = protoType.typeName
    return when {
      defaultValue is List<*> -> {
        if (annotation) {
          defaultValue.toArrayFieldInitializer(protoType)
        } else {
          defaultValue.toListFieldInitializer(protoType)
        }
      }
      defaultValue is Map<*, *> -> defaultValue.toMapFieldInitializer(protoType)
      typeName == BOOLEAN -> CodeBlock.of("%L", defaultValue)
      typeName == INT -> defaultValue.toIntFieldInitializer()
      typeName == LONG -> defaultValue.toLongFieldInitializer()
      typeName == FLOAT -> defaultValue.toFloatFieldInitializer()
      typeName == DOUBLE -> defaultValue.toDoubleFieldInitializer()
      typeName == STRING -> defaultValue.toString().toStringLiteral()
      typeName == ByteString::class.asTypeName() -> CodeBlock.of(
        "%S.%M()!!",
        defaultValue.toString().encode(charset = Charsets.ISO_8859_1).base64(),
        ByteString.Companion::class.asClassName().member("decodeBase64"),
      )
      protoType.isEnum -> CodeBlock.of("%T.%L", typeName, defaultValue)
      else -> throw IllegalStateException("$protoType is not an allowed scalar type")
    }
  }

  private fun List<*>.toListFieldInitializer(protoType: ProtoType): CodeBlock = buildCodeBlock {
    add("listOf(")
    var first = true
    forEach {
      if (!first) add(",")
      first = false
      add("\n⇥%L⇤", defaultFieldInitializer(protoType, it!!))
    }
    add("\n)")
  }

  private fun List<*>.toArrayFieldInitializer(protoType: ProtoType): CodeBlock = buildCodeBlock {
    // We use named parameters so that the call-site compiles when the annotation has been
    // generated as a Java interface, and not Kotlin.
    add("value = [")
    var first = true
    forEach {
      if (!first) add(",")
      first = false
      add("\n⇥%L⇤", defaultFieldInitializer(protoType, it!!))
    }
    add("\n]")
  }

  private fun Map<*, *>.toMapFieldInitializer(protoType: ProtoType): CodeBlock = buildCodeBlock {
    add("%T(", protoType.typeName)
    var first = true
    entries.forEach { entry ->
      val field = schema.getField(entry.key as ProtoMember)!!
      val valueInitializer = defaultFieldInitializer(field.type!!, entry.value!!)
      val nameAllocator = nameAllocator(schema.getType(protoType)!!)
      if (!first) add(",")
      first = false
      add("\n⇥%N·= %L⇤", nameAllocator[field], valueInitializer)
    }
    add("\n)")
  }

  private fun Any.toIntFieldInitializer(): CodeBlock = when (val int = optionValueToInt(this)) {
    Int.MIN_VALUE -> CodeBlock.of("%T.MIN_VALUE", INT)
    Int.MAX_VALUE -> CodeBlock.of("%T.MAX_VALUE", INT)
    else -> CodeBlock.of("%L", int)
  }

  private fun Any.toLongFieldInitializer(): CodeBlock = when (val long = optionValueToLong(this)) {
    Long.MIN_VALUE -> CodeBlock.of("%T.MIN_VALUE", LONG)
    Long.MAX_VALUE -> CodeBlock.of("%T.MAX_VALUE", LONG)
    else -> CodeBlock.of("%LL", long)
  }

  private fun Any.toFloatFieldInitializer(): CodeBlock = when (this) {
    "inf" -> CodeBlock.of("Float.POSITIVE_INFINITY")
    "-inf" -> CodeBlock.of("Float.NEGATIVE_INFINITY")
    "nan" -> CodeBlock.of("Float.NaN")
    "-nan" -> CodeBlock.of("Float.NaN")
    else -> CodeBlock.of("%Lf", this.toString())
  }

  private fun Any.toDoubleFieldInitializer(): CodeBlock = when (this) {
    "inf" -> CodeBlock.of("Double.POSITIVE_INFINITY")
    "-inf" -> CodeBlock.of("Double.NEGATIVE_INFINITY")
    "nan" -> CodeBlock.of("Double.NaN")
    "-nan" -> CodeBlock.of("Double.NaN")
    else -> CodeBlock.of("%L", this.toString().toDouble())
  }

  /**
   * Example
   * ```
   * companion object {
   *  @JvmField
   *  val ADAPTER : ProtoAdapter<Person> = object : ProtoAdapter<Person>(
   *    FieldEncoding.LENGTH_DELIMITED,
   *    Person::class,
   *    "square.github.io/wire/unknown",
   *    Syntax.PROTO_3,
   *    null,
   *    "com/squareup/wire/path.proto",
   *  ) {
   *    override fun encodedSize(value: Person): Int { .. }
   *    override fun encode(writer: ProtoWriter, value: Person) { .. }
   *    override fun decode(reader: ProtoReader): Person { .. }
   *    override fun redact(value: Person): Person? { .. }
   *  }
   * }
   * ```
   */
  private fun addAdapter(type: MessageType, companionObjBuilder: TypeSpec.Builder) {
    val nameAllocator = nameAllocator(type)
    val parentClassName = generatedTypeName(type)
    val adapterName = nameAllocator["ADAPTER"]

    val adapterObject = TypeSpec.anonymousClassBuilder()
      .superclass(ProtoAdapter::class.asClassName().parameterizedBy(parentClassName))
      .addSuperclassConstructorParameter(
        "\n⇥%T.LENGTH_DELIMITED,\n" +
          "%T::class,\n" +
          "%S,\n" +
          "%M,\n" +
          "null,\n" +
          "%S\n⇤",
        FieldEncoding::class.asClassName(),
        parentClassName,
        type.type.typeUrl!!,
        MemberName(Syntax::class.asClassName(), type.syntax.name),
        type.location.path,
      )
      .addFunction(encodedSizeFun(type))
      .addFunction(encodeFun(type, reverse = false))
      .addFunction(encodeFun(type, reverse = true))
      .addFunction(decodeFun(PROTO_READER, type))
      .apply {
        if (emitProtoReader32) {
          addFunction(decodeFun(PROTO_READER_32, type))
        }
      }
      .addFunctions(redactFunctions(type))

    for (field in type.fields) {
      if (field.isMap) {
        adapterObject.addProperty(field.toProtoAdapterPropertySpec())
      }
    }

    val adapterType = ProtoAdapter::class.asClassName().parameterizedBy(parentClassName)

    companionObjBuilder.addProperty(
      PropertySpec.builder(adapterName, adapterType)
        .addAnnotation(ClassName(jvmAnnotationPackage, "JvmField"))
        .initializer("%L", adapterObject.build())
        .build(),
    )
  }

  private fun Field.toProtoAdapterPropertySpec(): PropertySpec {
    val adapterType = ProtoAdapter::class.asTypeName()
      .parameterizedBy(
        Map::class.asTypeName()
          .parameterizedBy(keyType.typeName, valueType.typeName),
      )

    // Map adapters have to be lazy in order to avoid a circular reference when its value type
    // is the same as its enclosing type.
    return PropertySpec.builder("${name}Adapter", adapterType, PRIVATE)
      .delegate(
        "%M·{ %T.newMapAdapter(%L, %L) }",
        MemberName("kotlin", "lazy"),
        ProtoAdapter::class,
        keyType.getAdapterName(),
        valueType.getAdapterName(),
      )
      .build()
  }

  private fun encodedSizeFun(message: MessageType): FunSpec {
    val className = generatedTypeName(message)
    val localNameAllocator = nameAllocator(message).copy()
    val sizeName = localNameAllocator.newName("size")

    val body = buildCodeBlock {
      val fieldsAndOneOfs = message.fieldsAndFlatOneOfFieldsAndBoxedOneOfs()
      if (fieldsAndOneOfs.isEmpty()) {
        addStatement("return value.unknownFields.size")
        return@buildCodeBlock
      }
      addStatement("var %N = value.unknownFields.size", sizeName)
      for (fieldOrOneOf in fieldsAndOneOfs) {
        when (fieldOrOneOf) {
          is Field -> {
            val fieldName = localNameAllocator[fieldOrOneOf]
            if (fieldOrOneOf.encodeMode == EncodeMode.OMIT_IDENTITY) {
              beginControlFlow(fieldEqualsIdentityBlock(fieldOrOneOf, fieldName).toString())
            }
            addStatement(
              "%N += %L.encodedSizeWithTag(%L, value.%N)",
              sizeName,
              adapterFor(fieldOrOneOf),
              fieldOrOneOf.tag,
              fieldName,
            )
            if (fieldOrOneOf.encodeMode == EncodeMode.OMIT_IDENTITY) {
              endControlFlow()
            }
          }
          is OneOf -> {
            val fieldName = localNameAllocator[fieldOrOneOf]
            if (fieldOrOneOf in message.sealedOneOfs()) {
              val sealedClassName = (message.typeName as ClassName)
                .nestedClass(localNameAllocator[boxedOneOfClassName(fieldOrOneOf.name)])
              val subclassNameAllocator = sealedSubclassNameAllocator(fieldOrOneOf)
              beginControlFlow("when (val %N = value.%N)", fieldName, fieldName)
              for (field in fieldOrOneOf.fields) {
                val subclassType = sealedClassName.nestedClass(subclassNameAllocator[field])
                addStatement(
                  "is %T -> %N += %L.encodedSizeWithTag(%L, %N.value)",
                  subclassType,
                  sizeName,
                  adapterFor(field),
                  field.tag,
                  fieldName,
                )
              }
              addStatement("null -> {}")
              endControlFlow()
            } else {
              add("if (value.%1N != %2L) ", fieldName, "null")
              addStatement("%N += value.%N.encodedSizeWithTag()", sizeName, fieldName)
            }
          }
          else -> throw IllegalArgumentException("Unexpected element: $fieldOrOneOf")
        }
      }
      addStatement("return %N", sizeName)
    }
    return FunSpec.builder("encodedSize")
      .addParameter("value", className)
      .returns(Int::class)
      .addCode(body)
      .addModifiers(OVERRIDE)
      .build()
  }

  private fun adapterFor(field: Field) = buildCodeBlock {
    if (field.useArray) {
      add(field.arrayAdapterForType)
    } else {
      add("%L", field.getAdapterName())
      if (field.isPacked) {
        add(".asPacked()")
      } else if (field.isRepeated) {
        add(".asRepeated()")
      }
    }
  }

  private fun encodeFun(message: MessageType, reverse: Boolean): FunSpec {
    val className = generatedTypeName(message)
    val encodeCalls = mutableListOf<CodeBlock>()
    val nameAllocator = nameAllocator(message)

    val segments = encodeSegments(message)
    val runsByOneOf = segments.filterIsInstance<EncodeSegment.OneOfRun>().groupBy { it.oneOf }
    for (segment in segments) {
      if (segment is EncodeSegment.OneOfRun) {
        val runs = runsByOneOf.getValue(segment.oneOf)
        encodeCalls += oneOfRunEncodeCall(message, runs, segment, nameAllocator)
        continue
      }
      val field = (segment as EncodeSegment.Single).field
      val fieldName = nameAllocator[field]
      val enumType = schema.getType(field.type!!) as? EnumType?
      encodeCalls += buildCodeBlock {
        if (field.encodeMode == EncodeMode.OMIT_IDENTITY) {
          beginControlFlow(fieldEqualsIdentityBlock(field, fieldName).toString())
        }
        if (field.useArray && reverse) {
          val encodeArray = MemberName(
            "com.squareup.wire.internal",
            "encodeArray_${field.type!!.simpleName}",
          )
          addStatement(
            "%M(value.%N, writer, %L)",
            encodeArray,
            fieldName,
            field.tag,
          )
        } else {
          addStatement(
            "%L.encodeWithTag(writer, %L, value.%N)",
            adapterFor(field),
            field.tag,
            fieldName,
          )
        }
        if (field.encodeMode == EncodeMode.OMIT_IDENTITY) {
          endControlFlow()
        }
      }
    }
    encodeCalls += buildCodeBlock {
      addStatement("writer.writeBytes(value.unknownFields)")
    }
    if (reverse) {
      encodeCalls.reverse()
    }
    val body = buildCodeBlock {
      for (encodeCall in encodeCalls) {
        add(encodeCall)
      }
    }

    return FunSpec.builder("encode")
      .addParameter("writer", if (reverse) ReverseProtoWriter::class else ProtoWriter::class)
      .addParameter("value", className)
      .addCode(body)
      .addModifiers(OVERRIDE)
      .build()
  }

  /** One encode statement: a single field, or consecutive fields of a boxed or sealed oneof. */
  private sealed class EncodeSegment {
    class Single(val field: Field) : EncodeSegment()
    class OneOfRun(val oneOf: OneOf, val fields: MutableList<Field>) : EncodeSegment()
  }

  /**
   * Returns the order in which `encode` writes fields. By default, it writes plain and flat oneof
   * fields in declaration order, then boxed and sealed oneofs. With [encodeInTagOrder], it writes
   * all fields in ascending tag order, like protoc. A boxed or sealed oneof then becomes one segment
   * per run of its fields that no other field interrupts.
   */
  private fun encodeSegments(message: MessageType): List<EncodeSegment> {
    val singles = (message.fields + message.flatOneOfs().flatMap { it.fields })
      .map { EncodeSegment.Single(it) }
    val wrappedOneOfs = message.boxOneOfs() + message.sealedOneOfs()
    if (!encodeInTagOrder) {
      return singles + wrappedOneOfs.map { EncodeSegment.OneOfRun(it, it.fields.toMutableList()) }
    }
    val units = singles.map { it.field to null } +
      wrappedOneOfs.flatMap { oneOf -> oneOf.fields.map { it to oneOf } }
    val result = mutableListOf<EncodeSegment>()
    for ((field, oneOf) in units.sortedBy { it.first.tag }) {
      val last = result.lastOrNull()
      when {
        oneOf == null -> result += EncodeSegment.Single(field)
        last is EncodeSegment.OneOfRun && last.oneOf == oneOf -> last.fields += field
        else -> result += EncodeSegment.OneOfRun(oneOf, mutableListOf(field))
      }
    }
    return result
  }

  private fun oneOfRunEncodeCall(
    message: MessageType,
    runs: List<EncodeSegment.OneOfRun>,
    run: EncodeSegment.OneOfRun,
    nameAllocator: NameAllocator,
  ): CodeBlock {
    val oneOf = run.oneOf
    val fieldName = nameAllocator[oneOf]
    val isWholeOneOf = run.fields.size == oneOf.fields.size
    if (oneOf in message.boxOneOfs()) {
      return buildCodeBlock {
        if (isWholeOneOf) {
          add("if (value.%N != %L) ", fieldName, "null")
          addStatement("value.%N.encodeWithTag(writer)", fieldName)
        } else {
          // No other field has a tag between the first and last tag of a run.
          if (run === runs.last()) {
            // Also write a custom key that is in no run, because encodedSize counts it.
            val otherRuns = runs.dropLast(1).joinToString(" && ") {
              "it.key.tag !in ${it.fields.first().tag}..${it.fields.last().tag}"
            }
            addStatement("value.%N?.takeIf { %L }?.encodeWithTag(writer)", fieldName, otherRuns)
          } else {
            addStatement(
              "value.%N?.takeIf { it.key.tag in %L..%L }?.encodeWithTag(writer)",
              fieldName,
              run.fields.first().tag,
              run.fields.last().tag,
            )
          }
        }
      }
    }
    val sealedClassName = (message.typeName as ClassName)
      .nestedClass(nameAllocator[boxedOneOfClassName(oneOf.name)])
    val subclassNameAllocator = sealedSubclassNameAllocator(oneOf)
    return buildCodeBlock {
      beginControlFlow("when (val %N = value.%N)", fieldName, fieldName)
      for (field in run.fields) {
        val subclassType = sealedClassName.nestedClass(subclassNameAllocator[field])
        addStatement(
          "is %T -> %L.encodeWithTag(writer, %L, %N.value)",
          subclassType,
          adapterFor(field),
          field.tag,
          fieldName,
        )
      }
      addStatement(if (isWholeOneOf) "null -> {}" else "else -> {}")
      endControlFlow()
    }
  }

  private fun decodeFun(protoReaderType: ClassName, message: MessageType): FunSpec {
    val className = typeToKotlinName.getValue(message.type)
    val nameAllocator = nameAllocator(message).copy()
    // Each flat oneof with multiple fields gets a local variable which tracks the tag of the last
    // decoded field of that oneof. Each decoding branch resets at most its own field, and the
    // constructor call keeps the last decoded field only. Resetting all other fields of the oneof
    // in every branch instead would emit code quadratic in the number of fields, which can exceed
    // the JVM method size limit on large oneofs.
    val oneOfTagNames: Map<OneOf, String> = if (buildersOnly) {
      emptyMap()
    } else {
      message.flatOneOfs()
        .filter { it.fields.size > 1 }
        .associateWith { nameAllocator.newName(it.name + "_tag") }
    }
    // The builder's fields will be of immutable types. In order to optimize decoding, we'll create
    // mutable collections into which values will be aggregated to later be set to the builder via
    // its setters.
    val collectionFields =
      message.fieldsAndFlatOneOfFieldsAndBoxedOneOfs()
        .filterIsInstance<Field>()
        .filter { field ->
          field.encodeMode == EncodeMode.REPEATED ||
            field.encodeMode == EncodeMode.PACKED ||
            field.encodeMode == EncodeMode.MAP
        }

    // Later occurrences of a singular message field are kept as bytes and merged once after the
    // last tag, so that decoding is linear in the size of the input. This adds code to decode(),
    // and the JVM does not compile methods that are too large, so messages with many such fields
    // merge each occurrence as it arrives instead. The runtime limits the work that takes.
    //
    // A boxed oneof with a message member counts once, because one runtime call decodes and
    // another one merges, whatever the number of members.
    val mergedFieldCandidates = message.fieldsAndFlatOneOfFieldsAndBoxedOneOfs()
      .filterIsInstance<Field>()
      .filter { it.isMergedMessage }
    val mergedBoxedOneOfs = message.boxOneOfs().filter { oneOf -> oneOf.fields.any { it.type!!.isMessage } }
    val deferredCount = mergedFieldCandidates.size + mergedBoxedOneOfs.size
    val deferMerges = deferredCount in 1..MAX_DEFERRED_MERGE_FIELDS
    val mergedFields = if (deferMerges) mergedFieldCandidates else emptyList()

    // Each message member of a sealed oneof adds a branch to decode() and another one after the
    // last tag. Together they cost about as much as three singular message fields, and one of the
    // three is the branch that every member already had. A message whose fields, deferred merges,
    // and sealed members add up to more than the limit keeps the code that decodes the last
    // occurrence of a member only. Larger code could exceed the JVM method size limits.
    val mergedSealedFields = message.sealedOneOfs().flatMap { oneOf -> oneOf.fields.filter { it.type!!.isMessage } }
    val mergeSealedOneOfs = mergedSealedFields.isNotEmpty() &&
      deferredCount <= MAX_DEFERRED_MERGE_FIELDS &&
      message.fieldsAndOneOfFields.size + deferredCount + SEALED_MERGE_EXTRA_WEIGHT * mergedSealedFields.size <=
      MAX_DEFERRED_MERGE_FIELDS
    val finishMerges = deferMerges || mergeSealedOneOfs

    val declarationBody = buildCodeBlock {
      if (buildersOnly) {
        addStatement("val builder = Builder()")
        for (field in collectionFields) {
          val fieldName = nameAllocator[field]
          val fieldDeclaration: CodeBlock = field.getDeclaration(fieldName)
          addStatement("%L", fieldDeclaration)
        }
      } else {
        for (fieldOrOneOf in message.fieldsAndFlatOneOfFieldsAndBoxedOneOfs()) {
          when (fieldOrOneOf) {
            is Field -> {
              val fieldName = nameAllocator[fieldOrOneOf]
              val fieldDeclaration: CodeBlock = fieldOrOneOf.getDeclaration(fieldName)
              addStatement("%L", fieldDeclaration)
            }
            is OneOf -> {
              val fieldName = nameAllocator[fieldOrOneOf]
              val fieldClass = message.oneOfClassFor(fieldOrOneOf, nameAllocator)
              val fieldDeclaration = CodeBlock.of("var %N: %T = %L", fieldName, fieldClass, "null")
              addStatement("%L", fieldDeclaration)
            }
            else -> throw IllegalArgumentException("Unexpected element: $fieldOrOneOf")
          }
        }
        for (tagName in oneOfTagNames.values) {
          addStatement("var %N: %T = 0", tagName, INT)
        }
      }
    }

    val returnBody = buildCodeBlock {
      addStatement("return·%T(⇥", className)

      val missingRequiredFields = MemberName("com.squareup.wire.internal", "missingRequiredFields")

      if (buildersOnly) {
        add("builder = builder")
        if (collectionFields.isNotEmpty()) {
          add("⇥")
          for (field in collectionFields) {
            val fieldName = nameAllocator[field]
            if (field.isPacked && field.isScalar) {
              if (field.useArray) {
                add("\n.%1N(%1N?.toArray() ?: %2L)", fieldName, field.emptyPrimitiveArrayForType)
              } else {
                add("\n.%1N(%1N ?: listOf())", fieldName)
              }
            } else {
              add("\n.%1N(%1N)", fieldName)
            }
          }
          add("⇤")
        }
        add(",\n")
      } else {
        for (fieldOrOneOf in message.fieldsAndFlatOneOfFieldsAndBoxedOneOfs()) {
          when (fieldOrOneOf) {
            is Field -> {
              val fieldName = nameAllocator[fieldOrOneOf]

              val throwExceptionBlock =
                if (!fieldOrOneOf.isRepeated && !fieldOrOneOf.isMap && fieldOrOneOf.isRequired) {
                  CodeBlock.of(
                    " ?: throw %1M(%2N, %3S)",
                    missingRequiredFields,
                    fieldName,
                    fieldOrOneOf.name,
                  )
                } else {
                  CodeBlock.of("")
                }

              val oneOfTagName = message.flatOneOfs()
                .firstOrNull { fieldOrOneOf in it.fields }
                ?.let { oneOfTagNames[it] }

              if (fieldOrOneOf.isPacked && fieldOrOneOf.isScalar) {
                if (fieldOrOneOf.useArray) {
                  addStatement("%1N = %1N?.toArray() ?: %2L,", fieldName, fieldOrOneOf.emptyPrimitiveArrayForType)
                } else {
                  addStatement("%1N = %1N ?: listOf(),", fieldName)
                }
              } else if (oneOfTagName != null) {
                addStatement("%1N = if (%2N == %3L) %1N else null,", fieldName, oneOfTagName, fieldOrOneOf.tag)
              } else {
                addStatement("%1N = %1N%2L,", fieldName, throwExceptionBlock)
              }
            }
            is OneOf -> {
              val fieldName = nameAllocator[fieldOrOneOf]
              addStatement("%1N = %1N,", fieldName)
            }
            else -> throw IllegalArgumentException("Unexpected element: $fieldOrOneOf")
          }
        }
      }

      add("unknownFields = unknownFields")
      add("⇤\n)\n") // close the block
    }

    val decodeBlock = buildCodeBlock {
      val fields = message.fieldsAndFlatOneOfFieldsAndBoxedOneOfs().filterIsInstance<Field>()
      val boxOneOfs = message.boxOneOfs()
      val sealedOneOfs = message.sealedOneOfs()
      if (fields.isEmpty() && boxOneOfs.isEmpty() && sealedOneOfs.isEmpty()) {
        addStatement(
          "val unknownFields = reader.%L(reader::readUnknownField)",
          protoReaderType.forEachTag,
        )
      } else {
        val tag = nameAllocator.newName("tag")
        addStatement(
          "val unknownFields = reader.%L { %N ->",
          protoReaderType.forEachTag,
          tag,
        )
        val singularPackableFields = message.fieldsAndOneOfFields.filter { field ->
          val fieldType = field.type!!
          !field.isRepeated &&
            fieldType != ProtoType.STRING &&
            fieldType != ProtoType.BYTES &&
            (fieldType.isScalar || fieldType.isEnum)
        }
        if (singularPackableFields.isNotEmpty()) {
          beginControlFlow("⇥if (reader.peekFieldEncoding() == %T.LENGTH_DELIMITED)", FieldEncoding::class)
          beginControlFlow("when (%N)", tag)
          beginControlFlow("%L ->", singularPackableFields.joinToString(", ") { it.tag.toString() })
          addStatement("reader.readUnknownField(%N)", tag)
          addStatement("return@forEachTag %T", Unit::class)
          endControlFlow()
          endControlFlow()
          endControlFlow()
          add("⇤")
        }
        addStatement("⇥when (%N) {⇥", tag)

        fields.forEach { field ->
          val fieldName = nameAllocator[field]
          val adapterName = field.getAdapterName()
          val flatOneOf = message.flatOneOfs().firstOrNull { field in it.fields }
          val oneOfTagName = flatOneOf?.let { oneOfTagNames[it] }

          when {
            field.type!!.isEnum -> {
              beginControlFlow("%L -> try", field.tag)
              add("%L\n", decodeAndAssign(protoReaderType, field, fieldName, adapterName, flatOneOf, oneOfTagName, deferMerges))
              nextControlFlow("catch (e: %T)", ProtoAdapter.EnumConstantNotFoundException::class)
              addStatement(
                "reader.addUnknownField(%L, %T.VARINT, e.value.toLong())",
                tag,
                FieldEncoding::class,
              )
              endControlFlow()
            }
            field.isPacked && field.isScalar -> {
              beginControlFlow("%L ->", field.tag)
              add(decodeAndAssign(protoReaderType, field, fieldName, adapterName, flatOneOf, oneOfTagName, deferMerges))
              endControlFlow()
            }
            else -> {
              add(
                "%L -> %L\n",
                field.tag,
                decodeAndAssign(protoReaderType, field, fieldName, adapterName, flatOneOf, oneOfTagName, deferMerges),
              )
            }
          }
        }
        for (sealedOneOf in sealedOneOfs) {
          val fieldName = nameAllocator[sealedOneOf]
          val sealedClassName = (message.typeName as ClassName)
            .nestedClass(nameAllocator[boxedOneOfClassName(sealedOneOf.name)])
          val subclassNameAllocator = sealedSubclassNameAllocator(sealedOneOf)
          for (field in sealedOneOf.fields) {
            val subclassType = sealedClassName.nestedClass(subclassNameAllocator[field])
            val adapterName = adapterFor(field)
            if (field.type!!.isEnum) {
              beginControlFlow("%L -> try", field.tag)
              addStatement(
                "${if (buildersOnly) "builder.%N" else "%N"} = %T(%L.decode(reader))",
                fieldName,
                subclassType,
                adapterName,
              )
              nextControlFlow("catch (e: %T)", ProtoAdapter.EnumConstantNotFoundException::class)
              addStatement(
                "reader.addUnknownField(%L, %T.VARINT, e.value.toLong())",
                tag,
                FieldEncoding::class,
              )
              endControlFlow()
            } else if (mergeSealedOneOfs && field.type!!.isMessage) {
              // A repeated occurrence of the same member merges. Another member replaces it.
              val target = if (buildersOnly) "builder.%2N" else "%2N"
              addStatement(
                "%1L -> $target = %3T(%4M(%5L, reader, %1L, ($target as? %3T)?.value))",
                field.tag,
                fieldName,
                subclassType,
                MemberName("com.squareup.wire.internal", "decodeMessageOrDefer"),
                adapterName,
              )
            } else {
              addStatement(
                "%L -> ${if (buildersOnly) "builder.%N" else "%N"} = %T(%L.decode(reader))",
                field.tag,
                fieldName,
                subclassType,
                adapterName,
              )
            }
          }
        }
        // Like other enum fields, an unknown constant in a boxed oneof becomes an unknown field.
        for (boxOneOf in boxOneOfs) {
          val fieldName = nameAllocator[boxOneOf]
          for (field in boxOneOf.fields.filter { it.type!!.isEnum }) {
            val keyName = nameAllocator[boxedOneOfKeyFieldName(boxOneOf.name, field.name)]
            beginControlFlow("%L -> try", field.tag)
            addStatement("${if (buildersOnly) "builder.%N" else "%N"} = %N.decode(reader)", fieldName, keyName)
            nextControlFlow("catch (e: %T)", ProtoAdapter.EnumConstantNotFoundException::class)
            addStatement(
              "reader.addUnknownField(%L, %T.VARINT, e.value.toLong())",
              tag,
              FieldEncoding::class,
            )
            endControlFlow()
          }
        }
        if (boxOneOfs.isEmpty()) {
          addStatement("else -> reader.readUnknownField(%L)", tag)
        } else {
          beginControlFlow("else ->")
          val choiceKey = nameAllocator.newName("choiceKey")
          for (boxOneOf in message.boxOneOfs()) {
            val fieldName = nameAllocator[boxOneOf]
            val choiceKeys = boxedOneOfKeysFieldName(fieldName)
            beginControlFlow("for (%L in %L)", choiceKey, choiceKeys)
            beginControlFlow("if (%L == %L.tag)", tag, choiceKey)
            if (boxOneOf in mergedBoxedOneOfs) {
              // A repeated occurrence of the same message member merges. Another member replaces it.
              val decodeOneOf = MemberName(
                "com.squareup.wire.internal",
                if (deferMerges) "decodeOneOfOrDefer" else "decodeOneOfOrMerge",
              )
              addStatement(
                "${if (buildersOnly) "builder.%1N" else "%1N"} = %2M(%3L, reader, ${if (buildersOnly) "builder.%1N" else "%1N"})",
                fieldName,
                decodeOneOf,
                choiceKey,
              )
            } else {
              addStatement("${if (buildersOnly) "builder.%N" else "%N"} = %L.decode(reader)", fieldName, choiceKey)
            }
            addStatement("return@forEachTag %T", Unit::class)
            endControlFlow()
            endControlFlow()
          }
          addStatement("reader.readUnknownField(%L)", tag)
          endControlFlow()
        }
        add("⇤}\n⇤}\n") // close the block
        if (finishMerges) {
          beginControlFlow("if (%M(reader))", HAS_MERGES)
          for (boxOneOf in mergedBoxedOneOfs.filter { deferMerges }) {
            val fieldName = nameAllocator[boxOneOf]
            val target = if (buildersOnly) "builder.%1N" else "%1N"
            addStatement("$target = %2M(reader, $target)", fieldName, FINISH_ONE_OF_MERGE)
          }
          if (mergeSealedOneOfs) {
            val existing = nameAllocator.newName("existing")
            for (sealedOneOf in sealedOneOfs) {
              val fieldName = nameAllocator[sealedOneOf]
              val sealedClassName = (message.typeName as ClassName)
                .nestedClass(nameAllocator[boxedOneOfClassName(sealedOneOf.name)])
              val subclassNameAllocator = sealedSubclassNameAllocator(sealedOneOf)
              for (field in sealedOneOf.fields.filter { it.type!!.isMessage }) {
                val subclassType = sealedClassName.nestedClass(subclassNameAllocator[field])
                val target = if (buildersOnly) "builder.%1N" else "%1N"
                // A merged value can be null, for example for google.protobuf.Value. For other
                // types, finishMerge returns null only if the existing value is null, which it is
                // not here. Fall back to it instead of `!!`, which lint checks and
                // warnings-as-errors builds reject.
                val fallback = if (field.type!!.typeName.isNullable) "" else " ?: %2L.value"
                beginControlFlow("run")
                addStatement("val %2L = $target", fieldName, existing)
                addStatement(
                  "if (%2L is %3T) $target = %3T(%4M(reader, %5L, %6L, %2L.value)$fallback)",
                  fieldName,
                  existing,
                  subclassType,
                  FINISH_MERGE,
                  field.tag,
                  adapterFor(field),
                )
                endControlFlow()
              }
            }
          }
          for (field in mergedFields) {
            val fieldName = nameAllocator[field]
            val adapterName = field.getAdapterName()
            val flatOneOf = message.flatOneOfs().firstOrNull { field in it.fields }
            val oneOfTagName = flatOneOf?.let { oneOfTagNames[it] }
            if (buildersOnly) {
              // A oneof member that another member replaced is null, and its setter would clear
              // the other members.
              val guard = if (flatOneOf != null) "if (builder.%1N != null) " else ""
              addStatement(
                guard + "builder.%1N(%2M(reader, %3L, %4L, builder.%1N))",
                fieldName,
                FINISH_MERGE,
                field.tag,
                adapterName,
              )
            } else {
              // A oneof member that another member replaced has nothing to merge into.
              if (oneOfTagName != null) {
                addStatement(
                  "if (%1N == %2L) %3N = %4M(reader, %2L, %5L, %3N)",
                  oneOfTagName,
                  field.tag,
                  fieldName,
                  FINISH_MERGE,
                  adapterName,
                )
              } else {
                addStatement(
                  "%1N = %2M(reader, %3L, %4L, %1N)",
                  fieldName,
                  FINISH_MERGE,
                  field.tag,
                  adapterName,
                )
              }
            }
          }
          addStatement("%M(reader)", END_MERGES)
          endControlFlow()
        }
      }
    }

    return FunSpec.builder("decode")
      .addParameter("reader", protoReaderType)
      .returns(className)
      .addCode(declarationBody)
      .addCode(decodeBlock)
      .addCode(returnBody)
      .addModifiers(OVERRIDE)
      .build()
  }

  /** Returns a call to `ProtoReader.forEachTag {}`. This needs an import for [PROTO_READER_32]. */
  private val ClassName.forEachTag: CodeBlock
    get() = when (PROTO_READER_32) {
      this -> CodeBlock.of("%M", FOR_EACH_TAG)
      else -> CodeBlock.of("%L", FOR_EACH_TAG.simpleName)
    }

  private fun decodeAndAssign(
    protoReaderType: ClassName,
    field: Field,
    fieldName: String,
    adapterName: CodeBlock,
    oneOf: OneOf?,
    oneOfTagName: String?,
    deferMerges: Boolean,
  ): CodeBlock {
    val decode = if (field.useArray) {
      CodeBlock.of(
        "%M(reader)",
        MemberName("com.squareup.wire.internal", "decodePrimitive_${field.type!!.simpleName}"),
      )
    } else {
      CodeBlock.of(
        "%L.%L(reader)",
        adapterName,
        "decode",
      )
    }

    val assignment = when {
      field.useArray -> {
        buildCodeBlock {
          beginControlFlow("if (!%M(reader))", MemberName("com.squareup.wire.internal", "beforePossiblyPackedScalar"))
          addStatement("return@forEachTag %T", Unit::class)
          endControlFlow()
          beginControlFlow("if (%N == null)", fieldName)
          addStatement(
            "%N = %L.forDecoding(reader.nextFieldMinLengthInBytes(), %L)",
            fieldName,
            field.arrayListClassForType.simpleName,
            field.getMinimumByteSize(),
          )
          endControlFlow()
          addStatement("%1N.add(%2L)", fieldName, decode)
        }
      }

      field.isPacked && field.isScalar -> {
        buildCodeBlock {
          beginControlFlow("if (%N == null)", fieldName)
          addStatement("val minimumByteSize = ${field.getMinimumByteSize()}")
          addStatement("val initialCapacity = (reader.nextFieldMinLengthInBytes() / minimumByteSize)")
          if (protoReaderType == PROTO_READER) {
            addStatement("⇥.coerceAtMost(Int.MAX_VALUE.toLong())")
            addStatement(".toInt()⇤")
          }
          addStatement("%N = %L(initialCapacity)", fieldName, ArrayList::class.simpleName)
          endControlFlow()
          addStatement("%L.tryDecode(reader, %N)", adapterName, fieldName)
        }
      }

      field.isRepeated &&
        field.type != ProtoType.STRING &&
        field.type != ProtoType.BYTES &&
        (field.isScalar || field.type!!.isEnum) -> {
        CodeBlock.of("%L.tryDecode(reader, %N)", adapterName, fieldName)
      }

      field.isRepeated -> CodeBlock.of("%N.add(%L)", fieldName, decode)
      field.isMap -> CodeBlock.of("%N.putAll(%L)", fieldName, decode)
      field.type!!.isMessage -> {
        if (!deferMerges) {
          val decodeMessageOrMerge = MemberName("com.squareup.wire.internal", "decodeMessageOrMerge")
          if (buildersOnly) {
            CodeBlock.of("builder.%N(%M(%L, reader, builder.%N))", fieldName, decodeMessageOrMerge, adapterName, fieldName)
          } else {
            CodeBlock.of("%N = %M(%L, reader, %N)", fieldName, decodeMessageOrMerge, adapterName, fieldName)
          }
        } else {
          val decodeMessageOrDefer = MemberName("com.squareup.wire.internal", "decodeMessageOrDefer")
          if (buildersOnly) {
            CodeBlock.of("builder.%1N(%2M(%3L, reader, %4L, builder.%1N))", fieldName, decodeMessageOrDefer, adapterName, field.tag)
          } else {
            CodeBlock.of("%1N = %2M(%3L, reader, %4L, %1N)", fieldName, decodeMessageOrDefer, adapterName, field.tag)
          }
        }
      }
      else -> CodeBlock.of(if (buildersOnly) "builder.%N(%L)" else "%N·= %L", fieldName, decode)
    }

    if (buildersOnly || oneOf == null) return assignment

    return buildCodeBlock {
      beginControlFlow("run")
      if (oneOfTagName == null) {
        addStatement("%L", assignment)
      } else {
        // Merging only applies to repeated occurrences of this same field. If another field of
        // the oneof was decoded since, this field's stale value must not be merged with.
        if (field.type!!.isMessage) {
          beginControlFlow("if (%N != %L)", oneOfTagName, field.tag)
          addStatement("%N = null", fieldName)
          endControlFlow()
        }
        addStatement("%L", assignment)
        addStatement("%N = %L", oneOfTagName, field.tag)
      }
      endControlFlow()
    }
  }

  /** True for singular message fields, whose repeated occurrences are merged. */
  private val Field.isMergedMessage: Boolean
    get() = !isRepeated && !isMap && !useArray && !(isPacked && isScalar) && type!!.isMessage

  private fun Field.getMinimumByteSize(): Int {
    require(isScalar && isPacked) { "Field $name is not a scalar" }
    return when (type) {
      ProtoType.FLOAT,
      ProtoType.FIXED32,
      ProtoType.SFIXED32,
      -> 4
      ProtoType.DOUBLE,
      ProtoType.FIXED64,
      ProtoType.SFIXED64,
      -> 8
      // If we aren't 100% confident in the size of the field, we assume the worst case scenario of 1 byte which gives
      // us the maximum possible number of elements in the list.
      else -> 1
    }
  }

  /**
   * Adds a closure into the [companionBuilder] allowing the creation of an instance via the Kotlin
   * DSL.
   *
   * Example
   * ```
   * companion object {
   *   @JvmSynthetic
   *   public inline fun build(body: Builder.() -> Unit): AllTypes = Builder().apply(body).build()
   * }
   * ```
   */
  private fun addBuildFunction(type: MessageType, companionBuilder: TypeSpec.Builder, builderClassName: ClassName) {
    val buildFunction = FunSpec.builder("build")
      .addModifiers(INLINE)
      // We hide it to Java callers.
      .addAnnotation(ClassName(jvmAnnotationPackage, "JvmSynthetic"))
      .addParameter(
        "body",
        LambdaTypeName.get(
          receiver = builderClassName,
          returnType = Unit::class.asClassName(),
        ),
      )
      .addStatement("return %T().apply(body).build()", builderClassName)
      .returns(generatedTypeName(type))
      .build()

    companionBuilder.addFunction(buildFunction)
  }

  private fun redactFunctions(message: MessageType): List<FunSpec> {
    val className = typeToKotlinName.getValue(message.type) as ClassName
    val nameAllocator = nameAllocator(message)
    val redactBuilder = FunSpec.builder("redact")
      .addModifiers(OVERRIDE)
      .addParameter("value", className)
      .returns(className)

    if (mutableTypes) {
      redactBuilder.addStatement(
        "throw %T(%S)",
        ClassName("kotlin", "UnsupportedOperationException"),
        "redact() is unsupported for mutable message types",
      )
      return listOf(redactBuilder.build())
    }

    val redactedMessageFields = message.fields.filter { it.isRedacted }
    val requiredRedactedMessageFields = redactedMessageFields.filter { it.isRequired }
    if (requiredRedactedMessageFields.isNotEmpty()) {
      redactBuilder.addStatement(
        "throw %T(%S)",
        ClassName("kotlin", "UnsupportedOperationException"),
        requiredRedactedMessageFields.joinToString(
          prefix = if (requiredRedactedMessageFields.size > 1) "Fields [" else "Field '",
          postfix = if (requiredRedactedMessageFields.size > 1) {
            "] are "
          } else {
            "' is " +
              "required and cannot be redacted."
          },
          transform = nameAllocator::get,
        ),
      )
      return listOf(redactBuilder.build())
    }

    if (buildersOnly) {
      // A builder setter for a member of a flat oneof clears the other members, even when it gets
      // null. Those members are only redacted when they are set. Oneofs with one member have
      // nothing to clear and keep the plain setter call.
      val clearingOneOfFields = message.flatOneOfs()
        .filter { it.fields.size >= 2 }
        .flatMap { it.fields }
        .toSet()
      val oneOfMemberRedactions = mutableListOf<CodeBlock>()
      val newBuilderBlock = buildCodeBlock {
        add("return %T(\n⇥builder = value.newBuilder()⇥", className)
        for (fieldOrOneOf in message.fieldsAndFlatOneOfFieldsAndBoxedOneOfs()) {
          when (fieldOrOneOf) {
            is Field -> {
              val fieldName = nameAllocator[fieldOrOneOf]
              val redactedField = fieldOrOneOf.redact(fieldName)
              if (redactedField == null) {
                // Nothing to redact.
              } else if (fieldOrOneOf in clearingOneOfFields) {
                oneOfMemberRedactions += if (fieldOrOneOf.isRedacted) {
                  CodeBlock.of("if (value.%1N != null) builder.%1N(null)", fieldName)
                } else {
                  CodeBlock.of(
                    "value.%1N?.let { builder.%1N(%2L.redact(it)) }",
                    fieldName,
                    fieldOrOneOf.getAdapterName(),
                  )
                }
              } else {
                add("\n.%1N(%2L)", fieldName, redactedField)
              }
            }

            is OneOf -> {
              val fieldName = nameAllocator[fieldOrOneOf]
              val redactedOneOf = fieldOrOneOf.redact(fieldName, className, nameAllocator)
              if (redactedOneOf != null) {
                add("\n.%1N(%2L)", fieldName, redactedOneOf)
              }
            }

            else -> throw IllegalArgumentException("Unexpected element: $fieldOrOneOf")
          }
        }
        if (oneOfMemberRedactions.isNotEmpty()) {
          add("\n.also { builder ->\n⇥")
          for (redaction in oneOfMemberRedactions) {
            add("%L\n", redaction)
          }
          add("⇤}")
        }
        add(",⇤\n")
        add("unknownFields = %T.EMPTY,⇤\n", ByteString::class)
        add(")\n")
      }
      return listOf(redactBuilder.addCode(newBuilderBlock).build())
    }

    val redactedFields = mutableListOf<CodeBlock>()
    for (fieldOrOneOf in message.fieldsAndFlatOneOfFieldsAndBoxedOneOfs()) {
      when (fieldOrOneOf) {
        is Field -> {
          val fieldName = nameAllocator[fieldOrOneOf]
          val redactedField = fieldOrOneOf.redact(fieldName)
          if (redactedField != null) {
            redactedFields += CodeBlock.of("%N = %L", fieldName, redactedField)
          }
        }
        is OneOf -> {
          val fieldName = nameAllocator[fieldOrOneOf]
          val redactedOneOf = fieldOrOneOf.redact(fieldName, className, nameAllocator)
          if (redactedOneOf != null) {
            redactedFields += CodeBlock.of("%N = %L", fieldName, redactedOneOf)
          }
        }
        else -> throw IllegalArgumentException("Unexpected element: $fieldOrOneOf")
      }
    }
    redactedFields += CodeBlock.of("unknownFields = %T.EMPTY", ByteString::class)

    val chunkedFields = redactedFields.chunked(FIELD_CHUNK_SIZE)
    if (chunkedFields.size == 1) {
      return listOf(
        redactBuilder
          .addStatement("return %L", chunkedFields.first().toValueCopyExpression())
          .build(),
      )
    }
    val resultFunctions = chunkedFields.withIndex().map { (index, chunkOfFields) ->
      FunSpec.builder("redact$index")
        .addModifiers(PRIVATE)
        .addParameter("value", className)
        .returns(className)
        .addStatement("return %L", chunkOfFields.toValueCopyExpression())
        .build()
    }
    for ((index, resultFunction) in resultFunctions.withIndex()) {
      if (index == 0) {
        redactBuilder.addStatement("var result = %N(%N)", resultFunction, "value")
      } else {
        redactBuilder.addStatement("result = %N(result)", resultFunction)
      }
    }
    redactBuilder.addStatement("return result")

    return listOf(redactBuilder.build()) + resultFunctions
  }

  private fun List<CodeBlock>.toValueCopyExpression(): CodeBlock = joinToCode(
    separator = ",\n",
    prefix = "value.copy(\n⇥",
    suffix = "\n⇤)",
  )

  private fun OneOf.redact(
    fieldName: String,
    className: ClassName,
    nameAllocator: NameAllocator,
  ): CodeBlock? {
    // Boxed oneofs skip wrapper types: they hold only a scalar, so they have nothing nested to redact.
    val skipWrappers = oneofMode != OneofMode.SEALED_CLASS
    val fieldsToRedact = fields.filter {
      it.isRedacted || (!it.type!!.isScalar && !it.type!!.isEnum && !(skipWrappers && it.type!!.isWrapper))
    }
    if (fieldsToRedact.isEmpty()) return null

    if (oneofMode != OneofMode.SEALED_CLASS) {
      // Boxed oneof. One runtime call handles every member, so `redact` has the same size however
      // many members the oneof has. Redacted keys are marked as such, see [oneOfKey].
      return CodeBlock.of(
        "value.%N.%M()",
        fieldName,
        MemberName("com.squareup.wire.internal", "redactOneOf"),
      )
    }

    val sealedClassName = className.nestedClass(nameAllocator[boxedOneOfClassName(name)])
    val subclassNameAllocator = sealedSubclassNameAllocator(this)
    return buildCodeBlock {
      beginControlFlow("when (val %1N = value.%1N)", fieldName)
      for (field in fieldsToRedact) {
        val subclassName = sealedClassName.nestedClass(subclassNameAllocator[field])
        if (field.isRedacted) {
          addStatement("is %T -> null", subclassName)
        } else {
          addStatement(
            "is %T -> %T(%L.redact(%N.value))",
            subclassName,
            subclassName,
            field.getAdapterName(),
            fieldName,
          )
        }
      }
      addStatement("else -> %N", fieldName)
      unindent()
      add("}")
    }
  }

  private fun Field.redact(fieldName: String): CodeBlock? {
    if (isRedacted) {
      return when {
        useArray -> emptyPrimitiveArrayForType
        isRepeated -> CodeBlock.of("emptyList()")
        isMap -> CodeBlock.of("emptyMap()")
        encodeMode!! == EncodeMode.NULL_IF_ABSENT -> CodeBlock.of("null")
        isScalar -> PROTOTYPE_TO_IDENTITY_VALUES[type!!]
        type!!.isEnum -> (schema.getType(type!!) as EnumType).identity()
        else -> CodeBlock.of("null")
      }
    } else if (!type!!.isScalar && !type!!.isEnum) {
      val redactElements = MemberName("com.squareup.wire.internal", "redactElements")
      if (isRepeated) {
        return CodeBlock.of("value.%N.%M(%L)", fieldName, redactElements, getAdapterName())
      } else if (isMap) {
        // We only need to ask the values to redact themselves if the type is a message.
        if (!valueType.isScalar && !valueType.isEnum) {
          val adapterName = valueType.getAdapterName()
          return CodeBlock.of("value.%N.%M(%L)", fieldName, redactElements, adapterName)
        }
      } else {
        val adapterName = getAdapterName()
        return if (isRequired) {
          CodeBlock.of("%L.redact(value.%N)", adapterName, fieldName)
        } else {
          CodeBlock.of("value.%N?.let(%L::redact)", fieldName, adapterName)
        }
      }
    }
    return null
  }

  private fun Field.getAdapterName(nameDelimiter: Char = '.'): CodeBlock = if (type!!.isMap) {
    CodeBlock.of("%N", "${name}Adapter")
  } else {
    type!!.getAdapterName(nameDelimiter)
  }

  private fun ProtoType.getAdapterName(adapterFieldDelimiterName: Char = '.'): CodeBlock {
    val adapterConstant = profile.getAdapter(this)
    return when {
      adapterConstant != null -> {
        CodeBlock.of(
          "%T%L%L",
          adapterConstant.kotlinClassName,
          adapterFieldDelimiterName,
          adapterConstant.memberName,
        )
      }
      isScalar -> {
        CodeBlock.of(
          "%T$adapterFieldDelimiterName%L",
          ProtoAdapter::class,
          simpleName.uppercase(Locale.US),
        )
      }
      this == ProtoType.DURATION -> {
        CodeBlock.of("%T${adapterFieldDelimiterName}DURATION", ProtoAdapter::class)
      }
      this == ProtoType.TIMESTAMP -> {
        CodeBlock.of("%T${adapterFieldDelimiterName}INSTANT", ProtoAdapter::class)
      }
      this == ProtoType.EMPTY -> {
        CodeBlock.of("%T${adapterFieldDelimiterName}EMPTY", ProtoAdapter::class)
      }
      this == ProtoType.FIELD_MASK -> {
        CodeBlock.of("%T${adapterFieldDelimiterName}FIELD_MASK", ProtoAdapter::class)
      }
      this == ProtoType.STRUCT_MAP -> {
        CodeBlock.of("%T${adapterFieldDelimiterName}STRUCT_MAP", ProtoAdapter::class)
      }
      this == ProtoType.STRUCT_VALUE -> {
        CodeBlock.of("%T${adapterFieldDelimiterName}STRUCT_VALUE", ProtoAdapter::class)
      }
      this == ProtoType.STRUCT_NULL -> {
        CodeBlock.of("%T${adapterFieldDelimiterName}STRUCT_NULL", ProtoAdapter::class)
      }
      this == ProtoType.STRUCT_LIST -> {
        CodeBlock.of("%T${adapterFieldDelimiterName}STRUCT_LIST", ProtoAdapter::class)
      }
      this == ProtoType.DOUBLE_VALUE -> {
        CodeBlock.of("%T${adapterFieldDelimiterName}DOUBLE_VALUE", ProtoAdapter::class)
      }
      this == ProtoType.FLOAT_VALUE -> {
        CodeBlock.of("%T${adapterFieldDelimiterName}FLOAT_VALUE", ProtoAdapter::class)
      }
      this == ProtoType.INT64_VALUE -> {
        CodeBlock.of("%T${adapterFieldDelimiterName}INT64_VALUE", ProtoAdapter::class)
      }
      this == ProtoType.UINT64_VALUE -> {
        CodeBlock.of("%T${adapterFieldDelimiterName}UINT64_VALUE", ProtoAdapter::class)
      }
      this == ProtoType.INT32_VALUE -> {
        CodeBlock.of("%T${adapterFieldDelimiterName}INT32_VALUE", ProtoAdapter::class)
      }
      this == ProtoType.UINT32_VALUE -> {
        CodeBlock.of("%T${adapterFieldDelimiterName}UINT32_VALUE", ProtoAdapter::class)
      }
      this == ProtoType.BOOL_VALUE -> {
        CodeBlock.of("%T${adapterFieldDelimiterName}BOOL_VALUE", ProtoAdapter::class)
      }
      this == ProtoType.STRING_VALUE -> {
        CodeBlock.of("%T${adapterFieldDelimiterName}STRING_VALUE", ProtoAdapter::class)
      }
      this == ProtoType.BYTES_VALUE -> {
        CodeBlock.of("%T${adapterFieldDelimiterName}BYTES_VALUE", ProtoAdapter::class)
      }
      isMap -> {
        throw IllegalArgumentException("Can't create single adapter for map type $this")
      }
      else -> {
        CodeBlock.of("%T${adapterFieldDelimiterName}ADAPTER", typeName)
      }
    }
  }

  private fun ProtoType.adapterString(useArray: Boolean = false): String {
    val adapterConstant = profile.getAdapter(this)
    if (adapterConstant != null) {
      return "${adapterConstant.javaClassName.reflectionName()}#${adapterConstant.memberName}"
    }

    val builtInAdapterString = builtInAdapterString(this, useArray)
    if (builtInAdapterString != null) return builtInAdapterString

    return (typeName as ClassName).reflectionName() + "#ADAPTER"
  }

  /**
   * Example for enum mode == ENUM_CLASS
   * ```
   * enum class PhoneType(override val value: Int) : WireEnum {
   *     HOME(0),
   *     ...
   *
   *     companion object {
   *       fun fromValue(value: Int): PhoneType = ...
   *
   *       val ADAPTER: ProtoAdapter<PhoneType> = ...
   *     }
   * ```
   * }
   *
   * Example for enum mode == SEALED_CLASS
   * ```
   * sealed class PhoneType(override val value: Int) : WireEnum {
   *     data object HOME(0),
   *     ...
   *     data class Unrecognized internal constructor(
   *       override val `value`: Int,
   *     ) : PhoneType(value)
   *
   *     companion object {
   *       fun fromValue(value: Int): PhoneType = ...
   *
   *       val ADAPTER: ProtoAdapter<PhoneType> = ...
   *     }
   * ```
   * }
   *
   */
  private fun generateEnum(enum: EnumType): TypeSpec {
    val type = enum.type
    val nameAllocator = nameAllocator(enum)
    // Note that we cannot use nameAllocator for `value` because if we rename it the generated code
    // will not compile for the constructor parameter `override val value_: Int` won't be overriding
    // anything anymore.
    val valueName = "value"
    val primaryConstructor = FunSpec.constructorBuilder()
      .addParameter(valueName, Int::class)
    val builder: TypeSpec.Builder

    when (effectiveEnumMode(enum)) {
      ENUM_CLASS -> {
        builder = TypeSpec.enumBuilder(type.simpleName)
          .apply {
            if (enum.documentation.isNotBlank()) {
              addKdoc("%L\n", enum.documentation.sanitizeKdoc())
            }
            for (annotation in optionAnnotations(enum.options)) {
              addAnnotation(annotation)
            }
            if (enum.isDeprecated) {
              addAnnotation(
                AnnotationSpec.builder(Deprecated::class)
                  .addMember("message = %S", "${type.simpleName} is deprecated")
                  .build(),
              )
            }
          }
          .addSuperinterface(WireEnum::class)
          .addProperty(
            PropertySpec.builder(valueName, Int::class, OVERRIDE)
              .initializer(valueName)
              .build(),
          )

        enum.constants.forEach { constant ->
          builder.addEnumConstant(
            nameAllocator[constant],
            TypeSpec.anonymousClassBuilder()
              .addSuperclassConstructorParameter("%L", constant.tag)
              .apply {
                if (constant.documentation.isNotBlank()) {
                  addKdoc("%L\n", constant.documentation.sanitizeKdoc())
                }

                for (annotation in optionAnnotations(constant.options)) {
                  addAnnotation(annotation)
                }
                val wireEnumConstantAnnotation = wireEnumConstantAnnotation(enum, constant)
                if (wireEnumConstantAnnotation != null) {
                  addAnnotation(wireEnumConstantAnnotation)
                }

                if (constant.isDeprecated) {
                  addAnnotation(
                    AnnotationSpec.builder(Deprecated::class)
                      .addMember("message = %S", "${constant.name} is deprecated")
                      .build(),
                  )
                }
              }
              .build(),
          )
        }
      }

      SEALED_CLASS -> {
        builder = TypeSpec.classBuilder(type.simpleName)
          .addModifiers(KModifier.SEALED)
          .apply {
            if (enum.documentation.isNotBlank()) {
              addKdoc("%L\n", enum.documentation.sanitizeKdoc())
            }
            for (annotation in optionAnnotations(enum.options)) {
              addAnnotation(annotation)
            }
            if (enum.isDeprecated) {
              addAnnotation(
                AnnotationSpec.builder(Deprecated::class)
                  .addMember("message = %S", "${type.simpleName} is deprecated")
                  .build(),
              )
            }
          }
          .addSuperinterface(WireEnum::class)
          .addProperty(
            PropertySpec.builder(valueName, Int::class, OVERRIDE)
              .initializer(valueName)
              .build(),
          )

        enum.constants.forEach { constant ->
          builder.addType(
            TypeSpec.objectBuilder(nameAllocator[constant])
              .addModifiers(DATA)
              .superclass(ClassName("", type.simpleName))
              .addSuperclassConstructorParameter("%L", constant.tag)
              .apply {
                if (constant.documentation.isNotBlank()) {
                  addKdoc("%L\n", constant.documentation.sanitizeKdoc())
                }

                for (annotation in optionAnnotations(constant.options)) {
                  addAnnotation(annotation)
                }
                val wireEnumConstantAnnotation = wireEnumConstantAnnotation(enum, constant)
                if (wireEnumConstantAnnotation != null) {
                  addAnnotation(wireEnumConstantAnnotation)
                }

                if (constant.isDeprecated) {
                  addAnnotation(
                    AnnotationSpec.builder(Deprecated::class)
                      .addMember("message = %S", "${constant.name} is deprecated")
                      .build(),
                  )
                }
              }
              .build(),
          )
        }
        builder.addType(
          TypeSpec.classBuilder("Unrecognized")
            .addAnnotation(ClassName("kotlin", "ConsistentCopyVisibility"))
            .addModifiers(DATA)
            .addProperty(
              PropertySpec
                .builder(valueName, Int::class)
                .addModifiers(OVERRIDE)
                .initializer(valueName)
                .build(),
            )
            .primaryConstructor(
              FunSpec.constructorBuilder()
                .addParameter(valueName, Int::class)
                .addModifiers(INTERNAL)
                .build(),
            )
            .superclass(ClassName("", type.simpleName))
            .addSuperclassConstructorParameter(valueName)
            .build(),
        )
      }
    }

    return builder
      .addType(generateEnumCompanion(enum))
      .primaryConstructor(primaryConstructor.build())
      .build()
  }

  private fun effectiveEnumMode(enum: EnumType): EnumMode = when (enum.enumMode?.lowercase()) {
    "enum_class" -> ENUM_CLASS
    "sealed_class" -> SEALED_CLASS
    else -> enumMode
  }

  private fun fieldEqualsIdentityBlock(field: Field, fieldName: String): CodeBlock {
    val format = when (field.type) {
      // Special case for doubles and floats because of negative zeros.
      ProtoType.DOUBLE,
      ProtoType.FLOAT,
      -> "if (!value.%1N.equals(%2L))"
      else -> "if (value.%1N != %2L)"
    }
    return CodeBlock.of(format, fieldName, field.identityValue)
  }

  private fun generateEnumCompanion(message: EnumType): TypeSpec {
    val nameAllocator = nameAllocator(message)
    val companionObjectBuilder = TypeSpec.companionObjectBuilder()
    val parentClassName = typeToKotlinName.getValue(message.type)
    val valueName = "value"
    val mode = effectiveEnumMode(message)
    val fromValue = FunSpec.builder("fromValue")
      .addAnnotation(ClassName(jvmAnnotationPackage, "JvmStatic"))
      .addParameter(valueName, Int::class)
      .returns(parentClassName.copy(nullable = mode == ENUM_CLASS))
      .apply {
        addCode("return when (%N) {\n⇥", valueName)
        message.constants.forEach { constant ->
          addCode("%L -> ", constant.tag)
          if (constant.isDeprecated) addCode("@Suppress(\"DEPRECATION\") ")
          addCode("%N\n", nameAllocator[constant])
        }
        when (mode) {
          ENUM_CLASS -> {
            addCode("else -> null")
          }
          SEALED_CLASS -> {
            addCode("else -> Unrecognized(%N)", valueName)
          }
        }
        addCode("\n⇤}\n") // close the block
      }
      .build()

    return companionObjectBuilder.addFunction(fromValue)
      .addProperty(generateEnumAdapter(message))
      .build()
  }

  /**
   * Example
   * ```
   * @JvmField
   * val ADAPTER = object : EnumAdapter<PhoneType>(PhoneType::class) {
   *     override fun fromValue(value: Int): PhoneType = PhoneType.fromValue(value)
   * }
   * ```
   */
  private fun generateEnumAdapter(message: EnumType): PropertySpec {
    val parentClassName = typeToKotlinName.getValue(message.type)
    val nameAllocator = nameAllocator(message)

    val adapterName = nameAllocator["ADAPTER"]
    val valueName = "value"

    val adapterType = ProtoAdapter::class.asClassName().parameterizedBy(parentClassName)
    val adapterObject = TypeSpec.anonymousClassBuilder()
      .superclass(EnumAdapter::class.asClassName().parameterizedBy(parentClassName))
      .addSuperclassConstructorParameter(
        "\n⇥%T::class,\n" +
          "%M,\n" +
          "%L\n⇤",
        parentClassName,
        MemberName(Syntax::class.asClassName(), message.syntax.name),
        message.identity(),
      )
      .apply {
        // A sealed enum constant is a subclass object.
        // Touching it first runs this companion's init while the constant is still null.
        // This getter reads the constant lazily, so the identity is correct in any init order.
        // Proto2 sealed enums have the same bug, but this fix is only for proto3.
        // The override needs a runtime where `identity` is open.
        // We limit that new runtime requirement to proto3 generated classes.
        // Proto2 sealed enums keep the old init-order behavior.
        if (effectiveEnumMode(message) == SEALED_CLASS &&
          message.syntax == Syntax.PROTO_3 &&
          message.constant(0) != null
        ) {
          addProperty(
            PropertySpec.builder("identity", parentClassName.copy(nullable = true), OVERRIDE)
              .getter(FunSpec.getterBuilder().addStatement("return %L", message.identity()).build())
              .build(),
          )
        }
      }
      .addFunction(
        FunSpec.builder("fromValue")
          .addModifiers(OVERRIDE)
          .addParameter(valueName, Int::class)
          .returns(parentClassName.copy(nullable = true))
          .addStatement("return %T.fromValue(%N)", parentClassName, valueName)
          .build(),
      )
      .build()

    return PropertySpec.builder(adapterName, adapterType)
      .addAnnotation(ClassName(jvmAnnotationPackage, "JvmField"))
      .initializer("%L", adapterObject)
      .build()
  }

  /**
   * Example
   * ```
   * companion object {
   *     @JvmStatic
   *     val CREATOR: Parcelable.Creator<Person> = AndroidMessage.newCreator(ADAPTER)
   * }
   * ```
   */
  private fun addAndroidCreator(type: MessageType, companionObjBuilder: TypeSpec.Builder) {
    val nameAllocator = nameAllocator(type)
    val parentClassName = generatedTypeName(type)
    val creatorName = nameAllocator["CREATOR"]
    val creatorTypeName = ClassName("android.os", "Parcelable", "Creator")
      .parameterizedBy(parentClassName)

    companionObjBuilder.addProperty(
      PropertySpec.builder(creatorName, creatorTypeName)
        .addAnnotation(ClassName(jvmAnnotationPackage, "JvmField"))
        .initializer("%T.newCreator(ADAPTER)", ANDROID_MESSAGE)
        .build(),
    )
  }

  private fun generateEnclosing(type: EnclosingType): TypeSpec {
    val classBuilder = TypeSpec.classBuilder(type.typeName as ClassName)
      .addAnnotation(WIRE_ENCLOSING_TYPE)
      .primaryConstructor(FunSpec.constructorBuilder().addModifiers(PRIVATE).build())

    type.nestedTypes.forEach { classBuilder.addType(generateType(it)) }

    return classBuilder.build()
  }

  /**
   * Example
   * ```
   * @Retention(AnnotationRetention.RUNTIME)
   * @Target(AnnotationTarget.PROPERTY, AnnotationTarget.FIELD)
   * annotation class MyFieldOption(val value: String)
   * ```
   */
  fun generateOptionType(
    extend: Extend,
    field: Field,
  ): TypeSpec? {
    require(field in extend.fields)
    val annotationTargets = extend.annotationTargets
    if (annotationTargets.isEmpty()) return null

    if (!emitDeclaredOptions) return null

    if (!eligibleAsAnnotationMember(schema, field)) return null
    val returnType = when (field.label) {
      Field.Label.REPEATED -> when {
        field.type!!.isScalar -> when (field.type!!.typeName) {
          LONG -> LongArray::class.asClassName()
          INT -> IntArray::class.asClassName()
          FLOAT -> FloatArray::class.asClassName()
          DOUBLE -> DoubleArray::class.asClassName()
          BOOLEAN -> BooleanArray::class.asClassName()
          String::class.asClassName() -> Array::class.asClassName().parameterizedBy(field.type!!.typeName)
          else -> throw IllegalStateException("Unsupported annotation for ${field.type}")
        }
        schema.getType(field.type!!) is EnumType -> Array::class.asClassName().parameterizedBy(field.type!!.typeName)
        else -> throw IllegalStateException("Unsupported annotation for ${field.type}")
      }
      else -> field.type!!.typeName
    }

    val kotlinType = generatedTypeName(extend.member(field))

    val builder = TypeSpec.annotationBuilder(kotlinType)
      .addModifiers(PUBLIC)
      .addAnnotation(
        AnnotationSpec.builder(Retention::class)
          .addMember("%T.%L", AnnotationRetention::class, AnnotationRetention.RUNTIME)
          .build(),
      )
      .addAnnotation(
        AnnotationSpec.builder(Target::class)
          .run {
            for (annotationTarget in annotationTargets) {
              addMember("%T.%L", AnnotationTarget::class, annotationTarget)
            }
            this
          }
          .build(),
      )
    if (field.documentation.isNotEmpty()) {
      builder.addKdoc("%L\n", field.documentation.sanitizeKdoc())
    }
    builder.primaryConstructor(
      FunSpec.constructorBuilder()
        .addParameter("value", returnType)
        .build(),
    )
    builder.addProperty(
      PropertySpec.builder("value", returnType, PUBLIC)
        .initializer("value")
        .build(),
    )
    return builder.build()
  }

  private fun Field.getDeclaration(allocatedName: String) = when {
    useArray -> CodeBlock.of("var %N: %T? = null", allocatedName, arrayListClassForType)
    isPacked && isScalar -> CodeBlock.of("var %N: MutableList<%T>? = null", allocatedName, type!!.typeName)
    isRepeated -> CodeBlock.of("val %N = mutableListOf<%T>()", allocatedName, type!!.typeName)
    isMap -> CodeBlock.of(
      "val %N = mutableMapOf<%T, %T>()",
      allocatedName,
      keyType.typeName,
      valueType.typeName,
    )
    else -> CodeBlock.of("var %N: %T = %L", allocatedName, typeNameForBuilderField, identityValue)
  }

  private val Field.typeNameForBuilderField: TypeName
    get() {
      val typeNameForBuilderSetter = typeNameForBuilderSetter()
      return when {
        isRepeated || isMap -> typeNameForBuilderSetter
        else -> {
          val nullable = encodeMode != EncodeMode.OMIT_IDENTITY || acceptsNull
          typeNameForBuilderSetter.copy(nullable = nullable)
        }
      }
    }

  private fun EnumType.identity(): CodeBlock {
    val enumConstant = constant(0) ?: return CodeBlock.of("null")
    return CodeBlock.of("%T.%N", type.typeName, nameAllocator(this)[enumConstant])
  }

  /**
   * The return [TypeName] is used by both as the field's type, and as the setter's parameter type.
   */
  private fun Field.typeNameForBuilderSetter(): TypeName {
    val type = type!!
    val baseClass = type.typeName
    return when (encodeMode!!) {
      EncodeMode.REPEATED -> List::class.asClassName().parameterizedBy(baseClass)
      EncodeMode.PACKED -> {
        if (useArray) {
          primitiveArrayClassForType.asTypeName()
        } else {
          List::class.asTypeName().parameterizedBy(baseClass)
        }
      }
      EncodeMode.MAP -> baseClass.copy(nullable = false)
      EncodeMode.NULL_IF_ABSENT -> baseClass.copy(nullable = true)
      else -> {
        when {
          type.isMessage -> baseClass.copy(nullable = true)
          else -> baseClass.copy(nullable = false)
        }
      }
    }
  }

  private val Field.typeNameForMessageField: TypeName
    get() {
      val type = type!!
      return when (encodeMode!!) {
        EncodeMode.MAP ->
          Map::class.asTypeName().parameterizedBy(keyType.typeName, valueType.typeName)
        EncodeMode.PACKED -> {
          when {
            useArray -> primitiveArrayClassForType.asTypeName()
            else -> List::class.asTypeName().parameterizedBy(type.typeName)
          }
        }
        EncodeMode.REPEATED -> List::class.asClassName().parameterizedBy(type.typeName)
        EncodeMode.NULL_IF_ABSENT -> type.typeName.copy(nullable = true)
        EncodeMode.REQUIRED -> type.typeName
        EncodeMode.OMIT_IDENTITY -> {
          when {
            type.isStructNull -> type.typeName.copy(nullable = true)
            isOneOf -> type.typeName.copy(nullable = true)
            type.isMessage -> type.typeName.copy(nullable = true)
            else -> type.typeName
          }
        }
      }
    }

  private val Field.identityValue: CodeBlock
    get() {
      return when (encodeMode!!) {
        EncodeMode.MAP -> CodeBlock.of("emptyMap()")
        EncodeMode.REPEATED -> CodeBlock.of("emptyList()")
        EncodeMode.PACKED -> {
          if (useArray) {
            emptyPrimitiveArrayForType
          } else {
            CodeBlock.of("emptyList()")
          }
        }
        EncodeMode.NULL_IF_ABSENT -> CodeBlock.of("null")
        EncodeMode.OMIT_IDENTITY -> {
          val protoType = type!!
          val type: Type? = schema.getType(protoType)
          if (protoType.isStructNull) return CodeBlock.of("null")
          if (isOneOf) return CodeBlock.of("null")
          when {
            protoType.isScalar -> PROTOTYPE_TO_IDENTITY_VALUES[protoType]
              ?: throw IllegalArgumentException("Unexpected scalar proto type: $protoType")
            type is MessageType -> CodeBlock.of("null")
            type is EnumType -> type.identity()
            else -> throw IllegalArgumentException(
              "Unexpected type $protoType for IDENTITY_IF_ABSENT",
            )
          }
        }
        // We run this code even if when we're not using the default value so we return something.
        EncodeMode.REQUIRED -> CodeBlock.of("null")
      }
    }

  private val Field.acceptsNull: Boolean
    get() {
      val type = type!!
      return when (encodeMode!!) {
        EncodeMode.MAP,
        EncodeMode.REPEATED,
        EncodeMode.PACKED,
        EncodeMode.REQUIRED,
        -> false
        EncodeMode.NULL_IF_ABSENT -> true
        EncodeMode.OMIT_IDENTITY -> {
          when {
            type.isStructNull -> true
            isOneOf -> true
            type.isMessage -> true
            else -> false
          }
        }
      }
    }

  private fun optionAnnotations(options: Options): List<AnnotationSpec> {
    val result = mutableListOf<AnnotationSpec>()
    for ((key, value) in options.map) {
      val annotationSpec = optionAnnotation(key, value!!)
      if (annotationSpec != null) {
        result.add(annotationSpec)
      }
    }
    return result
  }

  private fun optionAnnotation(protoMember: ProtoMember, value: Any): AnnotationSpec? {
    if (!emitAppliedOptions) return null

    val field: Field = schema.getField(protoMember) ?: return null
    if (!eligibleAsAnnotationMember(schema, field)) return null

    val type: ClassName = memberToKotlinName[protoMember] as ClassName
    val fieldValue = defaultFieldInitializer(field.type!!, value, annotation = true)

    return AnnotationSpec.builder(type)
      .addMember(fieldValue)
      .build()
  }

  /**
   * Converts a snake_case name to CamelCase for use as a sealed oneof type name.
   * For example: `card_id` → `CardId`, `bank_account` → `BankAccount`.
   */
  private fun String.toCamelCase(): String = split("_").joinToString("") { part ->
    part.replaceFirstChar { it.uppercaseChar() }
  }

  private fun oneOfClassName(oneOf: OneOf): String = when (oneofMode) {
    OneofMode.SEALED_CLASS -> oneOf.name.toCamelCase()
    else -> boxedOneOfClassName(oneOf.name)
  }

  /**
   * Generates top-level extension properties that read values from sealed oneof instances.
   *
   * Example:
   * ```
   * public val PaymentMethodChoice.Method.card_id: String?
   *   get() = (this as? PaymentMethodChoice.Method.CardId)?.value
   *
   * public val PaymentMethodChoice.Method.bank_account: BankAccount?
   *   get() = (this as? PaymentMethodChoice.Method.BankAccount)?.value
   * ```
   */
  private fun MessageType.sealedOneOfAccessors(): List<PropertySpec> {
    val accessors = mutableListOf<PropertySpec>()
    val className = typeName as ClassName
    val nameAllocator = nameAllocator(this)

    for (oneOf in sealedOneOfs()) {
      val sealedClassName = className.nestedClass(nameAllocator[boxedOneOfClassName(oneOf.name)])
      val subclassNameAllocator = sealedSubclassNameAllocator(oneOf)
      val accessorNameAllocator = NameAllocator(preallocateKeywords = !escapeKotlinKeywords)

      for (field in oneOf.fields) {
        val fieldName = if (field.name == field.type!!.simpleName || hasEponymousType(schema, field)) {
          accessorNameAllocator.newName(legacyQualifiedFieldName(field), field)
        } else {
          accessorNameAllocator.newName(field.name, field)
        }
        val subclassName = sealedClassName.nestedClass(subclassNameAllocator[field])
        accessors += PropertySpec.builder(fieldName, field.type!!.typeName.copy(nullable = true))
          .receiver(sealedClassName)
          .apply {
            if (field.isDeprecated) {
              addAnnotation(
                AnnotationSpec.builder(Deprecated::class)
                  .addMember("message = %S", "${field.name} is deprecated")
                  .build(),
              )
            }
            for (annotation in optionAnnotations(field.options)) {
              addAnnotation(annotation)
            }
            if (field.documentation.isNotBlank()) {
              addKdoc("%L\n", field.documentation.sanitizeKdoc())
            }
          }
          .getter(
            FunSpec.getterBuilder()
              .addModifiers(INLINE)
              .addStatement("return (this as? %T)?.value", subclassName)
              .build(),
          )
          .build()
      }
    }

    for (nestedType in nestedTypes) {
      accessors += generateSealedOneOfAccessors(nestedType)
    }

    return accessors
  }

  /**
   * Generates a sealed class for a oneof.
   *
   * Example:
   * ```
   * public sealed class Method {
   *   public data class CardId(public val value: String) : Method()
   *   public data class BankAccount(public val value: BankAccount) : Method()
   *   public data class CashBalanceCents(public val value: Int) : Method()
   * }
   * ```
   */
  private fun sealedOneOfClass(sealedClassName: ClassName, oneOf: OneOf): TypeSpec {
    val builder = TypeSpec.classBuilder(sealedClassName)
      .addModifiers(KModifier.SEALED)
      .apply {
        if (oneOf.documentation.isNotBlank()) {
          addKdoc("%L\n", oneOf.documentation.sanitizeKdoc())
        }
        for (annotation in optionAnnotations(oneOf.options)) {
          addAnnotation(annotation)
        }
      }

    val subclassNameAllocator = sealedSubclassNameAllocator(oneOf)
    for (field in oneOf.fields) {
      val subclassName = subclassNameAllocator[field]
      val valueType = field.type!!.typeName
      val subclass = TypeSpec.classBuilder(subclassName)
        .addModifiers(DATA)
        .superclass(sealedClassName)
        .primaryConstructor(
          FunSpec.constructorBuilder()
            .addParameter("value", valueType)
            .build(),
        )
        .addProperty(
          PropertySpec.builder("value", valueType)
            .initializer("value")
            .build(),
        )
        .apply {
          if (field.type == ProtoType.STRING || field.type!!.printsNestedStrings) {
            // The data class `toString` would print the string without escaping it.
            val sanitizeName = if (field.type == ProtoType.STRING) "sanitize" else "sanitizeAny"
            addFunction(
              FunSpec.builder("toString")
                .addModifiers(KModifier.OVERRIDE)
                .returns(String::class)
                .addStatement(
                  "return %P",
                  CodeBlock.of("%L(value=\${%M(value)})", subclassName, MemberName("com.squareup.wire.internal", sanitizeName)),
                )
                .build(),
            )
          }
          addAnnotation(wireOneofFieldAnnotation(field))
          if (field.isDeprecated) {
            addAnnotation(
              AnnotationSpec.builder(Deprecated::class)
                .addMember("message = %S", "${field.name} is deprecated")
                .build(),
            )
          }
          for (annotation in optionAnnotations(field.options)) {
            addAnnotation(annotation)
          }
          if (field.documentation.isNotBlank()) {
            addKdoc("%L\n", field.documentation.sanitizeKdoc())
          }
        }
        .build()
      builder.addType(subclass)
    }

    return builder.build()
  }

  /**
   * Generates a class for this boxed oneof.
   *
   * Example:
   * ```
   * public class Option<T>(
   *   tag: Int,
   *   adapter: ProtoAdapter<T>,
   *   declaredName: String
   * ) : OneOf.Key<T>(tag, adapter, declaredName) {
   *   public fun create(value: T): OneOf<Option<T>, T> = OneOf(this, value)
   *
   *   public fun decode(reader: ProtoReader): OneOf<Option<T>, T> = create(adapter.decode(reader))
   * }
   * ```
   */
  private fun oneOfBoxType(boxClassName: ClassName, oneOf: OneOf): TypeSpec {
    val typeVariable = TypeVariableName("T")
    return TypeSpec.classBuilder(boxClassName)
      .addTypeVariable(typeVariable)
      .apply {
        if (oneOf.documentation.isNotBlank()) {
          addKdoc("%L\n", oneOf.documentation.sanitizeKdoc())
        }
      }
      .primaryConstructor(
        FunSpec.constructorBuilder()
          .addParameter("tag", Int::class)
          .addParameter("adapter", ProtoAdapter::class.asClassName().parameterizedBy(typeVariable))
          .addParameter("declaredName", String::class)
          .apply {
            // Only oneofs with redacted members need it. The others keep the three-parameter shape.
            if (oneOf.fields.any { it.isRedacted }) {
              addParameter(
                ParameterSpec.builder("redacted", Boolean::class)
                  .defaultValue("false")
                  .build(),
              )
            }
          }
          .build(),
      )
      .superclass(
        com.squareup.wire.OneOf.Key::class.asClassName().parameterizedBy(typeVariable),
      )
      .addSuperclassConstructorParameter("%L", "tag")
      .addSuperclassConstructorParameter("%L", "adapter")
      .addSuperclassConstructorParameter("%L", "declaredName")
      .apply {
        if (oneOf.fields.any { it.isRedacted }) {
          addSuperclassConstructorParameter("%L", "redacted")
        }
      }
      .addFunction(
        FunSpec.builder("create")
          .addParameter("value", typeVariable)
          .addStatement("return %T(this, %L)", com.squareup.wire.OneOf::class, "value")
          .returns(
            com.squareup.wire.OneOf::class.asClassName().parameterizedBy(
              boxClassName.parameterizedBy(typeVariable),
              typeVariable,
            ),
          )
          .build(),
      )
      .addFunction(boxedOneOfDecode(PROTO_READER, boxClassName, typeVariable))
      .apply {
        if (emitProtoReader32) {
          addFunction(boxedOneOfDecode(PROTO_READER_32, boxClassName, typeVariable))
        }
      }
      .build()
  }

  private fun boxedOneOfDecode(
    protoReaderType: ClassName,
    boxClassName: ClassName,
    typeVariable: TypeVariableName,
  ) = FunSpec.builder("decode")
    .addParameter("reader", protoReaderType)
    .returns(
      com.squareup.wire.OneOf::class.asClassName().parameterizedBy(
        boxClassName.parameterizedBy(typeVariable),
        typeVariable,
      ),
    )
    .addStatement("return create(%L.decode(%L))", "adapter", "reader")
    .build()

  /**
   * Example:
   * ```
   * @JvmStatic
   * public val CHOICE_KEYS: Set<Choice<*>> = setOf(CHOICE_BUTTON_ELEMENT,
   *     CHOICE_LOCAL_IMAGE_ELEMENT, CHOICE_REMOTE_IMAGE_ELEMENT)
   * ```
   */
  private fun addOneOfKeys(
    companionBuilder: TypeSpec.Builder,
    oneOf: OneOf,
    boxClassName: ClassName,
    nameAllocator: NameAllocator,
  ) {
    val keyFieldNames = mutableListOf<String>()
    for (field in oneOf.fields) {
      val oneOfKey = oneOfKey(oneOf.name, field, boxClassName, nameAllocator)
      keyFieldNames.add(oneOfKey.name)
      companionBuilder.addProperty(oneOfKey)
    }

    val fieldName = nameAllocator[oneOf]
    val keysFieldName = boxedOneOfKeysFieldName(fieldName)
    val allKeys = PropertySpec
      .builder(
        keysFieldName,
        Set::class.asClassName().parameterizedBy(boxClassName.parameterizedBy(STAR)),
      )
      .addAnnotation(ClassName(jvmAnnotationPackage, "JvmStatic"))
      .initializer(
        CodeBlock.of(
          """setOf(${keyFieldNames.map { "%L" }.joinToString(", ")})""",
          *keyFieldNames.toTypedArray(),
        ),
      )
      .build()
    companionBuilder.addProperty(allKeys)
  }

  /**
   * Example:
   * ```
   * public val CHOICE_BUTTON_ELEMENT: Choice<ButtonElement> = Choice<ButtonElement>(tag = 1,
   *     adapter = ButtonElement.ADAPTER, declaredName = "button_element")
   * ```/Users/bquenaudon/workspace/wire/wire-tests/src/commonTest/kotlin/com/squareup/wire/BoxOneOfTest.kt
   */
  private fun oneOfKey(
    oneOfName: String,
    field: Field,
    boxClassName: ClassName,
    nameAllocator: NameAllocator,
  ): PropertySpec {
    val name = nameAllocator[boxedOneOfKeyFieldName(oneOfName, field.name)]
    return PropertySpec.builder(name, boxClassName.parameterizedBy(field.type!!.typeName))
      .apply {
        if (field.isDeprecated) {
          addAnnotation(
            AnnotationSpec.builder(Deprecated::class)
              .addMember("message = %S", "${field.name} is deprecated")
              .build(),
          )
        }
        for (annotation in optionAnnotations(field.options)) {
          addAnnotation(annotation)
        }
      }
      .initializer(
        buildCodeBlock {
          add(
            "%T<%T>(%L = %L, %L = %L, %L = %S",
            boxClassName,
            field.type!!.typeName,
            "tag",
            field.tag,
            "adapter",
            field.getAdapterName(),
            "declaredName",
            field.name,
          )
          // Redacted keys let the runtime redact the oneof and print it without the value.
          if (field.isRedacted) add(", %L = %L", "redacted", "true")
          add(")")
        },
      )
      .build()
  }

  private fun wireOneofFieldAnnotation(field: Field): AnnotationSpec = AnnotationSpec.builder(WireOneofField::class)
    .addMember("tag = %L", field.tag)
    .addMember("adapter = %S", field.type!!.adapterString())
    .apply {
      if (field.isRedacted) addMember("redacted = true")
      val jsonName = field.jsonName
      if (jsonName != null && jsonName != field.name) {
        addMember("jsonName = %S", jsonName)
      }
    }
    .addMember("declaredName = %S", field.name)
    .build()

  /** True for types whose string content is escaped by `sanitize`, like `string` itself. */
  private val ProtoType.printsStrings: Boolean
    get() = this == ProtoType.STRING || printsNestedStrings

  /**
   * True for types that print strings the generated code cannot reach directly: wrapped strings and
   * the `google.protobuf.Struct` family. These go through `sanitizeAny`.
   */
  private val ProtoType.printsNestedStrings: Boolean
    get() = this == ProtoType.STRING_VALUE ||
      this == ProtoType.STRUCT_MAP ||
      this == ProtoType.STRUCT_LIST ||
      this == ProtoType.STRUCT_VALUE

  private fun MessageType.fieldsAndFlatOneOfFieldsAndBoxedOneOfs(): List<Any> {
    val fieldsAndFlatOneOfFields: List<Field> =
      declaredFields + extensionFields + flatOneOfs().flatMap { it.fields }

    return (fieldsAndFlatOneOfFields + boxOneOfs() + sealedOneOfs())
      .sortedBy { fieldOrOneOf ->
        when (fieldOrOneOf) {
          is Field -> fieldOrOneOf.location.line
          // TODO(Benoit) If boxed/sealed oneofs without fields become a problem, we can add
          //  location to oneofs and use that.
          is OneOf -> fieldOrOneOf.fields.getOrNull(0)?.location?.line ?: 0
          else -> throw IllegalArgumentException("Unexpected element: $fieldOrOneOf")
        }
      }
  }

  private fun MessageType.flatOneOfs(): List<OneOf> = when (oneofMode) {
    OneofMode.FLAT -> oneOfs.filter { it.fields.size < boxOneOfsMinSize }
    else -> listOf()
  }

  private fun MessageType.boxOneOfs(): List<OneOf> = when (oneofMode) {
    OneofMode.FLAT -> oneOfs.filter { it.fields.size >= boxOneOfsMinSize }
    OneofMode.BOXED -> oneOfs
    OneofMode.SEALED_CLASS -> listOf()
  }

  private fun MessageType.sealedOneOfs(): List<OneOf> = when (oneofMode) {
    OneofMode.SEALED_CLASS -> oneOfs
    else -> listOf()
  }

  private fun sealedSubclassNameAllocator(oneOf: OneOf): NameAllocator = sealedSubclassNameAllocatorStore.getOrPut(oneOf) {
    NameAllocator(preallocateKeywords = !escapeKotlinKeywords).apply {
      for (field in oneOf.fields) {
        newName(field.name.toCamelCase(), field)
      }
    }
  }

  private fun MessageType.oneOfClassFor(oneOf: OneOf, nameAllocator: NameAllocator): TypeName {
    val nestedClass = (this.typeName as ClassName)
      .nestedClass(nameAllocator[boxedOneOfClassName(oneOf.name)])
    return if (oneOf in sealedOneOfs()) {
      nestedClass.copy(nullable = true)
    } else {
      com.squareup.wire.OneOf::class.asClassName()
        .parameterizedBy(nestedClass.parameterizedBy(STAR), STAR).copy(nullable = true)
    }
  }

  companion object {
    fun builtInType(protoType: ProtoType): Boolean = protoType in BUILT_IN_TYPES.keys

    private val BUILT_IN_TYPES = mapOf(
      ProtoType.BOOL to BOOLEAN,
      ProtoType.BYTES to ByteString::class.asClassName(),
      ProtoType.DOUBLE to DOUBLE,
      ProtoType.FLOAT to FLOAT,
      ProtoType.FIXED32 to INT,
      ProtoType.FIXED64 to LONG,
      ProtoType.INT32 to INT,
      ProtoType.INT64 to LONG,
      ProtoType.SFIXED32 to INT,
      ProtoType.SFIXED64 to LONG,
      ProtoType.SINT32 to INT,
      ProtoType.SINT64 to LONG,
      ProtoType.STRING to String::class.asClassName(),
      ProtoType.UINT32 to INT,
      ProtoType.UINT64 to LONG,
      ProtoType.ANY to ClassName("com.squareup.wire", "AnyMessage"),
      ProtoType.DURATION to ClassName("com.squareup.wire", "Duration"),
      ProtoType.TIMESTAMP to ClassName("com.squareup.wire", "Instant"),
      ProtoType.EMPTY to ClassName("kotlin", "Unit"),
      ProtoType.FIELD_MASK to ClassName("com.squareup.wire", "FieldMask"),
      ProtoType.RPC_STATUS to ClassName("com.squareup.wire.rpc", "RpcStatus"),
      ProtoType.STRUCT_MAP to ClassName("kotlin.collections", "Map")
        .parameterizedBy(ClassName("kotlin", "String"), STAR).copy(nullable = true),
      ProtoType.STRUCT_VALUE to ClassName("kotlin", "Any").copy(nullable = true),
      ProtoType.STRUCT_NULL to ClassName("kotlin", "Nothing").copy(nullable = true),
      ProtoType.STRUCT_LIST to ClassName("kotlin.collections", "List")
        .parameterizedBy(STAR).copy(nullable = true),
      ProtoType.DOUBLE_VALUE to DOUBLE.copy(nullable = true),
      ProtoType.FLOAT_VALUE to FLOAT.copy(nullable = true),
      ProtoType.INT64_VALUE to LONG.copy(nullable = true),
      ProtoType.UINT64_VALUE to LONG.copy(nullable = true),
      ProtoType.INT32_VALUE to INT.copy(nullable = true),
      ProtoType.UINT32_VALUE to INT.copy(nullable = true),
      ProtoType.BOOL_VALUE to BOOLEAN.copy(nullable = true),
      ProtoType.STRING_VALUE to String::class.asClassName().copy(nullable = true),
      ProtoType.BYTES_VALUE to ByteString::class.asClassName().copy(nullable = true),
    ) + GOOGLE_RPC_ERROR_DETAILS_TYPES.mapValues { (_, simpleNames) ->
      ClassName(GOOGLE_RPC_ERROR_DETAILS_PACKAGE, simpleNames)
    }
    private val PROTOTYPE_TO_IDENTITY_VALUES = mapOf(
      ProtoType.BOOL to CodeBlock.of("false"),
      ProtoType.STRING to CodeBlock.of("\"\""),
      ProtoType.BYTES to CodeBlock.of("%T.%L", ByteString::class, "EMPTY"),
      ProtoType.DOUBLE to CodeBlock.of("0.0"),
      ProtoType.FLOAT to CodeBlock.of("0f"),
      ProtoType.FIXED64 to CodeBlock.of("0L"),
      ProtoType.INT64 to CodeBlock.of("0L"),
      ProtoType.SFIXED64 to CodeBlock.of("0L"),
      ProtoType.SINT64 to CodeBlock.of("0L"),
      ProtoType.UINT64 to CodeBlock.of("0L"),
      ProtoType.FIXED32 to CodeBlock.of("0"),
      ProtoType.INT32 to CodeBlock.of("0"),
      ProtoType.SFIXED32 to CodeBlock.of("0"),
      ProtoType.SINT32 to CodeBlock.of("0"),
      ProtoType.UINT32 to CodeBlock.of("0"),
    )
    private val MESSAGE = Message::class.asClassName()
    private val WIRE_ENCLOSING_TYPE = WireEnclosingType::class.asClassName()
    private val ANDROID_MESSAGE = MESSAGE.peerClass("AndroidMessage")

    /** Messages with more singular message fields than this merge repeated occurrences eagerly. */
    private const val MAX_DEFERRED_MERGE_FIELDS = 64

    /** How many more singular fields than a plain field a merged message member of a sealed oneof counts for. */
    private const val SEALED_MERGE_EXTRA_WEIGHT = 2

    private val HAS_MERGES = MemberName("com.squareup.wire.internal", "hasMerges")
    private val FINISH_MERGE = MemberName("com.squareup.wire.internal", "finishMerge")
    private val FINISH_ONE_OF_MERGE = MemberName("com.squareup.wire.internal", "finishOneOfMerge")
    private val END_MERGES = MemberName("com.squareup.wire.internal", "endMerges")
    private val PROTO_READER = ProtoReader::class.asClassName()
    private val PROTO_READER_32 = ProtoReader32::class.asClassName()
    private val FOR_EACH_TAG = MemberName("com.squareup.wire", "forEachTag")

    @JvmStatic
    @JvmName("get")
    operator fun invoke(
      schema: Schema,
      profile: Profile = Profile(),
      emitAndroid: Boolean = false,
      javaInterop: Boolean = false,
      emitDeclaredOptions: Boolean = true,
      emitAppliedOptions: Boolean = true,
      rpcCallStyle: RpcCallStyle = RpcCallStyle.SUSPENDING,
      rpcRole: RpcRole = RpcRole.CLIENT,
      boxOneOfsMinSize: Int = 5_000,
      nameSuffix: String? = null,
      buildersOnly: Boolean = false,
      escapeKotlinKeywords: Boolean = false,
      enumMode: EnumMode = ENUM_CLASS,
      oneofMode: OneofMode = OneofMode.FLAT,
      emitProtoReader32: Boolean = false,
      mutableTypes: Boolean = false,
      explicitStreamingCalls: Boolean = false,
      makeImmutableCopies: Boolean = true,
      encodeInTagOrder: Boolean = false,
    ): KotlinGenerator {
      val typeToKotlinName = mutableMapOf<ProtoType, TypeName>()
      val memberToKotlinName = mutableMapOf<ProtoMember, TypeName>()

      fun putAll(
        kotlinPackage: String,
        enclosingClassName: ClassName?,
        enclosingTypeEmitsBuilder: Boolean,
        types: List<Type>,
      ) {
        val nameAllocator = NameAllocator(preallocateKeywords = false)
        // A message emits a nested `Builder` in javaInterop or buildersOnly mode. Reserve that
        // name so a nested proto type named `Builder` is renamed `Builder_` instead of clashing.
        if (enclosingTypeEmitsBuilder) nameAllocator.newName("Builder")
        for (type in types) {
          val simpleName = type.type.simpleName
          var candidate = if (mutableTypes && type !is EnumType) "Mutable$simpleName" else simpleName
          // A message named Builder also collides with its own generated nested Builder.
          if (!enclosingTypeEmitsBuilder &&
            (javaInterop || buildersOnly) &&
            type is MessageType &&
            candidate == "Builder"
          ) {
            candidate = "Builder_"
          }
          val name = nameAllocator.newName(candidate)
          val className = enclosingClassName?.nestedClass(name)
            ?: ClassName(kotlinPackage, name)
          typeToKotlinName[type.type] = className
          putAll(
            kotlinPackage,
            className,
            enclosingTypeEmitsBuilder = (javaInterop || buildersOnly) && type is MessageType,
            type.nestedTypes,
          )
        }
      }

      for (protoFile in schema.protoFiles) {
        val kotlinPackage = javaPackage(protoFile)
        putAll(kotlinPackage, null, enclosingTypeEmitsBuilder = false, protoFile.types)

        for (service in protoFile.services) {
          val className = ClassName(kotlinPackage, service.type.simpleName)
          typeToKotlinName[service.type] = className
        }

        putAllExtensions(
          schema,
          protoFile,
          protoFile.types,
          protoFile.extendList,
          memberToKotlinName,
        )
      }

      typeToKotlinName.putAll(BUILT_IN_TYPES)

      return KotlinGenerator(
        schema = schema,
        profile = profile,
        typeToKotlinName = typeToKotlinName,
        memberToKotlinName = memberToKotlinName,
        emitAndroid = emitAndroid,
        javaInterOp = javaInterop,
        emitDeclaredOptions = emitDeclaredOptions,
        emitAppliedOptions = emitAppliedOptions,
        rpcCallStyle = rpcCallStyle,
        rpcRole = rpcRole,
        boxOneOfsMinSize = boxOneOfsMinSize,
        nameSuffix = nameSuffix,
        buildersOnly = buildersOnly,
        escapeKotlinKeywords = escapeKotlinKeywords,
        enumMode = enumMode,
        oneofMode = oneofMode,
        emitProtoReader32 = emitProtoReader32,
        mutableTypes = mutableTypes,
        explicitStreamingCalls = explicitStreamingCalls,
        makeImmutableCopies = makeImmutableCopies,
        encodeInTagOrder = encodeInTagOrder,
      )
    }

    @Deprecated(level = DeprecationLevel.HIDDEN, message = "Obsolete, for compiled code before encodeInTagOrder was added.")
    @JvmStatic
    @JvmName("get")
    operator fun invoke(
      schema: Schema,
      profile: Profile = Profile(),
      emitAndroid: Boolean = false,
      javaInterop: Boolean = false,
      emitDeclaredOptions: Boolean = true,
      emitAppliedOptions: Boolean = true,
      rpcCallStyle: RpcCallStyle = RpcCallStyle.SUSPENDING,
      rpcRole: RpcRole = RpcRole.CLIENT,
      boxOneOfsMinSize: Int = 5_000,
      nameSuffix: String? = null,
      buildersOnly: Boolean = false,
      escapeKotlinKeywords: Boolean = false,
      enumMode: EnumMode = ENUM_CLASS,
      oneofMode: OneofMode = OneofMode.FLAT,
      emitProtoReader32: Boolean = false,
      mutableTypes: Boolean = false,
      explicitStreamingCalls: Boolean = false,
      makeImmutableCopies: Boolean = true,
    ): KotlinGenerator = invoke(
      schema = schema,
      profile = profile,
      emitAndroid = emitAndroid,
      javaInterop = javaInterop,
      emitDeclaredOptions = emitDeclaredOptions,
      emitAppliedOptions = emitAppliedOptions,
      rpcCallStyle = rpcCallStyle,
      rpcRole = rpcRole,
      boxOneOfsMinSize = boxOneOfsMinSize,
      nameSuffix = nameSuffix,
      buildersOnly = buildersOnly,
      escapeKotlinKeywords = escapeKotlinKeywords,
      enumMode = enumMode,
      oneofMode = oneofMode,
      emitProtoReader32 = emitProtoReader32,
      mutableTypes = mutableTypes,
      explicitStreamingCalls = explicitStreamingCalls,
      makeImmutableCopies = makeImmutableCopies,
      encodeInTagOrder = false,
    )

    private fun putAllExtensions(
      schema: Schema,
      protoFile: ProtoFile,
      types: List<Type>,
      extendList: List<Extend>,
      memberToKotlinName: MutableMap<ProtoMember, TypeName>,
    ) {
      for (extend in extendList) {
        if (extend.annotationTargets.isEmpty()) continue
        for (field in extend.fields) {
          if (!eligibleAsAnnotationMember(schema, field)) continue
          val protoMember = extend.member(field)
          val annotationName = annotationName(protoFile, field, ClassNameFactory())
          if (memberToKotlinName.containsValue(annotationName)) {
            // To avoid conflicts for same named options of different types, we generate a more
            // precise name. i.e. 'ObjectiveOption' will become 'ObjectiveFieldOption'.
            memberToKotlinName[protoMember] = annotationName(
              protoFile = protoFile,
              extension = field,
              factory = ClassNameFactory(),
              simpleNameSuffix = extend.type!!.simpleName.substringBeforeLast('s'),
            )
          } else {
            memberToKotlinName[protoMember] = annotationName
          }
        }
      }
      for (type in types) {
        putAllExtensions(
          schema,
          protoFile,
          type.nestedTypes,
          type.nestedExtendList,
          memberToKotlinName,
        )
      }
    }

    private class ClassNameFactory : NameFactory<ClassName> {
      override fun newName(packageName: String, simpleName: String): ClassName = ClassName(packageName, simpleName)

      override fun nestedName(enclosing: ClassName, simpleName: String): ClassName = enclosing.nestedClass(simpleName)
    }

    private val Extend.annotationTargets: List<AnnotationTarget>
      get() = when (type) {
        MESSAGE_OPTIONS, ENUM_OPTIONS, SERVICE_OPTIONS, ONEOF_OPTIONS -> listOf(AnnotationTarget.CLASS)
        FIELD_OPTIONS, ENUM_VALUE_OPTIONS ->
          listOf(
            // Class is required when oneofMode is `SEALED_CLASS`.
            AnnotationTarget.CLASS,
            AnnotationTarget.PROPERTY,
            AnnotationTarget.FIELD,
          )
        METHOD_OPTIONS -> listOf(AnnotationTarget.FUNCTION)
        else -> listOf()
      }

    internal fun String.sanitizeKdoc(): String = this
      // Remove trailing whitespace on each line.
      .replace("[^\\S\n]+\n".toRegex(), "\n")
      .replace("\\s+$".toRegex(), "")
      .replace("\\*/".toRegex(), "&#42;/")
      .replace("/\\*".toRegex(), "/&#42;")
      .replace("""[""", """\[""")
      .replace("""]""", """\]""")

    private const val DOUBLE_FULL_BLOCK = "\u2588\u2588"

    /**
     * Maximum number of fields to process in a single function to avoid hitting bytecode limits. Right now this
     * is only used in `redact` of [MessageType] adapters but may also be necessary in other functions in the future.
     */
    private const val FIELD_CHUNK_SIZE = 100
  }
}

private fun PropertySpec.Builder.jvmFieldIf(addJvmField: Boolean, jvmAnnotationPackage: String): PropertySpec.Builder = if (addJvmField) {
  this.addAnnotation(
    ClassName(jvmAnnotationPackage, "JvmField"),
  )
} else {
  this
}
