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

package com.davils.kapi.spec.asyncapi.read.reference

import com.davils.kapi.spec.asyncapi.model.schema.SchemaFormat
import com.davils.kapi.spec.asyncapi.read.Cursor
import com.davils.kapi.spec.core.model.Element
import com.davils.kapi.spec.core.model.Referable
import com.davils.kore.core.annotation.DavilsInternal

internal object Referables {
    inline fun <reified T : Element> read(
        cursor: Cursor,
        kind: ReferenceKind,
        format: SchemaFormat,
        inline: (Cursor) -> T?,
    ): Referable<T>? {
        if (!References.isReference(cursor)) {
            val known = cursor.scope.elements.find(cursor.document.uri, cursor.place)
            val element = known?.takeIf(kind.type::isInstance) as? T ?: inline(cursor)
            return element?.let { found -> Referable.Inline(found) }
        }
        return References.strict(cursor, kind, format)?.let { reference -> Referable.Referenced(reference) }
    }
}
