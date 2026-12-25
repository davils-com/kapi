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

package com.davils.kapi.spec.asyncapi.validation

import com.davils.kapi.spec.asyncapi.DiagnosticCodes
import com.davils.kapi.spec.asyncapi.diagnostic.shown
import com.davils.kapi.spec.asyncapi.model.channel.Channel
import com.davils.kapi.spec.asyncapi.model.component.Components
import com.davils.kapi.spec.core.model.Referable
import com.davils.kore.core.validation.violation.ViolationCode

private const val COMPONENT: String = "letters, digits, dots, hyphens and underscores"

private const val IDENTIFIER: String = "letters, digits, hyphens and underscores"

internal object KeyRules {
    fun check(scope: RuleScope) {
        val document = scope.document
        keys(scope = scope, subject = "server", map = document.servers, pattern = Pattern.Identifier)
        keys(scope = scope, subject = "channel", map = document.channels, pattern = Pattern.Free)
        keys(scope = scope, subject = "operation", map = document.operations, pattern = Pattern.Free)
        document.components?.let { components -> components(scope, components) }
        scope.all<Channel>().forEach { channel ->
            keys(scope = scope, subject = "message", map = channel.messages, pattern = Pattern.Free)
            keys(scope = scope, subject = "parameter", map = channel.parameters, pattern = Pattern.Identifier)
        }
    }

    private fun components(scope: RuleScope, components: Components) {
        val maps = listOf(
            components.schemas,
            components.servers,
            components.channels,
            components.operations,
            components.messages,
            components.securitySchemes,
            components.serverVariables,
            components.parameters,
            components.correlationIds,
            components.replies,
            components.replyAddresses,
            components.externalDocs,
            components.tags,
            components.operationTraits,
            components.messageTraits,
            components.serverBindings,
            components.channelBindings,
            components.operationBindings,
            components.messageBindings,
        )
        maps.forEach { map -> keys(scope = scope, subject = "component", map = map, pattern = Pattern.Component) }
    }

    private fun keys(scope: RuleScope, subject: String, map: Map<String, Referable<*>>, pattern: Pattern) {
        val invalid = map.entries.filterNot { [key, _] -> pattern.accepts(key) }
        invalid.forEach { [key, referable] ->
            val message = "The key ${shown(key)} of a $subject ${pattern.demand}"
            scope.report(pattern.code, message, referable)
        }
    }

    private enum class Pattern(val code: ViolationCode, val demand: String, val accepts: (String) -> Boolean) {
        Component(DiagnosticCodes.KEY_INVALID, "may only hold $COMPONENT", Grammars::isComponentKey),

        Identifier(DiagnosticCodes.KEY_INVALID, "may only hold $IDENTIFIER", Grammars::isIdentifier),

        Free(DiagnosticCodes.KEY_NAMING, "should only hold $COMPONENT", Grammars::isComponentKey),
    }
}
