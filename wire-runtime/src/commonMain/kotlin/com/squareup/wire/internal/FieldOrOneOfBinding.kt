/*
 * Copyright (C) 2021 Square, Inc.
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
package com.squareup.wire.internal

import com.squareup.wire.ProtoAdapter
import com.squareup.wire.Syntax
import com.squareup.wire.WireField
import kotlin.concurrent.Volatile

abstract class FieldOrOneOfBinding<M, B> {
  abstract val tag: Int

  abstract val label: WireField.Label

  abstract val redacted: Boolean

  abstract val isMap: Boolean

  abstract val isMessage: Boolean

  /**
   * The name of the field in generated code. If the declared name is a keyword like `fun`, this
   * will be a transformed name like `fun_`.
   */
  abstract val name: String

  /**
   * The name of the field as declared in the `.proto` file.
   */
  abstract val declaredName: String

  /**
   * The JSON name as determined at code-generation name. This is usually camelCase even if the
   * field is declared in snake_case.
   */
  abstract val wireFieldJsonName: String

  abstract val keyAdapter: ProtoAdapter<*>

  abstract val singleAdapter: ProtoAdapter<*>

  /**
   * If true, Wire will always write identity values.
   */
  abstract val writeIdentityValues: Boolean

  // A runtime adapter has one binding for each field, so these values do not use `lazy`: each
  // `lazy` delegate adds two objects to every binding. A plain field holds each value after the
  // first read. A failed read throws and stores nothing, so the next read tries again. Two threads
  // may both compute a value. They get equivalent values, and one of them stays in the field.
  @Volatile private var primitiveArrayElementAdapterOrUnset: Any? = Unset

  @Volatile private var adapterOrNull: ProtoAdapter<Any>? = null

  /** 0 if not computed yet, 1 if false, 2 if true. */
  @Volatile private var omitIdentityFromProtoState: Int = 0

  /**
   * The adapter for one element if this field uses a primitive array, like `IntArray`. This is null
   * for every other field.
   */
  internal val primitiveArrayElementAdapter: ProtoAdapter<*>?
    get() {
      val cached = primitiveArrayElementAdapterOrUnset
      if (cached !== Unset) return cached as ProtoAdapter<*>?
      return singleAdapter.primitiveArrayElementAdapter()
        .also { primitiveArrayElementAdapterOrUnset = it }
    }

  @Suppress("UNCHECKED_CAST")
  val adapter: ProtoAdapter<Any>
    get() {
      adapterOrNull?.let { return it }
      // Delegate adapters are created lazily; otherwise we could stack overflow!
      val result = if (isMap) {
        ProtoAdapter.newMapAdapter(
          keyAdapter as ProtoAdapter<Any>,
          singleAdapter as ProtoAdapter<Any>,
        ) as ProtoAdapter<Any>
      } else if (primitiveArrayElementAdapter != null) {
        // Adapters for primitive arrays are already packed.
        singleAdapter as ProtoAdapter<Any>
      } else {
        singleAdapter.withLabel(label) as ProtoAdapter<Any>
      }
      adapterOrNull = result
      return result
    }

  /** Adds [value] to the builder. The value is null for `google.protobuf.NullValue` and `Value`. */
  abstract fun value(builder: B, value: Any?)

  abstract fun set(builder: B, value: Any?)

  /**
   * Assigns [value], read from JSON, to the builder.
   *
   * Binary decoding keeps the last member that the input sets in a oneof, so [set] does too. JSON
   * decoding instead fails with an [IllegalArgumentException] when the input sets two members of
   * one oneof. This holds for generated Java, for generated Kotlin with flat members, and for
   * boxed and sealed oneofs. Protobuf-java does the same. The JSON adapters skip null values, so
   * a null member next to a value does not conflict.
   */
  open fun setFromJson(builder: B, value: Any?) = set(builder, value)

  abstract operator fun get(message: M): Any?

  abstract fun getFromBuilder(builder: B): Any?

  /**
   * Returns true if the protobuf encoding omits [value].
   * Generated adapters omit the same values.
   */
  fun omitFromProto(value: Any?): Boolean {
    if (value == null) return true
    return omitIdentityFromProto && isIdentity(value)
  }

  /** Returns true if [value] is the identity value of this field's adapter. */
  protected open fun isIdentity(value: Any): Boolean = value == adapter.identity

  /** A present message is always written, even a wrapper that holds an identity value. */
  private val omitIdentityFromProto: Boolean
    get() {
      val state = omitIdentityFromProtoState
      if (state != 0) return state == 2
      val result = label == WireField.Label.OMIT_IDENTITY && !writeIdentityValues && !isMessage
      omitIdentityFromProtoState = if (result) 2 else 1
      return result
    }

  fun omitFromJson(syntax: Syntax, value: Any?): Boolean {
    if (value == null) return true
    return omitIdentity(syntax) && (value == adapter.identity || value.isEmptyPrimitiveArray())
  }

  private fun omitIdentity(syntax: Syntax): Boolean {
    if (writeIdentityValues) return false
    if (label == WireField.Label.OMIT_IDENTITY) return true
    if (label.isRepeated && syntax == Syntax.PROTO_3) return true
    if (isMap && syntax == Syntax.PROTO_3) return true
    return false
  }
}

/** Marks a cached value that is not computed yet, when null is a valid value. */
private object Unset
