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

package com.davils.kapi.runtime.testing.internal

import com.davils.kapi.runtime.core.path.PathSegment
import com.davils.kapi.runtime.core.path.PathSegments
import com.davils.kapi.runtime.core.path.PathTemplate
import com.davils.kore.core.annotation.DavilsInternal

internal object PathTemplates {
    fun match(template: String, path: String): PathMatch? {
        val parsed = PathTemplate.parseOrNull(template) ?: return null
        val raw = parsed.match(path)
        return raw?.let { values ->
            PathMatch(
                template = template,
                parameters = values.map { [name, value] -> name to (PathSegments.decodeOrNull(value) ?: value) },
                raw = values,
                closeness = parsed.segments.map(PathSegment::closeness),
            )
        }
    }

    fun isTemplate(template: String): Boolean = PathTemplate.parseOrNull(template) != null
}
