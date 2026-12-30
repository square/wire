/*
 * Copyright (C) 2019 Square, Inc.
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
@file:JvmName("Internal")
@file:JvmMultifileClass
@file:Suppress("FunctionName")

package com.squareup.wire.internal

import com.squareup.wire.ByteArrayProtoReader32
import com.squareup.wire.Duration
import com.squareup.wire.FieldEncoding
import com.squareup.wire.FieldMask
import com.squareup.wire.Instant
import com.squareup.wire.MergeContext
import com.squareup.wire.Message
import com.squareup.wire.MissingRequiredFieldsException
import com.squareup.wire.OneOf
import com.squareup.wire.ProtoAdapter
import com.squareup.wire.ProtoReader
import com.squareup.wire.ProtoReader32
import com.squareup.wire.ProtoReader32AsProtoReader
import com.squareup.wire.ProtoWriter
import com.squareup.wire.ReverseProtoWriter
import com.squareup.wire.mergeContext
import kotlin.jvm.JvmMultifileClass
import kotlin.jvm.JvmName
import okio.Buffer
import okio.ByteString

// Methods for generated code use only. Not subject to public API rules.

fun <T> newMutableList(): MutableList<T> = MutableOnWriteList(emptyList())

fun <K, V> newMutableMap(): MutableMap<K, V> = LinkedHashMap()

@Deprecated(
  message = "Please regenerate code using wire-compiler version 3.0.0 or higher.",
  replaceWith = ReplaceWith("com.squareup.internal.Internal.copyOf(list)"),
)
fun <T> copyOf(@Suppress("UNUSED_PARAMETER") name: String, list: List<T>?): MutableList<T> = copyOf(list!!)

fun <T> copyOf(list: List<T>): MutableList<T> = if (list === emptyList<T>() || list is ImmutableList<*>) {
  MutableOnWriteList(list)
} else {
  ArrayList(list)
}

@Deprecated(
  message = "Please regenerate code using wire-compiler version 3.0.0 or higher.",
  replaceWith = ReplaceWith("com.squareup.internal.Internal.copyOf(map)"),
)
fun <K, V> copyOf(@Suppress("UNUSED_PARAMETER") name: String, map: Map<K, V>?): MutableMap<K, V> = copyOf(map!!)

fun <K, V> copyOf(map: Map<K, V>): MutableMap<K, V> = LinkedHashMap(map)

fun <T> immutableCopyOf(name: String, list: List<T>): List<T> {
  @Suppress("NAME_SHADOWING")
  var list = list
  if (list is MutableOnWriteList<*>) {
    list = (list as MutableOnWriteList<T>).mutableList
  }
  if (list === emptyList<T>() || list is ImmutableList<*>) {
    return list
  }
  val result = ImmutableList(list)
  // Check after the list has been copied to defend against races.
  require(null !in result) { "$name.contains(null)" }
  @Suppress("UNCHECKED_CAST")
  return result as List<T>
}

fun <K, V> immutableCopyOf(name: String, map: Map<K, V>): Map<K, V> {
  if (map.isEmpty()) {
    return emptyMap()
  }
  val result = LinkedHashMap(map)
  // Check after the map has been copied to defend against races.
  require(null !in (result.keys as Collection<K?>)) { "$name.containsKey(null)" }
  require(null !in (result.values as Collection<V?>)) { "$name.containsValue(null)" }
  return result.toUnmodifiableMap()
}

/** Confirms the values of [map] are structs and returns an immutable copy. */
fun <K, V> immutableCopyOfMapWithStructValues(name: String, map: Map<K, V>): Map<K, V> {
  val copy = mutableMapOf<K, Any?>()
  for ((k, v) in map) {
    require(k != null) { "$name.containsKey(null)" }
    copy[k] = immutableCopyOfStruct(name, v)
  }
  @Suppress("UNCHECKED_CAST")
  return copy.toUnmodifiableMap() as Map<K, V>
}

/** Confirms [value] is a struct and returns an immutable copy. */
fun <T> immutableCopyOfStruct(name: String, value: T): T = when (value) {
  null -> value
  is Boolean -> value
  is Double -> value
  is String -> value
  is List<*> -> {
    val copy = mutableListOf<Any?>()
    for (element in value) {
      copy += immutableCopyOfStruct(name, element)
    }
    @Suppress("UNCHECKED_CAST")
    copy.toUnmodifiableList() as T
  }
  is Map<*, *> -> {
    val copy = mutableMapOf<Any?, Any?>()
    for ((k, v) in value) {
      copy[immutableCopyOfStruct(name, k)] = immutableCopyOfStruct(name, v)
    }
    @Suppress("UNCHECKED_CAST")
    copy.toUnmodifiableMap() as T
  }
  else -> {
    throw IllegalArgumentException(
      "struct value $name must be a JSON type " +
        "(null, Boolean, Double, String, List, or Map) but was ${value.typeName}: $value",
    )
  }
}

private val Any.typeName
  get() = this::class

@JvmName("-redactElements") // Hide from Java
fun <T> List<T>.redactElements(adapter: ProtoAdapter<T>): List<T> = map(adapter::redact)

@JvmName("-redactElements") // Hide from Java
fun <K, V> Map<K, V>.redactElements(adapter: ProtoAdapter<V>): Map<K, V> = mapValues { (_, value) -> adapter.redact(value) }

/**
 * Redacts the value of a boxed oneof. Generated code calls this so that `redact` has the same size
 * whatever the number of oneof members.
 *
 * A null oneof stays null, and so does one with a redacted key. A member redacts through its
 * adapter when its value is a [Message] or its adapter is a well-known type that redacts, like
 * `Struct`, `Value`, `ListValue`, `Duration`, `Timestamp`, and `Empty`. If that gives null, the
 * whole oneof is null. Every other member keeps its value, including scalars, enums, and wrappers.
 */
@JvmName("-redactOneOf") // Hide from Java
fun <O : OneOf<*, *>> O?.redactOneOf(): O? {
  if (this == null) return null
  @Suppress("UNCHECKED_CAST") // The key and the value of a OneOf always have the same type.
  val key = key as OneOf.Key<Any?>
  if (key.redacted) return null
  if (value !is Message<*, *> && !key.adapter.isRedactingBuiltIn()) return this
  val redactedValue = key.adapter.redact(value) ?: return null
  @Suppress("UNCHECKED_CAST") // The new OneOf has the same key, so it has the same type.
  return OneOf(key, redactedValue) as O
}

/** True for the well-known adapters that Wire maps to platform types and that redact their value. */
private fun ProtoAdapter<*>.isRedactingBuiltIn(): Boolean = when (this) {
  ProtoAdapter.STRUCT_MAP,
  ProtoAdapter.STRUCT_LIST,
  ProtoAdapter.STRUCT_VALUE,
  ProtoAdapter.DURATION,
  ProtoAdapter.INSTANT,
  ProtoAdapter.EMPTY,
  ProtoAdapter.FIELD_MASK,
  -> true
  else -> false
}

@Suppress("SuspiciousEqualsCombination")
fun equals(a: Any?, b: Any?): Boolean = a === b || (a != null && a == b)

/**
 * Create an exception for missing required fields.
 *
 * @param args Alternating field value and field name pairs.
 */
fun missingRequiredFields(vararg args: Any?): IllegalStateException {
  var plural = ""
  val fields = buildString {
    for (i in args.indices step 2) {
      if (args[i] == null) {
        if (isNotEmpty()) {
          plural = "s" // Found more than one missing field
        }
        append("\n  ")
        append(args[i + 1])
      }
    }
  }
  throw MissingRequiredFieldsException("Required field$plural not set:$fields")
}

/** Throw [NullPointerException] if any of `list`'s items is null. */
fun checkElementsNotNull(list: List<*>) {
  for (i in list.indices) {
    if (list[i] == null) {
      throw NullPointerException("Element at index $i is null")
    }
  }
}

/** Throw [NullPointerException] if any of`map`'s keys or values is null. */
fun checkElementsNotNull(map: Map<*, *>) {
  for ((key, value) in map) {
    if (key == null) {
      throw NullPointerException("map.containsKey(null)")
    }
    if (value == null) {
      throw NullPointerException("Value for key $key is null")
    }
  }
}

/** Returns the number of non-null values in `a, b`. */
fun countNonNull(a: Any?, b: Any?): Int = (if (a != null) 1 else 0) + (if (b != null) 1 else 0)

/** Returns the number of non-null values in `a, b, c`. */
fun countNonNull(a: Any?, b: Any?, c: Any?): Int = (if (a != null) 1 else 0) + (if (b != null) 1 else 0) + (if (c != null) 1 else 0)

/** Returns the number of non-null values in `a, b, c, d, rest`. */
fun countNonNull(a: Any?, b: Any?, c: Any?, d: Any?, vararg rest: Any?): Int {
  var result = 0
  if (a != null) result++
  if (b != null) result++
  if (c != null) result++
  if (d != null) result++
  for (o in rest) {
    if (o != null) result++
  }
  return result
}

private const val ESCAPED_CHARS = ",[]{}\\"

/**
 * Returns [value] in a form that has no control characters, so printing it cannot start a new line
 * in a log. Rules:
 *
 *  * The characters `,[]{}` and `\` get a `\` prefix.
 *  * Newline, carriage return, and tab become `\n`, `\r`, and `\t`.
 *  * U+2028 and U+2029 become `\u2028` and `\u2029`.
 *  * The direction controls U+061C, U+200E, U+200F, U+202A to U+202E, and U+2066 to U+2069, and the
 *    byte order mark U+FEFF, become `\u` and four lowercase hex digits like `\u202e`. They can
 *    reorder or hide text when someone reads a log line.
 *  * Every other control character becomes `\u` and four lowercase hex digits, like `\u001b` for
 *    ESC. Control characters are U+0000 to U+001F and U+007F to U+009F.
 *  * All other characters stay as they are.
 */
fun sanitize(value: String): String = buildString(value.length) {
  value.forEach { char ->
    when {
      char in ESCAPED_CHARS -> {
        append('\\')
        append(char)
      }
      char == '\n' -> append("\\n")
      char == '\r' -> append("\\r")
      char == '\t' -> append("\\t")
      char.isISOControl() || char == '\u2028' || char == '\u2029' || char.isDirectionControl() -> {
        append("\\u")
        append(char.code.toString(16).padStart(4, '0'))
      }
      else -> append(char)
    }
  }
}

private fun Char.isDirectionControl(): Boolean = this == '\u061C' ||
  this == '\u200E' ||
  this == '\u200F' ||
  this in '\u202A'..'\u202E' ||
  this in '\u2066'..'\u2069' ||
  this == '\uFEFF'

/** Returns a list of [values], each escaped with [sanitize]. */
fun sanitize(values: List<String>): String = values.joinToString(prefix = "[", postfix = "]", transform = ::sanitize)

/** Returns [values] like [Map.toString], with each string key and value escaped by [sanitize]. */
fun sanitize(values: Map<*, *>): String = values.entries.joinToString(prefix = "{", postfix = "}") { (key, value) ->
  "${sanitizeAny(key)}=${sanitizeAny(value)}"
}

/**
 * Returns [value] like `toString()`, with strings inside it escaped by [sanitize]. This covers
 * strings in lists and maps, such as the values of `google.protobuf.Struct`.
 */
fun sanitizeAny(value: Any?): String = when (value) {
  is String -> sanitize(value)
  is List<*> -> value.joinToString(prefix = "[", postfix = "]", transform = ::sanitizeAny)
  is Map<*, *> -> sanitize(value)
  else -> value.toString()
}

fun boxedOneOfClassName(oneOfName: String): String = oneOfName.replaceFirstChar(Char::titlecase)

/**
 * Maps [oneOfName] and [fieldName] to the companion object key representing a boxed oneof field.
 */
fun boxedOneOfKeyFieldName(oneOfName: String, fieldName: String): String = (oneOfName + "_" + fieldName).uppercase()

/** Maps [oneOfName] to the companion object field of type `Set` containing the eligible keys.  */
fun boxedOneOfKeysFieldName(oneOfName: String): String = "${oneOfName}_keys".uppercase()

fun encodeArray_int32(array: IntArray, writer: ReverseProtoWriter, tag: Int) {
  if (array.isNotEmpty()) {
    val byteCountBefore = writer.byteCount
    for (i in (array.size - 1) downTo 0) {
      writer.writeSignedVarint32(array[i])
    }
    writer.writeVarint32(writer.byteCount - byteCountBefore)
    writer.writeTag(tag, FieldEncoding.LENGTH_DELIMITED)
  }
}

fun encodeArray_uint32(array: IntArray, writer: ReverseProtoWriter, tag: Int) {
  if (array.isNotEmpty()) {
    val byteCountBefore = writer.byteCount
    for (i in (array.size - 1) downTo 0) {
      writer.writeVarint32(array[i])
    }
    writer.writeVarint32(writer.byteCount - byteCountBefore)
    writer.writeTag(tag, FieldEncoding.LENGTH_DELIMITED)
  }
}

fun encodeArray_sint32(array: IntArray, writer: ReverseProtoWriter, tag: Int) {
  if (array.isNotEmpty()) {
    val byteCountBefore = writer.byteCount
    for (i in (array.size - 1) downTo 0) {
      writer.writeVarint32(ProtoWriter.encodeZigZag32(array[i]))
    }
    writer.writeVarint32(writer.byteCount - byteCountBefore)
    writer.writeTag(tag, FieldEncoding.LENGTH_DELIMITED)
  }
}

fun encodeArray_fixed32(array: IntArray, writer: ReverseProtoWriter, tag: Int) {
  if (array.isNotEmpty()) {
    val byteCountBefore = writer.byteCount
    for (i in (array.size - 1) downTo 0) {
      writer.writeFixed32(array[i])
    }
    writer.writeVarint32(writer.byteCount - byteCountBefore)
    writer.writeTag(tag, FieldEncoding.LENGTH_DELIMITED)
  }
}

fun encodeArray_sfixed32(array: IntArray, writer: ReverseProtoWriter, tag: Int) = encodeArray_fixed32(array, writer, tag)

fun encodeArray_int64(array: LongArray, writer: ReverseProtoWriter, tag: Int) {
  if (array.isNotEmpty()) {
    val byteCountBefore = writer.byteCount
    for (i in (array.size - 1) downTo 0) {
      writer.writeVarint64(array[i])
    }
    writer.writeVarint32(writer.byteCount - byteCountBefore)
    writer.writeTag(tag, FieldEncoding.LENGTH_DELIMITED)
  }
}

fun encodeArray_uint64(array: LongArray, writer: ReverseProtoWriter, tag: Int) = encodeArray_int64(array, writer, tag)

fun encodeArray_sint64(array: LongArray, writer: ReverseProtoWriter, tag: Int) {
  if (array.isNotEmpty()) {
    val byteCountBefore = writer.byteCount
    for (i in (array.size - 1) downTo 0) {
      writer.writeVarint64(ProtoWriter.encodeZigZag64(array[i]))
    }
    writer.writeVarint32(writer.byteCount - byteCountBefore)
    writer.writeTag(tag, FieldEncoding.LENGTH_DELIMITED)
  }
}

fun encodeArray_fixed64(array: LongArray, writer: ReverseProtoWriter, tag: Int) {
  if (array.isNotEmpty()) {
    val byteCountBefore = writer.byteCount
    for (i in (array.size - 1) downTo 0) {
      writer.writeFixed64(array[i])
    }
    writer.writeVarint32(writer.byteCount - byteCountBefore)
    writer.writeTag(tag, FieldEncoding.LENGTH_DELIMITED)
  }
}

fun encodeArray_sfixed64(array: LongArray, writer: ReverseProtoWriter, tag: Int) = encodeArray_fixed64(array, writer, tag)

fun encodeArray_float(array: FloatArray, writer: ReverseProtoWriter, tag: Int) {
  if (array.isNotEmpty()) {
    val byteCountBefore = writer.byteCount
    for (i in (array.size - 1) downTo 0) {
      writer.writeFixed32(array[i].toBits())
    }
    writer.writeVarint32(writer.byteCount - byteCountBefore)
    writer.writeTag(tag, FieldEncoding.LENGTH_DELIMITED)
  }
}

fun encodeArray_double(array: DoubleArray, writer: ReverseProtoWriter, tag: Int) {
  if (array.isNotEmpty()) {
    val byteCountBefore = writer.byteCount
    for (i in (array.size - 1) downTo 0) {
      writer.writeFixed64(array[i].toBits())
    }
    writer.writeVarint32(writer.byteCount - byteCountBefore)
    writer.writeTag(tag, FieldEncoding.LENGTH_DELIMITED)
  }
}

/**
 * Decodes a message from [reader], merging with [existing] if not null.
 * Per the proto specification, when an embedded message field appears multiple times, the values
 * are merged: repeated fields are concatenated, singular fields take the later value.
 */
fun <E> decodeMessageOrMerge(adapter: ProtoAdapter<E>, reader: ProtoReader, existing: E?): E {
  if (existing == null) return adapter.decode(reader)
  if (adapter === ProtoAdapter.FIELD_MASK) {
    @Suppress("UNCHECKED_CAST")
    return (existing as FieldMask).append(ProtoAdapter.FIELD_MASK.decode(reader).paths) as E
  }
  val bytes = reader.readBytes()
  return decodeMerged(adapter, existing, bytes, reader.mergeContext())
}

fun <E> decodeMessageOrMerge(adapter: ProtoAdapter<E>, reader: ProtoReader32, existing: E?): E {
  if (existing == null) return adapter.decode(reader)
  if (adapter === ProtoAdapter.FIELD_MASK) {
    @Suppress("UNCHECKED_CAST")
    return (existing as FieldMask).append(ProtoAdapter.FIELD_MASK.decode(reader).paths) as E
  }
  val bytes = reader.readBytes()
  return decodeMerged(adapter, existing, bytes, reader.mergeContext())
}

/**
 * Decodes an occurrence of a singular message field and returns what to store in the field. This
 * is for generated code use only.
 *
 * Returns the decoded message if [existing] is null. Otherwise it keeps the bytes of this
 * occurrence and returns [existing]. The occurrences are merged once, after the last tag of the
 * enclosing message, by [finishMerge]. Merging each occurrence when it arrives takes time that
 * grows with the square of the number of occurrences.
 */
fun <E> decodeMessageOrDefer(adapter: ProtoAdapter<E>, reader: ProtoReader, tag: Int, existing: E?): E {
  if (reader is ProtoReader32AsProtoReader && reader.delegate !is ByteArrayProtoReader32) {
    return decodeMessageOrMerge(adapter, reader, existing)
  }
  if (existing == null) {
    reader.mergeBudgetOrNull()?.discard(reader.mergeDepth(), tag)
    return adapter.decode(reader)
  }
  if (adapter === ProtoAdapter.FIELD_MASK) return decodeMessageOrMerge(adapter, reader, existing)
  val context = reader.mergeContext()
  context.budget.defer(context, tag, reader.readBytes())
  return existing
}

/** Like the [ProtoReader] overload, for generated code that reads a [ProtoReader32]. */
fun <E> decodeMessageOrDefer(adapter: ProtoAdapter<E>, reader: ProtoReader32, tag: Int, existing: E?): E {
  if (reader !is ByteArrayProtoReader32) return decodeMessageOrMerge(adapter, reader, existing)
  if (existing == null) {
    reader.mergeBudgetOrNull()?.discard(reader.mergeDepth(), tag)
    return adapter.decode(reader)
  }
  if (adapter === ProtoAdapter.FIELD_MASK) return decodeMessageOrMerge(adapter, reader, existing)
  val context = reader.mergeContext()
  context.budget.defer(context, tag, reader.readBytes())
  return existing
}

/**
 * Returns true if the message that [reader] just finished decoding kept occurrences for
 * [finishMerge]. This is for generated code use only.
 */
fun hasMerges(reader: ProtoReader): Boolean = reader.mergeBudgetOrNull()?.hasFrameAbove(reader.mergeDepth()) == true

/** Like the [ProtoReader] overload, for generated code that reads a [ProtoReader32]. */
fun hasMerges(reader: ProtoReader32): Boolean = reader is ByteArrayProtoReader32 &&
  reader.mergeBudgetOrNull()?.hasFrameAbove(reader.mergeDepth()) == true

/**
 * Merges the occurrences that [decodeMessageOrDefer] kept for [tag] into [existing], which is the
 * first occurrence. Returns [existing] if none were kept, and null if [existing] is null. Call this
 * after the last tag of the message, only if [hasMerges], and before [endMerges].
 */
fun <E> finishMerge(reader: ProtoReader, tag: Int, adapter: ProtoAdapter<E>, existing: E?): E? {
  val budget = reader.mergeBudgetOrNull() ?: return existing
  return budget.finish(reader.mergeDepth(), tag, adapter, existing, reader.mergeContext().allowance)
}

/** Like the [ProtoReader] overload, for generated code that reads a [ProtoReader32]. */
fun <E> finishMerge(reader: ProtoReader32, tag: Int, adapter: ProtoAdapter<E>, existing: E?): E? {
  if (reader !is ByteArrayProtoReader32) return existing
  val budget = reader.mergeBudgetOrNull() ?: return existing
  return budget.finish(reader.mergeDepth(), tag, adapter, existing, reader.mergeContext().allowance)
}

/** Forgets the occurrences that [finishMerge] did not use, for example those of a replaced oneof member. */
fun endMerges(reader: ProtoReader) {
  reader.mergeBudgetOrNull()?.end(reader.mergeDepth())
}

/** Like the [ProtoReader] overload, for generated code that reads a [ProtoReader32]. */
fun endMerges(reader: ProtoReader32) {
  if (reader is ByteArrayProtoReader32) reader.mergeBudgetOrNull()?.end(reader.mergeDepth())
}

/** True for keys whose value is a message, so that repeated occurrences of the member merge. */
private val OneOf.Key<*>.mergesRepeatedOccurrences: Boolean
  get() = adapter.fieldEncoding == FieldEncoding.LENGTH_DELIMITED &&
    adapter !== ProtoAdapter.STRING &&
    adapter !== ProtoAdapter.BYTES

/**
 * Decodes an occurrence of the boxed oneof member [key] and returns what to store in the oneof. This
 * is for generated code use only.
 *
 * If [existing] holds the same member and the member is a message, this keeps the bytes of the
 * occurrence for [finishOneOfMerge] and returns [existing]. In every other case the occurrence
 * replaces [existing], so the last member on the wire wins.
 */
@Suppress("UNCHECKED_CAST") // The key and the value come from the same oneof member.
fun <O : OneOf<*, *>> decodeOneOfOrDefer(key: OneOf.Key<*>, reader: ProtoReader, existing: O?): O {
  key as OneOf.Key<Any?>
  if (!key.mergesRepeatedOccurrences) return oneOfOf(key, key.adapter.decode(reader))
  val previous = if (existing != null && existing.key == key) existing.value else null
  val value = decodeMessageOrDefer(key.adapter, reader, key.tag, previous)
  if (previous != null && value === previous) return existing as O
  return oneOfOf(key, value)
}

/** Like the [ProtoReader] overload, for generated code that reads a [ProtoReader32]. */
@Suppress("UNCHECKED_CAST") // The key and the value come from the same oneof member.
fun <O : OneOf<*, *>> decodeOneOfOrDefer(key: OneOf.Key<*>, reader: ProtoReader32, existing: O?): O {
  key as OneOf.Key<Any?>
  if (!key.mergesRepeatedOccurrences) return oneOfOf(key, key.adapter.decode(reader))
  val previous = if (existing != null && existing.key == key) existing.value else null
  val value = decodeMessageOrDefer(key.adapter, reader, key.tag, previous)
  if (previous != null && value === previous) return existing as O
  return oneOfOf(key, value)
}

/**
 * Like [decodeOneOfOrDefer], but merges the occurrence into [existing] right away. Generated code
 * uses this when a message has too many merged fields to defer them.
 */
@Suppress("UNCHECKED_CAST") // The key and the value come from the same oneof member.
fun <O : OneOf<*, *>> decodeOneOfOrMerge(key: OneOf.Key<*>, reader: ProtoReader, existing: O?): O {
  key as OneOf.Key<Any?>
  if (!key.mergesRepeatedOccurrences) return oneOfOf(key, key.adapter.decode(reader))
  val previous = if (existing != null && existing.key == key) existing.value else null
  return oneOfOf(key, decodeMessageOrMerge(key.adapter, reader, previous))
}

/** Like the [ProtoReader] overload, for generated code that reads a [ProtoReader32]. */
@Suppress("UNCHECKED_CAST") // The key and the value come from the same oneof member.
fun <O : OneOf<*, *>> decodeOneOfOrMerge(key: OneOf.Key<*>, reader: ProtoReader32, existing: O?): O {
  key as OneOf.Key<Any?>
  if (!key.mergesRepeatedOccurrences) return oneOfOf(key, key.adapter.decode(reader))
  val previous = if (existing != null && existing.key == key) existing.value else null
  return oneOfOf(key, decodeMessageOrMerge(key.adapter, reader, previous))
}

/**
 * Merges the occurrences that [decodeOneOfOrDefer] kept for the member that [existing] holds. Call
 * this after the last tag of the message, only if [hasMerges], and before [endMerges].
 */
@Suppress("UNCHECKED_CAST") // The key and the value come from the same oneof member.
fun <O : OneOf<*, *>> finishOneOfMerge(reader: ProtoReader, existing: O?): O? {
  if (existing == null) return null
  val key = existing.key as OneOf.Key<Any?>
  if (!key.mergesRepeatedOccurrences) return existing
  val value = existing.value
  val merged = finishMerge(reader, key.tag, key.adapter, value)
  if (merged === value) return existing
  return oneOfOf(key, merged)
}

/** Like the [ProtoReader] overload, for generated code that reads a [ProtoReader32]. */
@Suppress("UNCHECKED_CAST") // The key and the value come from the same oneof member.
fun <O : OneOf<*, *>> finishOneOfMerge(reader: ProtoReader32, existing: O?): O? {
  if (existing == null) return null
  val key = existing.key as OneOf.Key<Any?>
  if (!key.mergesRepeatedOccurrences) return existing
  val value = existing.value
  val merged = finishMerge(reader, key.tag, key.adapter, value)
  if (merged === value) return existing
  return oneOfOf(key, merged)
}

@Suppress("UNCHECKED_CAST") // The key and the value come from the same oneof member.
private fun <O : OneOf<*, *>> oneOfOf(key: OneOf.Key<Any?>, value: Any?): O = OneOf(key, value) as O

/**
 * Encodes [existing], appends [bytes], and decodes the result. The new reader continues the
 * recursion depth of the caller, and the work counts against the budget of the outermost reader.
 */
private fun <E> decodeMerged(
  adapter: ProtoAdapter<E>,
  existing: E,
  bytes: ByteString,
  context: MergeContext,
): E {
  val buffer = Buffer()
  adapter.encode(buffer, existing)
  context.budget.charge(buffer.size + bytes.size, context.allowance)
  buffer.write(bytes)
  return adapter.decode(ProtoReader(buffer, context))
}

/** Prepares generated primitive-array decoding and skips empty packed records. */
fun beforePossiblyPackedScalar(reader: ProtoReader): Boolean = reader.beforePossiblyPackedScalar()

/** Prepares generated primitive-array decoding and skips empty packed records. */
fun beforePossiblyPackedScalar(reader: ProtoReader32): Boolean = reader.beforePossiblyPackedScalar()

fun decodePrimitive_double(reader: ProtoReader32): Double = Double.fromBits(reader.readFixed64())
fun decodePrimitive_double(reader: ProtoReader): Double = Double.fromBits(reader.readFixed64())
fun decodePrimitive_fixed32(reader: ProtoReader32): Int = reader.readFixed32()
fun decodePrimitive_fixed32(reader: ProtoReader): Int = reader.readFixed32()
fun decodePrimitive_fixed64(reader: ProtoReader32): Long = reader.readFixed64()
fun decodePrimitive_fixed64(reader: ProtoReader): Long = reader.readFixed64()
fun decodePrimitive_float(reader: ProtoReader32): Float = Float.fromBits(reader.readFixed32())
fun decodePrimitive_float(reader: ProtoReader): Float = Float.fromBits(reader.readFixed32())
fun decodePrimitive_int32(reader: ProtoReader32): Int = reader.readVarint32()
fun decodePrimitive_int32(reader: ProtoReader): Int = reader.readVarint32()
fun decodePrimitive_int64(reader: ProtoReader32): Long = reader.readVarint64()
fun decodePrimitive_int64(reader: ProtoReader): Long = reader.readVarint64()
fun decodePrimitive_sfixed32(reader: ProtoReader32): Int = reader.readFixed32()
fun decodePrimitive_sfixed32(reader: ProtoReader): Int = reader.readFixed32()
fun decodePrimitive_sfixed64(reader: ProtoReader32): Long = reader.readFixed64()
fun decodePrimitive_sfixed64(reader: ProtoReader): Long = reader.readFixed64()
fun decodePrimitive_sint32(reader: ProtoReader32): Int = ProtoWriter.decodeZigZag32(reader.readVarint32())
fun decodePrimitive_sint32(reader: ProtoReader): Int = ProtoWriter.decodeZigZag32(reader.readVarint32())
fun decodePrimitive_sint64(reader: ProtoReader32): Long = ProtoWriter.decodeZigZag64(reader.readVarint64())
fun decodePrimitive_sint64(reader: ProtoReader): Long = ProtoWriter.decodeZigZag64(reader.readVarint64())
fun decodePrimitive_uint32(reader: ProtoReader32): Int = reader.readVarint32()
fun decodePrimitive_uint32(reader: ProtoReader): Int = reader.readVarint32()
fun decodePrimitive_uint64(reader: ProtoReader32): Long = reader.readVarint64()
fun decodePrimitive_uint64(reader: ProtoReader): Long = reader.readVarint64()

internal fun Instant.commonEquals(other: Any?): Boolean {
  if (this === other) return true
  if (other == null || other !is Instant) return false

  if (getEpochSecond() != other.getEpochSecond()) return false
  if (getNano() != other.getNano()) return false

  return true
}

internal fun Instant.commonHashCode(): Int {
  var result = getEpochSecond().hashCode()
  result = 31 * result + getNano().hashCode()
  return result
}

internal fun Duration.commonEquals(other: Any?): Boolean {
  if (this === other) return true
  if (other == null || other !is Duration) return false

  if (getSeconds() != other.getSeconds()) return false
  if (getNano() != other.getNano()) return false

  return true
}

internal fun Duration.commonHashCode(): Int {
  var result = getSeconds().hashCode()
  result = 31 * result + getNano().hashCode()
  return result
}
