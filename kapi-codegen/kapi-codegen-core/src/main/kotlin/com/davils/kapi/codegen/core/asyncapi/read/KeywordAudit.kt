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

package com.davils.kapi.codegen.core.asyncapi.read

import com.davils.kapi.codegen.core.CodegenCodes
import com.davils.kapi.codegen.core.extension.ExtensionCatalogue
import com.davils.kapi.codegen.core.extension.ExtensionKeyword
import com.davils.kapi.codegen.core.extension.ExtensionSite
import com.davils.kapi.codegen.core.pipeline.Findings
import com.davils.kapi.spec.asyncapi.Document
import com.davils.kapi.spec.asyncapi.effective
import com.davils.kapi.spec.asyncapi.resolve
import com.davils.kapi.spec.core.model.Element
import com.davils.kapi.spec.core.value.ExtensionName
import com.davils.kapi.spec.core.value.Value
import java.util.Collections
import java.util.IdentityHashMap

internal class KeywordAudit(private val report: Findings) {
    fun audit(document: Document) {
        val channels = document.channels.values.mapNotNull { found -> document.resolve(found) }
        val messages = channels.flatMap { channel ->
            channel.messages.values.mapNotNull { found -> document.resolve(found) }
        }
        val operations = document.operations.values.mapNotNull { found -> document.resolve(found) }
        val elements = buildList {
            add(document)
            addAll(document.servers.values.mapNotNull { found -> document.resolve(found) })
            addAll(channels)
            addAll(distinct(messages).map { message -> document.effective(message) })
            addAll(distinct(operations).map { operation -> document.effective(operation) })
        }
        val walked = elements.asSequence().flatMap(Element::walk)
        walked.forEach { element ->
            element.extensions.entries.forEach { [name, value] -> audit(name, value) }
        }
    }

    private fun <E : Element> distinct(elements: List<E>): List<E> {
        val found = Collections.newSetFromMap(IdentityHashMap<E, Boolean>())
        return elements.filter(found::add)
    }

    fun schema(value: Value) {
        val entries = (value as? Value.Mapping)?.entries.orEmpty()
        val reserved = entries.filterKeys { key -> key.startsWith(ExtensionCatalogue.NAMESPACE) }
        reserved.forEach { [key, found] -> audit(ExtensionName(key), found) }
    }

    private fun audit(name: ExtensionName, value: Value) {
        if (!ExtensionCatalogue.isReserved(name)) return
        val site = ExtensionCatalogue.keyword(name)?.let(::siteOf)
        val misplaced = site?.let { found -> "$name has no meaning here, it belongs to $found" }
        val code = CodegenCodes.EXTENSION_SITE.takeIf { misplaced != null } ?: CodegenCodes.EXTENSION_UNKNOWN
        report.error(code, misplaced ?: ExtensionCatalogue.refusal(name), value.location)
    }

    private fun siteOf(keyword: ExtensionKeyword): String {
        val isSchema = ExtensionSite.Schema in keyword.sites
        return "the schema of a payload".takeIf { isSchema } ?: "OpenAPI documents"
    }
}
