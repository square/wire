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
import Foundation
import Wire
import XCTest
import module_one
import module_three

/// module_one and module_three both declare a top-level `DateTime`.
final class ModuleTypeNameTests : XCTestCase {
    /// This test compiles only if the field has module_one's type.
    func testUpstreamTypeKeepsItsModuleInAFileWithoutTheLocalType() {
        let value: module_one.DateTime? = ModuleOneDateTimeHolder().value
        XCTAssertNil(value)
    }

    func testBothTypesInOneFile() {
        let holder = DateTimeHolder {
            $0.local = module_three.DateTime()
            $0.upstream = module_one.DateTime()
        }
        XCTAssertNotNil(holder.local)
        XCTAssertNotNil(holder.upstream)
    }
}
