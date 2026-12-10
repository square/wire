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

import assertk.assertThat
import assertk.assertions.isEqualTo
import assertk.assertions.isNull
import com.squareup.wire.protos.kotlin.oneofunknownenum.ThingV1
import com.squareup.wire.protos.kotlin.oneofunknownenum.ThingV1BuildersOnly
import com.squareup.wire.protos.kotlin.oneofunknownenum.ThingV2
import okio.ByteString
import org.junit.Test

class BoxedOneOfUnknownEnumTest {
  @Test
  fun unknownEnumInBoxedOneOfIsAnUnknownField() {
    val bytes = ThingV2(
      name = "disk",
      thing_unit = OneOf(ThingV2.THING_UNIT_UNIT, ThingV2.Unit.UNIT_MEGABYTES),
    ).encodeByteString()

    val decoded = ThingV1.ADAPTER.decode(bytes)

    assertThat(decoded.name).isEqualTo("disk")
    assertThat(decoded.thing_unit).isNull()
    assertThat(decoded.unknownFields).isEqualTo(unitMegabytesField())
  }

  @Test
  fun unknownEnumInBoxedOneOfSurvivesARoundTrip() {
    val v2 = ThingV2(thing_unit = OneOf(ThingV2.THING_UNIT_UNIT, ThingV2.Unit.UNIT_MEGABYTES))

    val v1 = ThingV1.ADAPTER.decode(v2.encodeByteString())

    assertThat(ThingV2.ADAPTER.decode(v1.encodeByteString())).isEqualTo(v2)
  }

  @Test
  fun unknownEnumInBoxedOneOfMatchesAnUnknownEnumOutsideTheOneOf() {
    val inside = ThingV1.ADAPTER.decode(
      ThingV2(thing_unit = OneOf(ThingV2.THING_UNIT_UNIT, ThingV2.Unit.UNIT_MEGABYTES)).encodeByteString(),
    )
    val outside = ThingV1.ADAPTER.decode(
      ThingV2(outside_oneof = ThingV2.Unit.UNIT_MEGABYTES).encodeByteString(),
    )

    assertThat(outside.outside_oneof).isNull()
    assertThat(inside.unknownFields.size).isEqualTo(outside.unknownFields.size)
  }

  @Test
  fun knownEnumInBoxedOneOfDecodes() {
    val bytes = ThingV2(
      thing_unit = OneOf(ThingV2.THING_UNIT_UNIT, ThingV2.Unit.UNIT_KILOBYTES),
    ).encodeByteString()

    val decoded = ThingV1.ADAPTER.decode(bytes)

    assertThat(decoded.thing_unit).isEqualTo(OneOf(ThingV1.THING_UNIT_UNIT, ThingV1.Unit.UNIT_KILOBYTES))
    assertThat(decoded.unknownFields).isEqualTo(ByteString.EMPTY)
  }

  @Test
  fun unknownEnumInBoxedOneOfIsAnUnknownFieldWithBuildersOnly() {
    val bytes = ThingV2(
      name = "disk",
      thing_unit = OneOf(ThingV2.THING_UNIT_UNIT, ThingV2.Unit.UNIT_MEGABYTES),
    ).encodeByteString()

    val decoded = ThingV1BuildersOnly.ADAPTER.decode(bytes)

    assertThat(decoded.name).isEqualTo("disk")
    assertThat(decoded.thing_unit).isNull()
    assertThat(decoded.unknownFields).isEqualTo(unitMegabytesField())
  }

  /** Field 3 with the value of `UNIT_MEGABYTES`, as a varint. */
  private fun unitMegabytesField(): ByteString = ThingV2(thing_unit = OneOf(ThingV2.THING_UNIT_UNIT, ThingV2.Unit.UNIT_MEGABYTES)).encodeByteString()
}
