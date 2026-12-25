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

package com.davils.kapi.spec.openapi.compatibility

import com.davils.kapi.spec.core.collection.associateKeyed
import com.davils.kapi.spec.core.compatibility.Direction
import com.davils.kapi.spec.core.compatibility.Impact
import com.davils.kapi.spec.core.model.Referable
import com.davils.kapi.spec.openapi.model.content.Response
import com.davils.kapi.spec.openapi.model.parameter.Header
import com.davils.kore.core.annotation.DavilsInternal

internal class HeaderComparison(private val context: Context) {
    fun compare(label: String, responses: Both<Response>) {
        val old = keyed(responses.before.headers)
        val new = keyed(responses.after.headers)
        old.forEach { [header, referable] ->
            val before = context.baseline.resolve<Header>(referable)
            val found = new[header]
            val after = found?.let { candidate -> context.candidate.resolve<Header>(candidate) }
            if (found == null) removed(label = "$label no longer sends the header ${shown(header)}", header = before)
            if (before != null && after != null) {
                val owner = label.replaceFirstChar(Char::lowercase)
                val headers = Both(before = before, after = after)
                common(label = "The header ${shown(header)} of $owner", headers = headers)
            }
        }
        new.forEach { [header, referable] ->
            if (header in old) return@forEach
            val after = context.candidate.resolve<Header>(referable)
            added(label = "$label now sends the header ${shown(header)}", header = after)
        }
    }

    private fun removed(label: String, header: Header?) {
        context.report(
            rule = "response-header-removed",
            impacts = clientBreaking,
            message = label,
            before = header,
            after = null,
        )
    }

    private fun added(label: String, header: Header?) {
        context.report(
            rule = "response-header-added",
            impacts = providerBreaking.takeIf { header?.isRequired == true } ?: neitherBreaking,
            message = label,
            before = null,
            after = header,
        )
    }

    private fun common(label: String, headers: Both<Header>) {
        val [before, after] = headers
        if (before.isRequired && !after.isRequired) {
            report(headers = headers, rule = "optional", impacts = clientBreaking, message = "$label is optional")
        }
        if (after.isRequired && !before.isRequired) {
            report(headers = headers, rule = "required", impacts = providerBreaking, message = "$label is required")
        }
        if (after.isDeprecated && !before.isDeprecated) {
            report(headers = headers, rule = "deprecated", impacts = informing, message = "$label is deprecated")
        }
        if (Serialization.of(before) != Serialization.of(after)) {
            val message = "$label is serialized differently"
            report(headers = headers, rule = "serialization", impacts = bothBreaking, message = message)
        }
        val old = context.baseline.contentOf(before)
        val new = context.candidate.contentOf(after)
        context.schemas(before = old.schema, after = new.schema, direction = Direction.Response)
        context.schemas(before = old.itemSchema, after = new.itemSchema, direction = Direction.Response)
    }

    private fun report(headers: Both<Header>, rule: String, impacts: Pair<Impact, Impact>, message: String) {
        context.report(
            rule = "response-header-$rule",
            impacts = impacts,
            message = message,
            before = headers.before,
            after = headers.after,
        )
    }

    private fun keyed(headers: Map<String, Referable<Header>>): Map<String, Referable<Header>> =
        headers.entries.associateKeyed { [name, header] -> name.lowercase() to header }
}
