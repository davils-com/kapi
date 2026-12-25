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

package com.davils.kapi.spec.openapi.validation

import com.davils.kaml.document.pointer.at
import com.davils.kapi.spec.core.collection.associateByKeyed
import com.davils.kapi.spec.core.diagnostic.DocumentUri
import com.davils.kapi.spec.core.diagnostic.Location
import com.davils.kapi.spec.core.load.LoadedDocument
import com.davils.kapi.spec.core.model.Element
import com.davils.kapi.spec.core.model.ElementIndex
import com.davils.kapi.spec.core.model.Referable
import com.davils.kapi.spec.core.model.UriResolution
import com.davils.kapi.spec.core.policy.ReadLimits
import com.davils.kapi.spec.core.policy.WorkBudget
import com.davils.kapi.spec.openapi.Document
import com.davils.kapi.spec.openapi.PathItems
import com.davils.kapi.spec.openapi.VersionFamily
import com.davils.kapi.spec.openapi.diagnostic.Findings
import com.davils.kapi.spec.openapi.model.parameter.Parameter
import com.davils.kapi.spec.openapi.model.path.PathItem
import com.davils.kapi.spec.openapi.resolve
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.validation.violation.ViolationCode

internal class RuleScope(
    val document: Document,
    val limits: ReadLimits,
    private val findings: Findings,
    documents: List<LoadedDocument>,
    val budget: WorkBudget,
    private val baseOf: (DocumentUri) -> DocumentUri,
) {
    private val loaded: Map<DocumentUri, LoadedDocument> = documents.associateByKeyed(LoadedDocument::uri)

    val family: VersionFamily get() = document.version.family

    val elements: List<Element> by lazy { ElementIndex(budget).distinct(document) }

    fun isDeadWithin(document: DocumentUri, text: String): Boolean {
        budget.spendText(text.length)
        val reference = UriResolution.parse(text)
        val target = reference?.let { parsed -> UriResolution.target(baseOf(document), parsed) }
        val own = loaded[document]?.takeIf { target?.document == baseOf(document) }
        return own != null && target?.let { found -> own.root.at(found.pointer) } == null
    }

    inline fun <reified T : Element> all(): List<T> = elements.filterIsInstance<T>()

    fun resolve(item: PathItem): PathItem {
        val chain = chainOf(item)
        budget.spend(PathItems.stepsOf(document, chain))
        return PathItems.effective(document, chain)
    }

    fun parametersOf(parameters: List<Referable<Parameter>>): List<Parameter> {
        val found = parameters.mapNotNull { parameter -> document.resolve(parameter) }
        found.forEach { parameter -> budget.spendText(parameter.name.length) }
        return found
    }

    fun chainOf(item: PathItem): List<PathItem> {
        val chain = PathItems.chain(document, item)
        budget.spend(chain.size.toLong())
        return chain
    }

    fun report(code: ViolationCode, message: String, element: Element) {
        reportAt(code, message, element.location)
    }

    fun reportAt(code: ViolationCode, message: String, location: Location?) {
        budget.spendText(message.length)
        val snippet = location?.let { place -> loaded[place.document]?.snippet(place) }
        findings.report(code = code, message = message, location = location, snippet = snippet)
    }
}
