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

@file:OptIn(DavilsInternal::class)

package com.davils.kapi.spec.asyncapi.validation

import com.davils.kapi.spec.asyncapi.DiagnosticCodes
import com.davils.kapi.spec.asyncapi.TraitMerge
import com.davils.kapi.spec.asyncapi.model.message.Message
import com.davils.kapi.spec.asyncapi.model.operation.Operation
import com.davils.kore.core.annotation.DavilsInternal

internal object TraitRules {
    fun check(scope: RuleScope) {
        val maximum = scope.limits.maximumNodes
        var copied = 0L
        val merge = TraitMerge(scope.document) { count -> copied += count }
        val operations = scope.all<Operation>().filter { operation -> operation.traits.isNotEmpty() }
        val messages = scope.all<Message>().filter { message -> message.traits.isNotEmpty() }
        val isWithin = operations.all { operation ->
            merge.operation(operation)
            copied <= maximum
        }
        val isDone = messages.all { message ->
            if (isWithin) merge.message(message)
            copied <= maximum
        }
        if (isWithin && isDone) return
        val message = "Applying the traits copies more fields than the $maximum nodes a document may have"
        scope.report(DiagnosticCodes.TRAIT_TOO_LARGE, message, scope.document)
    }
}
