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

package com.davils.kapi.spec.openapi.upgrade

import com.davils.kapi.spec.openapi.read.shape.FieldKind

internal class SwaggerShape(
    val subject: String,
    private val kinds: Map<String, FieldKind> = emptyMap(),
    private val lists: Set<String> = emptySet(),
    private val foreign: Set<String> = emptySet(),
    val known: Set<String> = emptySet(),
) {
    fun kindOf(key: String): FieldKind? = kinds[key]

    fun isList(key: String): Boolean = key in lists

    fun isUnknown(key: String): Boolean {
        val isMissing = known.isNotEmpty() && key !in known && !key.startsWith(SwaggerKeys.EXTENSION_PREFIX)
        return isMissing || key in foreign
    }
}
