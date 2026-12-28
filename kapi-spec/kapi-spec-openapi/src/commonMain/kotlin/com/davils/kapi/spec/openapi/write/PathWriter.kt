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

package com.davils.kapi.spec.openapi.write

import com.davils.kaml.core.node.YamlNode
import com.davils.kaml.core.node.yamlSequence
import com.davils.kapi.spec.openapi.VersionFamily
import com.davils.kapi.spec.openapi.model.path.Callback
import com.davils.kapi.spec.openapi.model.path.Method
import com.davils.kapi.spec.openapi.model.path.Operation
import com.davils.kapi.spec.openapi.model.path.PathItem
import com.davils.kapi.spec.openapi.model.path.Paths
import com.davils.kapi.spec.openapi.read.shape.Keys

internal class PathWriter(
    private val content: ContentWriter,
    private val responses: ResponseWriter,
    private val info: InfoWriter,
    private val security: SecurityWriter,
    family: VersionFamily,
    private val edition: Edition,
) {
    private val references: ReferenceWriter = ReferenceWriter(edition)

    private val isCurrent: Boolean = family.isAtLeast(VersionFamily.V32)

    private val writing = DeepRecursiveFunction<PathItem, YamlNode> { item -> itemOf(item) }

    fun paths(paths: Paths): YamlNode {
        val out = Out(edition)
        paths.items.forEach { [template, item] -> out.node(template.value, pathItem(item)) }
        return out.build(paths)
    }

    fun pathItem(item: PathItem): YamlNode = writing(item)

    fun callback(callback: Callback): YamlNode = callbackOf(callback) { item -> pathItem(item) }

    private suspend fun DeepRecursiveScope<PathItem, YamlNode>.itemOf(item: PathItem): YamlNode {
        val out = Out(edition)
        out[Keys.REFERENCE] = item.reference?.let(edition::textOf)
        out[Keys.SUMMARY] = item.summary
        out[Keys.DESCRIPTION] = item.description
        val methods = item.operations.filterKeys { method -> method != Method.Query || isCurrent }
        methods.forEach { [method, operation] -> out.node(method.keyword, operation(operation)) }
        val additional = item.additionalOperations.takeIf { isCurrent }.orEmpty()
        out.map(Keys.ADDITIONAL_OPERATIONS, additional) { operation -> operation(operation) }
        out.list(Keys.SERVERS, item.servers.takeIf { edition.isComplete }.orEmpty(), info::server)
        val parameters = content.parameters(item.parameters)
        out.list(Keys.PARAMETERS, parameters, references.referables(content::parameter))
        return out.build(item)
    }

    private inline fun callbackOf(callback: Callback, write: (PathItem) -> YamlNode): YamlNode {
        val out = Out(edition)
        callback.expressions.forEach { [expression, item] -> out.node(expression, write(item)) }
        return out.build(callback)
    }

    private suspend fun DeepRecursiveScope<PathItem, YamlNode>.operation(operation: Operation): YamlNode {
        val out = Out(edition)
        out.texts(Keys.TAGS, operation.tags)
        out[Keys.SUMMARY] = operation.summary
        out[Keys.DESCRIPTION] = operation.description
        out.node(Keys.EXTERNAL_DOCS, operation.externalDocs?.let(info::externalDocs))
        out[Keys.OPERATION_ID] = operation.operationId
        val parameters = content.parameters(operation.parameters)
        out.list(Keys.PARAMETERS, parameters, references.referables(content::parameter))
        exchange(out, operation)
        out.flag(Keys.DEPRECATED, operation.isDeprecated)
        val requirements = operation.security?.map(security::requirement)
        out.node(Keys.SECURITY, requirements?.let { written -> yamlSequence(written) })
        out.list(Keys.SERVERS, operation.servers.takeIf { edition.isComplete }.orEmpty(), info::server)
        return out.build(operation)
    }

    private suspend fun DeepRecursiveScope<PathItem, YamlNode>.exchange(out: Out, operation: Operation) {
        val body = operation.requestBody
        out.node(Keys.REQUEST_BODY, body?.let { declared -> references.referable(declared, content::requestBody) })
        val declared = operation.responses
        val isDeclared = declared.entries.isNotEmpty() || !declared.extensions.isEmpty
        out.node(Keys.RESPONSES, responses.responses(declared).takeIf { isDeclared })
        out.map(Keys.CALLBACKS, operation.callbacks) { referable ->
            references.referable(referable) { callback -> callbackOf(callback) { item -> callRecursive(item) } }
        }
    }
}
