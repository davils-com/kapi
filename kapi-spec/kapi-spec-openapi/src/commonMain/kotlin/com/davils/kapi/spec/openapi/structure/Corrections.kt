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

package com.davils.kapi.spec.openapi.structure

import com.davils.kaml.core.node.YamlEntry
import com.davils.kaml.core.node.YamlNode
import com.davils.kaml.core.node.string
import com.davils.kaml.core.node.withEntries
import com.davils.kaml.core.node.yamlMapping
import com.davils.kaml.core.node.yamlScalar
import com.davils.kapi.spec.openapi.DiagnosticCodes
import com.davils.kapi.spec.openapi.read.shape.Keys
import com.davils.kore.core.validation.violation.ViolationCode

internal object Corrections {
    private val response: YamlNode = yamlMapping(
        listOf(YamlEntry(key = yamlScalar(Keys.DESCRIPTION), value = yamlScalar(""))),
    )

    private val anyResponse: YamlEntry = YamlEntry(key = yamlScalar(Keys.DEFAULT), value = response)

    val byCode: Map<ViolationCode, (YamlNode) -> YamlNode?> = mapOf(
        DiagnosticCodes.FIELD_UNKNOWN to { _ -> null },
        DiagnosticCodes.FIELD_VERSION to { _ -> null },
        DiagnosticCodes.PARAMETER_PATH_OPTIONAL to ::required,
        DiagnosticCodes.OPERATION_RESPONSES_EMPTY to ::answered,
    )

    private fun required(parameter: YamlNode): YamlNode = with(parameter, Keys.REQUIRED) { yamlScalar(true) }

    private fun answered(operation: YamlNode): YamlNode = with(operation, Keys.RESPONSES) { written ->
        when (written) {
            is YamlNode.Mapping -> written.withEntries(written.entries + anyResponse)
            is YamlNode.Scalar, is YamlNode.Sequence -> written
            null -> yamlMapping(listOf(anyResponse))
        }
    }

    private fun with(node: YamlNode, name: String, value: (YamlNode?) -> YamlNode): YamlNode {
        val mapping = node as? YamlNode.Mapping ?: return node
        val [written, others] = mapping.entries.partition { entry -> entry.key.string() == name }
        val entry = YamlEntry(key = yamlScalar(name), value = value(written.firstOrNull()?.value))
        return mapping.withEntries(others + entry)
    }
}
