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

package com.davils.kapi.codegen.core.operation

import com.davils.kapi.codegen.core.Keywords
import com.davils.kapi.codegen.core.naming.Identifiers
import com.davils.kapi.codegen.core.naming.NameClaim
import com.davils.kapi.codegen.core.naming.NameTable
import com.davils.kapi.codegen.core.pipeline.Findings
import com.davils.kapi.codegen.core.pipeline.shown
import com.davils.kapi.codegen.core.pipeline.valueOrNull
import com.davils.kapi.spec.openapi.model.path.Operation
import com.davils.kapi.spec.openapi.model.path.PathItem

internal class GroupNames(findings: Findings, private val prefix: String) {
    private val table: NameTable = NameTable(findings, Keywords.GROUP)

    private val known: MutableSet<String> = mutableSetOf()

    fun of(item: PathItem, operation: Operation, fallback: String): String {
        val declared = listOf(operation, item).firstNotNullOfOrNull { element ->
            element.extensions.text(Keywords.GROUP).valueOrNull()
        }
        val group = declared ?: fallback
        val name = prefix + Identifiers.type(group)
        val claim = NameClaim(name = name, origin = "The group ${shown(group)}", location = operation.location)
        if (known.add(name)) table.claim(claim)
        return name
    }
}
