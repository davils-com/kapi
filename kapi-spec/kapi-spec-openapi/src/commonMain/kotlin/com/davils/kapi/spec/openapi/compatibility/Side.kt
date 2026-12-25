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

import com.davils.kapi.spec.core.compatibility.ChangeLog
import com.davils.kapi.spec.core.compatibility.FixedSchemaView
import com.davils.kapi.spec.core.compatibility.SchemaView
import com.davils.kapi.spec.core.model.Element
import com.davils.kapi.spec.core.model.Referable
import com.davils.kapi.spec.openapi.Document
import com.davils.kapi.spec.openapi.model.content.MediaType
import com.davils.kapi.spec.openapi.model.parameter.Header
import com.davils.kapi.spec.openapi.model.parameter.Parameter
import com.davils.kapi.spec.openapi.model.schema.FixedSchema
import com.davils.kapi.spec.openapi.model.schema.Schema
import com.davils.kapi.spec.openapi.model.schema.SchemaDefinition
import com.davils.kapi.spec.openapi.resolve
import com.davils.kore.core.annotation.DavilsInternal

internal class Side(val document: Document, private val log: ChangeLog) {
    val subtypes: Subtypes = Subtypes(side = this, log = log)

    private val everything: SchemaView = FixedSchemaView(location = null, isAccepting = true)

    inline fun <reified T : Element> resolve(referable: Referable<T>): T? {
        val found = document.resolve(referable)
        return found ?: missing(referable)
    }

    fun contentOf(parameter: Parameter): Content = contentOf(parameter.schema, parameter.content)

    fun contentOf(header: Header): Content = contentOf(header.schema, header.content)

    fun viewOf(schema: Schema?): SchemaView = when (schema) {
        null -> everything
        is FixedSchema -> FixedSchemaView(location = schema.location, isAccepting = schema.isAccepting)
        is SchemaDefinition -> DefinitionView(definition = schema, side = this)
    }

    private fun contentOf(schema: Schema?, content: Map<String, Referable<MediaType>>): Content {
        val media = content.values.firstOrNull()?.let { referable -> resolve<MediaType>(referable) }
        return Content(schema = schema ?: media?.schema, itemSchema = media?.itemSchema)
    }

    fun missing(referable: Referable<*>): Nothing? {
        when (referable) {
            is Referable.Inline -> Unit
            is Referable.Referenced -> missing(referable.reference.text)
        }
        return null
    }

    fun missing(text: String) {
        val message = "The reference ${shown(text)} leads nowhere, so what it stands for is not compared"
        log.incomplete(message = message, baseline = null, candidate = null)
    }

    fun isTooLong(hops: Int): Boolean {
        val limit = log.limits.maximumReferenceHops
        if (hops <= limit) return false
        val message = "The reference of a path item passes through more than $limit references, so what lies " +
            "behind it is not compared"
        log.incomplete(message = message, baseline = null, candidate = null)
        return true
    }
}
