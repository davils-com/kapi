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

package com.davils.kapi.codegen.core.emit.server

import com.davils.kapi.codegen.core.operation.plan.BodyPlan
import com.squareup.kotlinpoet.CodeBlock

internal object NamedMedia {
    fun of(body: BodyPlan, reading: InputCode.Reading): InputCode.Reading {
        if (body.range == null) return reading
        val name = BodyPlan.MEDIA_TYPE
        val code = CodeBlock.builder()
        code.add(reading.code)
        code.add("val %N = request.contentType\n", name)
        val checks = listOf(CodeBlock.of("%N == null", name)).filter { !body.type.isNullable }
        return InputCode.Reading(
            code = code.build(),
            checks = reading.checks + checks,
            arguments = reading.arguments + listOf(name to CodeBlock.of("%N", name)),
        )
    }
}
