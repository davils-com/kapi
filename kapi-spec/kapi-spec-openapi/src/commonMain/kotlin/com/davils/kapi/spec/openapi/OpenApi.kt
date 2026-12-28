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

package com.davils.kapi.spec.openapi

import com.davils.kaml.document.pointer.JsonPointer
import com.davils.kapi.spec.core.compatibility.Comparison
import com.davils.kapi.spec.core.compatibility.ComparisonBuilder
import com.davils.kapi.spec.core.diagnostic.Location
import com.davils.kapi.spec.core.write.DocumentOutput
import com.davils.kapi.spec.openapi.bundle.DocumentBundle
import com.davils.kapi.spec.openapi.compatibility.DocumentComparison
import com.davils.kapi.spec.openapi.write.DocumentWriter
import com.davils.kore.core.annotation.DavilsInternal
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject

/**
 * The entry point of OpenAPI in kapi: reads documents of OpenAPI 3.0, 3.1 and 3.2, and Swagger 2.0 by upgrading
 * them, writes them back and compares two versions for compatibility.
 *
 * ```kotlin
 * val reading = OpenApi.reader { limits { maximumDocumentLength = 4 * 1024 * 1024 } }.read(source)
 * when (reading) {
 *     is Reading.Read -> reading.document.paths
 *     is Reading.Invalid -> reading.diagnostics.render()
 *     is Reading.Malformed -> reading.diagnostics.render()
 * }
 * ```
 *
 * The object holds no state; every reader carries its own configuration and is safe to share between threads.
 *
 * @since 1.0.0
 */
public object OpenApi {
    /**
     * Returns a reader configured by [configure].
     *
     * @param configure sets the limits, the reference policy, the severities and the structure check of the reader;
     * the defaults suit documents from an untrusted source.
     * @return the reader, which may be used for any number of readings.
     * @throws IllegalArgumentException if the configuration is invalid, such as a limit above its hard ceiling.
     * @since 1.0.0
     */
    public fun reader(configure: ReaderBuilder.() -> Unit = {}): Reader {
        val builder = ReaderBuilder()
        builder.configure()
        return Reader(builder.build())
    }

    /**
     * Compares [baseline] with [candidate], two versions of one API, and returns what changed and what it means for
     * clients written against the baseline and for providers implementing it.
     *
     * ```kotlin
     * val comparison = OpenApi.compare(baseline, candidate) { limits { maximumDepth = 64 } }
     * comparison.breakingForClients.forEach { change -> println(change) }
     * ```
     *
     * The comparison matches servers by their URL, paths by their shape, so a path that only renames its parameters
     * is the same path, operations by their method, parameters by their place and name, a path parameter by its
     * position, media types and headers by their name without case, responses by their status and security
     * requirements by the names and the scopes of their schemes; an alternative that is left over is reported on its
     * own. It follows references through the targets of each document, one
     * hop at a time and at most [com.davils.kapi.spec.core.policy.ReadLimits.maximumReferenceHops] in a row, compares
     * every pair of schemas once, so cyclic schemas end, and judges a narrower schema of a request as breaking for
     * clients and a narrower schema of a response as breaking for providers. A schema with a reference is compared
     * through its target; its sibling keywords are left out. A path item with a reference is compared as
     * [Document.resolve] returns it, with what stands beside the reference. A schema that is missing accepts
     * everything. The schemas a discriminator names, or that extend its schema through `allOf`, are compared by the
     * value that names them.
     *
     * Webhooks and callbacks are matched by their names and expressions and compared as requests the provider sends
     * and the client answers. The keywords the comparison does not judge, such as `not` and `if`, the `encoding` of a
     * media type and a reference that leads nowhere are reported as [CompatibilityCodes.INCOMPLETE]. Descriptions,
     * examples, tags, links, defaults of schemas and the encoding of their content are not compared.
     *
     * Every change carries a code of [CompatibilityCodes] and the places of the changed parts. The comparison stays
     * within the limits of [configure]: what lies beyond the depth, the reference hops or the steps, and the changes
     * beyond the most it reports, become one change of [CompatibilityCodes.INCOMPLETE] each instead of being dropped
     * silently. Both documents are only read; the comparison runs in the thread of the caller and shares no state.
     *
     * @param baseline the version clients and providers were written against.
     * @param candidate the version that replaces it.
     * @param configure sets the limits of the comparison; the defaults are those of a reading.
     * @return the changes in the order they were found.
     * @throws com.davils.kore.core.validation.report.ValidationException if the configuration is invalid, such as a
     * limit above its hard ceiling.
     * @since 1.0.0
     */
    public fun compare(
        baseline: Document,
        candidate: Document,
        configure: ComparisonBuilder.() -> Unit = {},
    ): Comparison {
        val builder = ComparisonBuilder()
        builder.configure()
        val comparison = DocumentComparison(baseline = baseline, candidate = candidate, settings = builder.build())
        return comparison.compare()
    }

    /**
     * Writes [document] as YAML in the form of its version family.
     *
     * Every value is written so that it reads back to the same document; text from the document cannot start a node
     * of its own, because the emitter of kaml quotes what cannot be written plain. What the version family of
     * [document] cannot express is left out, such as the fields that OpenAPI 3.2 adds when an older family is written:
     * a parameter `in: querystring` is dropped from the components and from every list of parameters, also where the
     * list refers to it, and the style `cookie` is not written, so the default style of the location applies.
     *
     * The text may hold up to [com.davils.kaml.core.limit.YamlLimits.HARD_INPUT_LENGTH] UTF-16 code units; the overload
     * with a length takes a smaller limit. The indentation makes the text of a deep document longer than its source, so
     * a document that was read within the limits of a reader may still be too long to be written.
     *
     * @param document the document to write.
     * @return the YAML text of the document.
     * @throws IllegalArgumentException if the document nests as deep as
     * [com.davils.kaml.core.limit.YamlLimits.HARD_DEPTH] or deeper, which no reader reads, or if a text of it holds a
     * character YAML cannot carry, such as a lone surrogate.
     * @throws IllegalStateException if the text would be longer than the limit; no part of it is returned.
     * @since 1.0.0
     */
    public fun write(document: Document): String {
        val writer = DocumentWriter(document)
        return DocumentOutput.write(writer.document(document))
    }

    /**
     * Writes [document] as YAML of at most [maximumOutputLength] UTF-16 code units, otherwise as [write] does.
     *
     * @param document the document to write.
     * @param maximumOutputLength the most UTF-16 code units the text may hold, from 1 to
     * [com.davils.kaml.core.limit.YamlLimits.HARD_INPUT_LENGTH].
     * @return the YAML text of the document.
     * @throws com.davils.kore.core.validation.report.ValidationException if [maximumOutputLength] is outside its
     * bounds.
     * @throws IllegalArgumentException if the document nests as deep as
     * [com.davils.kaml.core.limit.YamlLimits.HARD_DEPTH] or deeper, or if a text of it holds a character YAML cannot
     * carry, such as a lone surrogate.
     * @throws IllegalStateException if the text would be longer than [maximumOutputLength]; no part of it is returned.
     * @since 2.1.0
     */
    public fun write(document: Document, maximumOutputLength: Int): String {
        val writer = DocumentWriter(document)
        return DocumentOutput.write(root = writer.document(document), maximumOutputLength = maximumOutputLength)
    }

    /**
     * Writes what a server that serves [operations] publishes of [document]: one self-contained document and what each
     * of its operations uses of it, as JSON.
     *
     * Internal to kapi: the generator embeds the text into the servers it generates, and
     * `com.davils.kapi.runtime.server.operation.ApiDocument` reads it, so the form of the text is a contract between
     * them. It is an object with three members:
     *
     * - `document`: the OpenAPI document with the paths of [operations] alone.
     * - `operations`: by the name of the operation, its `place`, the path, the method and before a method of its own
     *   `additionalOperations`, and what it `uses`.
     * - `uses`: by the name of a component or a tag what that one uses. A name is the section and the name in it, such
     *   as `schemas/Pet`, `securitySchemes/oauth` and `tags/pets`.
     *
     * The document holds the components the operations lead to and nothing else. What a reference finds outside the
     * components, such as in another file, becomes a component named after the last part of its address; where a
     * component is nothing but such a reference, it takes its place. A schema with a discriminator leads to the
     * schemas that extend it through `allOf` as well. The requirements of `security` are written at each operation.
     *
     * Left out are `servers`, `webhooks`, `links`, `$self`, every extension, `$comment`, `$id`, `$anchor`, `$defs` and
     * the unknown keywords of a schema, the summary and the description of a path with operations that are not served,
     * and every link to documentation that is no `http` or `https` URL. Comments and the addresses of the files were
     * never part of the model.
     *
     * The same document and operations yield the same text on every platform.
     *
     * @param document the document, read without an error.
     * @param operations the places of the operations by the names they are served with, such as `/paths/~1pets/get`.
     * @param refuse is told what cannot be written faithfully; the text must not be used then.
     * @return the JSON text.
     * @since 2.2.0
     */
    @DavilsInternal
    public fun bundle(
        document: Document,
        operations: Map<String, JsonPointer>,
        refuse: (message: String, location: Location?) -> Unit,
    ): String {
        val bundle = DocumentBundle(document = document, operations = operations, refuse = refuse)
        return Json.encodeToString(JsonObject.serializer(), bundle.content())
    }
}
