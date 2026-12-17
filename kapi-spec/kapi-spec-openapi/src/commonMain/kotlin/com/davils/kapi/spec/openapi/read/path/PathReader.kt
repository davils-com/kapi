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

package com.davils.kapi.spec.openapi.read.path

import com.davils.kapi.spec.core.collection.toKeyedMap
import com.davils.kapi.spec.core.model.Referable
import com.davils.kapi.spec.openapi.DiagnosticCodes
import com.davils.kapi.spec.openapi.model.path.Callback
import com.davils.kapi.spec.openapi.model.path.CallbackBuilder
import com.davils.kapi.spec.openapi.model.path.Method
import com.davils.kapi.spec.openapi.model.path.Operation
import com.davils.kapi.spec.openapi.model.path.OperationBuilder
import com.davils.kapi.spec.openapi.model.path.PathItem
import com.davils.kapi.spec.openapi.model.path.PathItemBuilder
import com.davils.kapi.spec.openapi.model.path.PathTemplate
import com.davils.kapi.spec.openapi.model.path.Paths
import com.davils.kapi.spec.openapi.model.path.PathsBuilder
import com.davils.kapi.spec.openapi.read.Cursor
import com.davils.kapi.spec.openapi.read.Entry
import com.davils.kapi.spec.openapi.read.content.ContentReader
import com.davils.kapi.spec.openapi.read.content.ResponseReader
import com.davils.kapi.spec.openapi.read.info.InfoReader
import com.davils.kapi.spec.openapi.read.keyed
import com.davils.kapi.spec.openapi.read.parameter.ParameterReader
import com.davils.kapi.spec.openapi.read.read
import com.davils.kapi.spec.openapi.read.referables
import com.davils.kapi.spec.openapi.read.reference.Referables
import com.davils.kapi.spec.openapi.read.reference.ReferenceKind
import com.davils.kapi.spec.openapi.read.reference.References
import com.davils.kapi.spec.openapi.read.security.SecurityReader
import com.davils.kapi.spec.openapi.read.server.ServerReader
import com.davils.kapi.spec.openapi.read.shape.Fields
import com.davils.kapi.spec.openapi.read.shape.Keys
import com.davils.kapi.spec.openapi.read.shape.Shapes
import com.davils.kore.core.annotation.DavilsInternal

internal object PathReader {
    private val reading = DeepRecursiveFunction<Cursor, PathItem> { cursor -> item(cursor) }

    fun paths(cursor: Cursor): Paths = cursor.keyed("The paths", PathsBuilder()) { entry -> path(this, entry) }

    fun pathItem(cursor: Cursor): PathItem = reading(cursor)

    fun callback(cursor: Cursor): Callback = callbackOf(cursor) { item -> pathItem(item) }

    fun parametersOf(fields: Fields) = fields.items(Keys.PARAMETERS).mapNotNull { item ->
        Referables.read(item, ReferenceKind.Parameter, ParameterReader::parameter)
    }

    private suspend fun DeepRecursiveScope<Cursor, PathItem>.item(cursor: Cursor): PathItem =
        cursor.read(Shapes.pathItem, PathItemBuilder()) { fields ->
            reference = fields.cursor(Keys.REFERENCE)?.let { References.read(cursor, ReferenceKind.PathItem) }
            summary = fields.text(Keys.SUMMARY)
            description = fields.text(Keys.DESCRIPTION)
            operations.putAll(operationsOf(fields))
            additionalOperations.putAll(additionalOf(fields))
            servers.addAll(fields.items(Keys.SERVERS).map(ServerReader::server))
            parameters.addAll(parametersOf(fields))
        }

    private suspend fun DeepRecursiveScope<Cursor, PathItem>.operationsOf(
        fields: Fields,
    ): List<Pair<Method, Operation>> = Method.entries.mapNotNull { method ->
        fields.cursor(method.keyword)?.let { declared -> method to operation(declared) }
    }

    private suspend fun DeepRecursiveScope<Cursor, PathItem>.additionalOf(fields: Fields): Map<String, Operation> {
        val entries = fields.entries(Keys.ADDITIONAL_OPERATIONS)
        val read = entries.map { entry -> entry.key to operation(entry.value) }
        return read.toKeyedMap()
    }

    private suspend fun DeepRecursiveScope<Cursor, PathItem>.operation(cursor: Cursor): Operation =
        cursor.read(Shapes.operation, OperationBuilder()) { fields ->
            operationId = fields.text(Keys.OPERATION_ID)
            summary = fields.text(Keys.SUMMARY)
            description = fields.text(Keys.DESCRIPTION)
            tags.addAll(fields.texts(Keys.TAGS))
            externalDocs = fields.cursor(Keys.EXTERNAL_DOCS)?.let(InfoReader::externalDocs)
            parameters.addAll(parametersOf(fields))
            isDeprecated = fields.flag(Keys.DEPRECATED)
            servers.addAll(fields.items(Keys.SERVERS).map(ServerReader::server))
            exchange(this, fields)
        }

    private suspend fun DeepRecursiveScope<Cursor, PathItem>.exchange(builder: OperationBuilder, fields: Fields) {
        val body = fields.cursor(Keys.REQUEST_BODY)
        builder.requestBody = body?.let { Referables.read(it, ReferenceKind.RequestBody, ContentReader::requestBody) }
        fields.cursor(Keys.RESPONSES)?.let { declared -> builder.responses = ResponseReader.responses(declared) }
        val callbacks = fields.entries(Keys.CALLBACKS)
        builder.callbacks.putAll(callbacks(callbacks))
        val security = fields.cursor(Keys.SECURITY)
        builder.security = security?.let { fields.items(Keys.SECURITY).map(SecurityReader::requirement) }
    }

    private suspend fun DeepRecursiveScope<Cursor, PathItem>.callbacks(
        entries: List<Entry>,
    ): Map<String, Referable<Callback>> = entries.referables(ReferenceKind.Callback) { cursor ->
        callbackOf(cursor) { item -> callRecursive(item) }
    }

    private inline fun callbackOf(cursor: Cursor, item: (Cursor) -> PathItem): Callback =
        cursor.keyed("A callback", CallbackBuilder()) { entry -> expressions[entry.key] = item(entry.value) }

    private fun path(builder: PathsBuilder, entry: Entry) {
        val template = PathTemplate.parseOrNull(entry.key)
        if (template == null) {
            val message = "The path '${entry.key}' must start with a slash"
            return entry.report(DiagnosticCodes.PATH_NOT_ROOTED, message)
        }
        builder.items[template] = pathItem(entry.value)
    }
}
