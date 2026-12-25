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

package com.davils.kapi.codegen.core.operation.plan

import com.davils.kapi.codegen.core.MediaTypes
import com.davils.kapi.codegen.core.model.plan.TypeUse

internal data class ResponsePlan(
    val name: String,
    val status: Int?,
    val range: Int?,
    val body: TypeUse?,
    val accept: List<String>,
    val headers: List<HeaderPlan> = emptyList(),
    val stream: StreamPlan? = null,
    val mediaTypes: List<String> = accept,
    val written: String? = accept.firstOrNull(),
    val texts: List<HeaderPlan> = emptyList(),
) {
    val served: List<HeaderPlan> get() = headers + texts

    val isRanged: Boolean
        get() = stream?.kind != StreamKind.Events && written?.let(MediaTypes::isRange) == true
}
