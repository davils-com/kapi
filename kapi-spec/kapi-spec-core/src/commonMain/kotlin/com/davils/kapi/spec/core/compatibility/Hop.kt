/*
 * Copyright 2026 Davils
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

@file:OptIn(DavilsInternal::class)

package com.davils.kapi.spec.core.compatibility

import com.davils.kapi.spec.core.policy.ReadLimits
import com.davils.kore.core.annotation.DavilsInternal

internal class Hop(val view: SchemaView, val references: Int, val members: Int) {
    fun isWithin(limits: ReadLimits): Boolean =
        references <= limits.maximumReferenceHops && members <= limits.maximumDepth

    fun next(): Hop? {
        val target = view.target?.let { found -> Hop(view = found, references = references + 1, members = members) }
        val member = Constraints.onlyMember(view)
        return target ?: member?.let { found -> Hop(view = found, references = references, members = members + 1) }
    }
}
