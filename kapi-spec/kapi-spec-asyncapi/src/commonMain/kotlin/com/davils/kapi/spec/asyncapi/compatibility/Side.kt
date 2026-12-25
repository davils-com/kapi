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
import com.davils.kapi.spec.asyncapi.model.schema.Schema
import com.davils.kapi.spec.asyncapi.resolve
import com.davils.kapi.spec.core.collection.associateKeyed
import com.davils.kapi.spec.core.compatibility.ChangeLog
import com.davils.kapi.spec.core.compatibility.FixedSchemaView
import com.davils.kapi.spec.core.compatibility.SchemaView
import com.davils.kapi.spec.core.compatibility.SubtypeIndex
import com.davils.kapi.spec.core.model.Element
import com.davils.kapi.spec.core.model.Referable
import com.davils.kapi.spec.core.model.Reference
import com.davils.kore.core.annotation.DavilsInternal

internal class Side(val document: Document, private val log: ChangeLog) {
    val subtypes: SubtypeIndex by lazy { SubtypeIndex(components = components(), log = log) }

    private val everything: SchemaView = FixedSchemaView(location = null, isAccepting = true)

    inline fun <reified T : Element> resolve(referable: Referable<T>): T? = when (referable) {
        is Referable.Inline -> referable.value
        is Referable.Referenced -> resolve<T>(referable.reference)
    }

    inline fun <reified T : Element> resolve(reference: Reference): T? {
        val found = document.resolve(reference) as? T
        if (found == null) missing(reference)
        return found
    }

    fun viewOf(schema: Schema?): SchemaView = schema?.let { found -> ValueView.of(found, this) } ?: everything

    fun missing(reference: Reference) {
        val message = "The reference ${shown(reference.text)} leads nowhere, so what it stands for is not compared"
        log.incomplete(message = message, baseline = null, candidate = null)
    }

    private fun components(): Map<String, SchemaView> {
        val schemas = document.components?.schemas.orEmpty()
        val resolved = schemas.entries.mapNotNull { [name, referable] ->
            document.resolve(referable)?.let { schema -> name to viewOf(schema) }
        }
        return resolved.associateKeyed { pair -> pair }
    }
}
