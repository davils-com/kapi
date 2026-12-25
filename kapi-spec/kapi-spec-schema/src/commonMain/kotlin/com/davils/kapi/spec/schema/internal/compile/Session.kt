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

package com.davils.kapi.spec.schema.internal.compile

import com.davils.kapi.spec.core.diagnostic.Diagnostic
import com.davils.kapi.spec.core.diagnostic.DocumentUri
import com.davils.kapi.spec.core.diagnostic.Location
import com.davils.kapi.spec.schema.DiagnosticCodes
import com.davils.kapi.spec.schema.SchemaLimits
import com.davils.kapi.spec.schema.internal.Address
import com.davils.kapi.spec.schema.internal.SchemaPattern
import com.davils.kapi.spec.schema.internal.Trail
import com.davils.kapi.spec.schema.internal.Uris
import com.davils.kapi.spec.schema.internal.dialect.Profile
import com.davils.kapi.spec.schema.internal.dialect.Profiles
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.collection.OrderedMap
import com.davils.kore.core.collection.OrderedSet
import com.davils.kore.core.text.SafeText
import com.davils.kore.core.validation.violation.Severity
import com.davils.kore.core.validation.violation.ViolationCode
import kotlinx.serialization.json.JsonElement

internal class Session(
    val limits: SchemaLimits,
    val defaultProfile: Profile,
    private val isFormatAsserted: Boolean,
) {
    val documents: MutableList<Document> = ArrayList()

    val resources: MutableList<Resource> = ArrayList()

    val diagnostics: MutableList<Diagnostic> = ArrayList()

    val references: MutableList<String> = ArrayList()

    val located: MutableList<Target> = ArrayList()

    val metaProfiles: OrderedMap<String, Profile> = OrderedMap()

    val failedMetaSchemas: OrderedSet<String> = OrderedSet()

    private val resourcesByUri = OrderedMap<String, Int>()

    private val documentsByUri = OrderedMap<String, Int>()

    private val referenced = OrderedSet<String>()

    private val patterns = PatternStore(limits)

    private val documentResources = ArrayList<Int>()

    private var subschemas: Int = 0

    private var counted: Int = 0

    private var uriLength: Long = 0L

    var isStrict: Boolean = true

    fun documentOf(uri: String): Document? = documentsByUri[uri]?.let(documents::get)

    fun addDocument(uri: String, root: JsonElement, isPart: Boolean): Document {
        if (!isPart) counted++
        if (counted > limits.maximumDocuments) {
            abort(
                DiagnosticCodes.LIMIT_EXCEEDED,
                "The schema needs more than ${limits.maximumDocuments} documents",
                null,
            )
        }
        val location = DocumentUri.parseOrNull(uri) ?: DocumentUri.MEMORY
        val target = Target(documents.size, root)
        val document = Document(index = documents.size, uri = uri, root = target, location = location)
        documents += document
        documentsByUri[uri] = document.index
        documentResources += resourceFor(uri, target)
        return document
    }

    fun resourceFor(uri: String, target: Target): Int {
        val byUri = resourcesByUri[uri]
        val isConflict = byUri != null && byUri != target.resource
        if (isConflict && isStrict) {
            report(DiagnosticCodes.ID_DUPLICATE, "The identifier ${SafeText.quoted(uri)} names two schemas", target)
        }
        return byUri ?: aliasOrCreate(uri, target)
    }

    private fun aliasOrCreate(uri: String, target: Target): Int {
        val index = target.resource ?: created(uri, target)
        resources[index].uri = uri
        resourcesByUri[uri] = index
        target.resource = index
        return index
    }

    private fun created(uri: String, target: Target): Int {
        val index = resources.size
        resources += Resource(index = index, uri = uri, target = target)
        return index
    }

    fun resourceIndexOf(uri: String): Int? = resourcesByUri[uri]

    fun rootResourceOf(document: Document): Int = documentResources[document.index]

    fun addAnchor(resource: Int, name: String, target: Target) {
        val anchors = resources[resource].anchors
        val existing = anchors[name]
        val isConflict = existing != null && existing !== target
        if (isConflict && isStrict) {
            report(DiagnosticCodes.ID_DUPLICATE, "The anchor ${SafeText.quoted(name)} names two schemas", target)
        }
        if (existing == null) anchors[name] = target
    }

    fun addReference(uri: String) {
        if (uri in referenced) return
        referenced.add(uri)
        references += uri
    }

    fun record(target: Target, resource: Int, profile: Profile) {
        val isKnown = target.entry != null
        target.entry = LocationEntry(resource, profile)
        if (isKnown) return
        located += target
        if (Flags.isSchema(target)) subschemas++
        if (subschemas > limits.maximumSubschemas) {
            val message = "The schema has more than ${limits.maximumSubschemas} subschemas"
            abort(DiagnosticCodes.LIMIT_EXCEEDED, message, target)
        }
    }

    fun resolve(reference: String, resource: Int, target: Target): String? {
        val base = resources[resource].uri
        uriLength += reference.length + base.length
        if (uriLength > limits.maximumUriCharacters) {
            val message = "The identifiers and references of the schema resolve to more than " +
                "${limits.maximumUriCharacters} characters"
            abort(DiagnosticCodes.LIMIT_EXCEEDED, message, target)
        }
        return Uris.resolve(reference, base)
    }

    fun patternOf(source: String, target: Target): SchemaPattern? {
        val pattern = patterns.find(source)
        if (patterns.isExhausted) {
            val message = "The patterns of the schema need more than ${limits.maximumPatternStates} states"
            abort(DiagnosticCodes.LIMIT_EXCEEDED, message, target)
        }
        return pattern
    }

    fun profileFor(uri: String): Profile? {
        val dialect = Profiles.dialectOf(uri)
        if (dialect != null) return Profiles.of(dialect, isFormatAsserted)
        val key = Uris.normalized(uri) ?: uri
        return metaProfiles[key] ?: defaultProfile.takeIf { key in failedMetaSchemas }
    }

    fun locate(absolute: String): Target? {
        val uri = Uris.withoutFragment(absolute)
        val index = resourcesByUri[uri] ?: return null
        val resource = resources[index]
        return resource.targetOf(Uris.fragmentOf(absolute))
    }

    fun addressOf(resource: Int, target: Target): Address {
        val owner = resources[resource]
        val skipped = owner.target.depth.takeIf { target.isWithin(owner.target) }
        return Address(uri = owner.uri, trail = target.trail, skipped = skipped ?: 0)
    }

    fun report(code: ViolationCode, message: String, target: Target?) {
        if (diagnostics.size >= limits.maximumErrors) {
            throw CompileAbort()
        }
        val document = target?.let { documents[it.document].location } ?: DocumentUri.MEMORY
        val pointer = Trail.pointerOf(target?.trail)
        diagnostics += Diagnostic(
            code = code,
            severity = Severity.Error,
            message = message,
            location = Location(document, pointer),
        )
    }

    fun abort(code: ViolationCode, message: String, target: Target?): Nothing {
        report(code, message, target)
        throw CompileAbort()
    }
}
