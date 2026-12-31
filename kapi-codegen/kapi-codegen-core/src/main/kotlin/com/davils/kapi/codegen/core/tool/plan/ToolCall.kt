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

package com.davils.kapi.codegen.core.tool.plan

import com.davils.kapi.codegen.core.operation.plan.DeliveryPlan
import com.davils.kapi.codegen.core.operation.plan.SecurityPlan
import com.davils.kore.core.concurrency.Criticality

internal data class ToolCall(
    val operation: String,
    val method: String,
    val path: String,
    val accept: List<String>,
    val security: List<List<SecurityPlan>>,
    val delivery: DeliveryPlan,
    val criticality: Criticality?,
)
