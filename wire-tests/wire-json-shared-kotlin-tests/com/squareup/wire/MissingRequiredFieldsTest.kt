/*
 * Copyright (C) 2026 Square, Inc.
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

import assertk.assertFailure
import assertk.assertions.isInstanceOf
import assertk.assertions.messageContains
import com.google.gson.GsonBuilder
import com.google.gson.JsonSyntaxException
import com.squareup.moshi.Moshi
import com.squareup.wire.proto2.alltypes.AllTypes
import kotlin.test.assertFailsWith
import okio.Buffer
import org.junit.Test

/**
 * Parsing a message without its proto2 `required` fields throws [MissingRequiredFieldsException].
 * This file runs against generated Java code and generated Kotlin code.
 */
class MissingRequiredFieldsTest {
  @Test fun protobuf() {
    assertMissingRequiredFields { AllTypes.ADAPTER.decode(ByteArray(0)) }
    assertMissingRequiredFields { AllTypes.ADAPTER.decode(Buffer()) }
  }

  @Test fun moshi() {
    val moshi = Moshi.Builder().add(WireJsonAdapterFactory()).build()
    assertMissingRequiredFields { moshi.adapter(AllTypes::class.java).fromJson("{}") }
  }

  /** [com.google.gson.Gson.fromJson] wraps every [IllegalStateException] that an adapter throws. */
  @Test fun gson() {
    val gson = GsonBuilder().registerTypeAdapterFactory(WireTypeAdapterFactory()).create()
    val wrapper = assertFailsWith<JsonSyntaxException> { gson.fromJson("{}", AllTypes::class.java) }
    assertMissingRequiredFields { throw wrapper.cause!! }
  }

  private fun assertMissingRequiredFields(parse: () -> Unit) {
    assertFailure(parse)
      .isInstanceOf<MissingRequiredFieldsException>()
      .messageContains("req_int32")
  }
}
