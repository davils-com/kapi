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

package com.davils.kapi.spec.asyncapi.compatibility

import com.davils.kapi.spec.asyncapi.Document
import com.davils.kapi.spec.asyncapi.TraitMerge
import com.davils.kapi.spec.asyncapi.model.message.Message
import com.davils.kapi.spec.asyncapi.model.operation.Operation
import com.davils.kapi.spec.asyncapi.model.schema.Schema
import com.davils.kapi.spec.core.compatibility.ChangeLog
import com.davils.kapi.spec.core.compatibility.Direction
import com.davils.kapi.spec.core.compatibility.Impact
import com.davils.kapi.spec.core.compatibility.SchemaComparison
import com.davils.kapi.spec.core.model.Element
import com.davils.kapi.spec.core.model.Referable
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.text.SafeText

private const val STEPS_PER_TRAIT_FIELD: Long = 4L

internal val clientBreaking: Pair<Impact, Impact> = Impact.Breaking to Impact.NonBreaking

internal val providerBreaking: Pair<Impact, Impact> = Impact.NonBreaking to Impact.Breaking

internal val bothBreaking: Pair<Impact, Impact> = Impact.Breaking to Impact.Breaking

internal val neitherBreaking: Pair<Impact, Impact> = Impact.NonBreaking to Impact.NonBreaking

internal fun shown(text: String): String = SafeText.quoted(text)

internal class Context(baseline: Document, candidate: Document, val log: ChangeLog) {
    val baseline: Side = Side(document = baseline, log = log)

    val candidate: Side = Side(document = candidate, log = log)

    private val schemas: SchemaComparison = SchemaComparison(log)

    fun report(rule: String, impacts: Pair<Impact, Impact>, message: String, before: Element?, after: Element?) {
        log.spend(1L)
        log.report(
            rule = rule,
            impacts = impacts,
            message = message,
            baseline = before?.location,
            candidate = after?.location,
        )
    }

    fun schemas(before: Referable<Schema>?, after: Referable<Schema>?, direction: Direction) {
        val old = before?.let { referable -> baseline.resolve<Schema>(referable) }
        val new = after?.let { referable -> candidate.resolve<Schema>(referable) }
        val isUnresolved = (before != null && old == null) || (after != null && new == null)
        val isNothing = old == null && new == null
        if (isUnresolved || isNothing) return
        log.spend(1L)
        schemas.compare(baseline = baseline.viewOf(old), candidate = candidate.viewOf(new), direction = direction)
    }

    fun resolved(before: Referable<Element>?, after: Referable<Element>?): Both<Element?> = Both(
        before = before?.let { referable -> baseline.resolve<Element>(referable) },
        after = after?.let { referable -> candidate.resolve<Element>(referable) },
    )

    fun effective(side: Side, operation: Operation): Operation {
        operation.traits.forEach { trait -> side.resolve(trait) }
        return mergeOf(side).operation(operation)
    }

    fun effective(side: Side, message: Message): Message {
        message.traits.forEach { trait -> side.resolve(trait) }
        return mergeOf(side).message(message)
    }

    private fun mergeOf(side: Side): TraitMerge =
        TraitMerge(side.document) { count -> log.spend(STEPS_PER_TRAIT_FIELD * count) }
}
