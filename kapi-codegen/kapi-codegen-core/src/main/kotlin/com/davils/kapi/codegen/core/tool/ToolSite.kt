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

package com.davils.kapi.codegen.core.tool

import com.davils.kapi.spec.openapi.model.path.Operation
import com.davils.kapi.spec.openapi.model.path.PathItem

private val reading: Set<String> = setOf("GET", "HEAD", "OPTIONS", "TRACE", "QUERY")

internal data class ToolSite(
    val name: String,
    val method: String,
    val path: String,
    val item: PathItem,
    val operation: Operation,
    val mark: ToolMark?,
) {
    val isReading: Boolean get() = method in reading
}
