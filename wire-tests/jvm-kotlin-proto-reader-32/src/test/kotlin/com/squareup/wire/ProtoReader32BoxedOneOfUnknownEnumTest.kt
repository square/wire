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

import com.squareup.wire.protos.kotlin.oneofunknownenum.ThingV1
import com.squareup.wire.protos.kotlin.oneofunknownenum.ThingV2
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ProtoReader32BoxedOneOfUnknownEnumTest {
  @Test
  fun unknownEnumInBoxedOneOfIsAnUnknownField() {
    val bytes = ThingV2(
      name = "disk",
      thing_unit = OneOf(ThingV2.THING_UNIT_UNIT, ThingV2.Unit.UNIT_MEGABYTES),
    ).encodeByteString()

    val decoded = ThingV1.ADAPTER.decode(ProtoReader32(bytes))

    assertEquals("disk", decoded.name)
    assertNull(decoded.thing_unit)
    assertEquals(
      ThingV2(thing_unit = OneOf(ThingV2.THING_UNIT_UNIT, ThingV2.Unit.UNIT_MEGABYTES)).encodeByteString(),
      decoded.unknownFields,
    )
  }
}
