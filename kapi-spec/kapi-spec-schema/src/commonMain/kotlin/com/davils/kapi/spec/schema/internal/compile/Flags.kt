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

package com.davils.kapi.spec.schema.internal.compile

import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

internal object Flags {
    fun of(element: JsonElement?): Boolean? {
        val content = (element as? JsonPrimitive)?.takeIf { !it.isString }?.content
        val isFlag = content == "true" || content == "false"
        return (content == "true").takeIf { isFlag }
    }

    fun isSchema(target: Target): Boolean {
        val hasFlags = target.entry?.run { profile.draft.areBooleanSchemasAllowed } == true
        return target.element is JsonObject || (hasFlags && of(target.element) != null)
    }
}
