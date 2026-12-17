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

package com.davils.kapi.spec.openapi.read.reference

import com.davils.kapi.spec.core.model.Element
import com.davils.kapi.spec.core.model.Referable
import com.davils.kapi.spec.openapi.read.Cursor

internal object Referables {
    inline fun <T : Element> read(cursor: Cursor, kind: ReferenceKind, inline: (Cursor) -> T?): Referable<T>? {
        if (!References.isReference(cursor)) {
            return inline(cursor)?.let { element -> Referable.Inline(element) }
        }
        return References.strict(cursor, kind)?.let { reference -> Referable.Referenced(reference) }
    }
}
