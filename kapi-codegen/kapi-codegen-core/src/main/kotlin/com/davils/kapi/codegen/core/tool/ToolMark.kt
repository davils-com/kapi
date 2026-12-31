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

import com.davils.kapi.codegen.core.tool.plan.ToolHint
import com.davils.kapi.spec.core.value.Value

internal data class ToolMark(
    val isOffered: Boolean,
    val name: String? = null,
    val title: String? = null,
    val description: String? = null,
    val isResource: Boolean = false,
    val uri: String? = null,
    val hints: Map<ToolHint, Boolean> = emptyMap(),
    val isApprovalRequired: Boolean = false,
    val fixed: Map<String, Value> = emptyMap(),
    val hidden: Set<String> = emptySet(),
)
