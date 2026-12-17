/*
 * Copyright (C) 2020 Square, Inc.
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
package com.squareup.wire

import com.squareup.moshi.JsonAdapter
import com.squareup.moshi.JsonDataException
import com.squareup.moshi.JsonReader
import com.squareup.moshi.JsonWriter
import com.squareup.moshi.Moshi
import com.squareup.wire.internal.JsonFormatter
import com.squareup.wire.internal.JsonIntegration
import java.lang.reflect.Type

internal object MoshiJsonIntegration : JsonIntegration<Moshi, JsonAdapter<Any?>>() {
  override fun frameworkAdapter(
    framework: Moshi,
    type: Type,
  ): JsonAdapter<Any?> = framework.adapter<Any?>(type).nullSafe()

  override fun listAdapter(
    elementAdapter: JsonAdapter<Any?>,
    skipNull: Boolean,
  ): JsonAdapter<Any?> {
    @Suppress("UNCHECKED_CAST")
    return ListJsonAdapter(elementAdapter, skipNull).nullSafe() as JsonAdapter<Any?>
  }

  override fun mapAdapter(
    framework: Moshi,
    keyFormatter: JsonFormatter<*>,
    valueAdapter: JsonAdapter<Any?>,
    skipNull: Boolean,
    allowNullValues: Boolean,
  ): JsonAdapter<Any?> {
    @Suppress("UNCHECKED_CAST")
    val adapter = MapJsonAdapter(
      keyFormatter = keyFormatter,
      keyTypeName = mapKeyTypeName(keyFormatter),
      valueAdapter = valueAdapter,
      skipNull = skipNull,
      allowNullValues = allowNullValues,
    )
    return (if (allowNullValues) adapter.serializeNulls() else adapter).nullSafe() as JsonAdapter<Any?>
  }

  override fun structAdapter(framework: Moshi): JsonAdapter<Any?> = framework.adapter<Any?>(Object::class.java).serializeNulls().nullSafe()

  override fun formatterAdapter(jsonStringAdapter: JsonFormatter<*>): JsonAdapter<Any?> {
    @Suppress("UNCHECKED_CAST")
    return FormatterJsonAdapter(jsonStringAdapter).nullSafe() as JsonAdapter<Any?>
  }

  private class FormatterJsonAdapter<T : Any>(
    private val formatter: JsonFormatter<T>,
  ) : JsonAdapter<T>() {
    override fun toJson(
      writer: JsonWriter,
      value: T?,
    ) {
      val stringOrNumber = formatter.toStringOrNumber(value!!)
      if (stringOrNumber is Number) {
        writer.value(stringOrNumber)
      } else {
        writer.value(stringOrNumber as String)
      }
    }

    override fun fromJson(reader: JsonReader): T? {
      val string = reader.nextString()
      try {
        return formatter.fromString(string)
      } catch (_: RuntimeException) {
        throw JsonDataException("decode failed: $string at path ${reader.path}")
      }
    }
  }

  /** Adapt a list of values by delegating to an adapter for a single value. */
  private class ListJsonAdapter<T>(
    private val single: JsonAdapter<T>,
    private val skipNull: Boolean,
  ) : JsonAdapter<List<T?>>() {
    override fun fromJson(reader: JsonReader): List<T?> {
      val result = mutableListOf<T?>()
      reader.beginArray()
      while (reader.hasNext()) {
        val fromJson = single.fromJson(reader)
        if (fromJson == null && skipNull) continue
        result.add(fromJson)
      }
      reader.endArray()
      return result
    }

    override fun toJson(
      writer: JsonWriter,
      value: List<T?>?,
    ) {
      writer.beginArray()
      for (v in value!!) {
        single.toJson(writer, v)
      }
      writer.endArray()
    }
  }

  /** Adapt a list of values by delegating to an adapter for a single value. */
  private class MapJsonAdapter<K : Any, V>(
    private val keyFormatter: JsonFormatter<K>,
    private val keyTypeName: String,
    private val valueAdapter: JsonAdapter<V>,
    private val skipNull: Boolean,
    private val allowNullValues: Boolean,
  ) : JsonAdapter<Map<K, V?>>() {
    override fun fromJson(reader: JsonReader): Map<K, V?> {
      val result = mutableMapOf<K, V?>()
      reader.beginObject()
      while (reader.hasNext()) {
        val name = reader.nextName()
        val key = try {
          keyFormatter.fromString(name) as K
        } catch (_: RuntimeException) {
          throw JsonDataException("expected a map key that is $keyTypeName")
        }
        val isJsonNull = reader.peek() == JsonReader.Token.NULL
        val value = valueAdapter.fromJson(reader)
        if (value == null && !allowNullValues) {
          if (skipNull && !isJsonNull) continue
          throw JsonDataException("expected a map value that is not null")
        }
        result[key] = value
      }
      reader.endObject()
      return result
    }

    override fun toJson(writer: JsonWriter, value: Map<K, V?>?) {
      writer.beginObject()
      for ((k, v) in value!!) {
        writer.name(keyFormatter.toStringOrNumber(k).toString())
        valueAdapter.toJson(writer, v)
      }
      writer.endObject()
    }
  }
}
