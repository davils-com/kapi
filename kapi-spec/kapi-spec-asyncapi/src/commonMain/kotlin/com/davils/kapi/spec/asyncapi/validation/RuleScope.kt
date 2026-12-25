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

import com.davils.kapi.spec.asyncapi.Document
import com.davils.kapi.spec.asyncapi.diagnostic.Findings
import com.davils.kapi.spec.asyncapi.model.channel.Channel
import com.davils.kapi.spec.core.collection.KeyedMap
import com.davils.kapi.spec.core.collection.associateByKeyed
import com.davils.kapi.spec.core.diagnostic.DocumentUri
import com.davils.kapi.spec.core.diagnostic.Location
import com.davils.kapi.spec.core.load.LoadedDocument
import com.davils.kapi.spec.core.model.Element
import com.davils.kapi.spec.core.model.ElementIndex
import com.davils.kapi.spec.core.model.Referable
import com.davils.kapi.spec.core.model.Reference
import com.davils.kapi.spec.core.model.Target
import com.davils.kapi.spec.core.policy.ReadLimits
import com.davils.kapi.spec.core.policy.WorkBudget
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.validation.violation.ViolationCode

internal class RuleScope(
    val document: Document,
    private val findings: Findings,
    documents: List<LoadedDocument>,
    val limits: ReadLimits = ReadLimits.Default,
    val budget: WorkBudget = WorkBudget(limits),
) {
    private val loaded: Map<DocumentUri, LoadedDocument> = documents.associateByKeyed(LoadedDocument::uri)

    private val declared: KeyedMap<Target, ChannelMessages> = KeyedMap()

    val root: DocumentUri = documents.first().uri

    val elements: List<Element> by lazy { ElementIndex(budget).distinct(document) }

    inline fun <reified T : Element> all(): List<T> = elements.filterIsInstance<T>()

    inline fun <reified T : Element> resolve(referable: Referable<T>?): T? = when (referable) {
        is Referable.Inline -> referable.value
        is Referable.Referenced -> document.targets[referable.reference.target] as? T
        null -> null
    }

    fun messagesOf(reference: Reference, channel: Channel): ChannelMessages =
        declared[reference.target] ?: ChannelMessages(this, reference.target, channel).also { messages ->
            declared[reference.target] = messages
        }

    fun report(code: ViolationCode, message: String, element: Element) {
        report(code, message, element.location)
    }

    fun report(code: ViolationCode, message: String, referable: Referable<*>) {
        val location = when (referable) {
            is Referable.Inline -> referable.value.location
            is Referable.Referenced -> referable.reference.location
        }
        report(code, message, location)
    }

    fun report(code: ViolationCode, message: String, location: Location?) {
        budget.spendText(message.length)
        val snippet = location?.let { place -> loaded[place.document]?.snippet(place) }
        findings.report(code = code, message = message, location = location, snippet = snippet)
    }
}
