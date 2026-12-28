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

package com.davils.kapi.runtime.server.operation

import com.davils.kapi.runtime.server.internal.DocumentContent
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.text.SafeText
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject

private const val MOST_SHOWN: Int = 8

private val tolerant: Json = Json { ignoreUnknownKeys = true }

/**
 * The OpenAPI document a server was generated from, for a server that serves its own description.
 *
 * The generator writes it into the generated server when the artifact `Document` is chosen, and the generated routes
 * offer it as [Routes.document]. It is one self-contained document in JSON, whatever files it was split over, and holds
 * what the generated operations need and nothing else: no `servers`, because only the application knows where it is
 * reached, no `webhooks` and no `links`, no extension such as `x-internal`, no comment, no address of a file and
 * nothing of an operation that `x-kapi-ignore` leaves out. Every other text of the document is published as it is
 * written, the `info`, the descriptions, the examples and the names of the schemas included.
 *
 * A document reveals the surface of a server. Serve it only to callers who may know that surface, and reduce it with
 * [reducedTo] to the operations the caller can reach where it is served.
 *
 * The text is decoded on every call of [reducedTo] and not kept, so a server that serves no document pays nothing for
 * it, and one that does calls it once and keeps what it serves. A document is immutable and safe to share between
 * threads.
 *
 * ```kotlin
 * val routes = PetstorePetsRoutes(service)
 * val names = routes.operations.map(Operation::name).toSet()
 * val served = routes.document?.reducedTo(names).toString()
 * ```
 *
 * @property name the name of the API, as the generator was given it, such as `Petstore`.
 * @property version the version of the API, the `info.version` of the document.
 * @param content yields the text the generator wrote, in parts that belong together in their order; it is called on
 * every [reducedTo] and never before. Its form is a contract between the generator and this class.
 * @since 2.2.0
 */
public class ApiDocument(
    public val name: String,
    public val version: String,
    private val content: () -> List<String>,
) {
    /**
     * Returns the document with [operations] alone, such as those one listener mounts.
     *
     * A path keeps the operations named and is left out when none is. The components and the tags are those the
     * operations lead to, directly or through one another, so nothing tells of what was left out; components that refer
     * to each other in a circle are followed once. The summary and the description of a path speak for all of its
     * operations and are kept only with all of them. An empty set yields a document whose `paths` are empty.
     *
     * The paths are those of the document. An application that mounts the routes below a prefix has to say so, such as
     * with `servers` of its own.
     *
     * The same document and names yield the same members in the same order, on every platform, so the text of the
     * result suits an entity tag.
     *
     * @param operations the names of the operations, as [Operation.name] has them.
     * @return the OpenAPI document as JSON.
     * @throws IllegalArgumentException if a name is no operation of this document, instead of a document that silently
     * lacks it, or if the text is not in the form the generator writes.
     * @since 2.2.0
     */
    public fun reducedTo(operations: Set<String>): JsonObject {
        val text = content().joinToString("")
        val decoded = tolerant.decodeFromString(DocumentContent.serializer(), text)
        val unknown = operations.filterNot { operation -> operation in decoded.operations }
        require(unknown.isEmpty()) {
            val shown = unknown.take(MOST_SHOWN).joinToString { operation -> SafeText.quoted(operation) }
            "${unknown.size} names are no operation of the document ${SafeText.text(name)}, such as $shown"
        }
        return decoded.reducedTo(operations)
    }

    override fun toString(): String = "ApiDocument(${SafeText.text(name)}, ${SafeText.text(version)})"
}
