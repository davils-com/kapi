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

package com.davils.kapi.spec.openapi.read.reference

import com.davils.kaml.core.node.YamlNode
import com.davils.kaml.core.node.string
import com.davils.kaml.core.node.withEntries
import com.davils.kapi.spec.core.diagnostic.DocumentUri
import com.davils.kapi.spec.core.model.Reference
import com.davils.kapi.spec.core.model.Target
import com.davils.kapi.spec.core.model.UriResolution
import com.davils.kapi.spec.openapi.DiagnosticCodes
import com.davils.kapi.spec.openapi.VersionFamily
import com.davils.kapi.spec.openapi.read.Cursor
import com.davils.kapi.spec.openapi.read.Entry
import com.davils.kapi.spec.openapi.read.shape.Keys
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.uri.UriReference
import com.davils.kore.core.validation.violation.ViolationCode

private const val WRAPPING: String = "; it holds beside allOf with the reference as its only member"

internal object References {
    private val overrides: Set<String> = setOf(Keys.SUMMARY, Keys.DESCRIPTION)

    private val applied: Set<String> = setOf(
        Keys.NULLABLE,
        Keys.READ_ONLY,
        Keys.WRITE_ONLY,
        "x-kapi-sensitive",
        "x-kapi-ignore",
    )

    fun isReference(cursor: Cursor): Boolean = cursor.entries().any { entry -> entry.key == Keys.REFERENCE }

    fun strict(cursor: Cursor, kind: ReferenceKind): Reference? {
        siblingsOf(cursor).forEach { entry -> ignore(entry, hint = "") }
        return read(cursor, kind)
    }

    fun alone(cursor: Cursor): Cursor {
        val isStrict = !cursor.scope.family.isAtLeast(VersionFamily.V31)
        val mapping = (cursor.node as? YamlNode.Mapping)?.takeIf { isStrict && isReference(cursor) } ?: return cursor
        val [kept, ignored] = siblingsOf(cursor).partition { entry -> entry.key in applied }
        kept.forEach { entry ->
            val message = "${entry.key} stands beside a reference, where OpenAPI 3.0 ignores it, and is applied anyway"
            entry.report(DiagnosticCodes.REFERENCE_SIBLING, message)
        }
        ignored.forEach { entry -> ignore(entry, WRAPPING) }
        val names = applied + Keys.REFERENCE
        return cursor.with(mapping.withEntries(mapping.entries.filter { entry -> entry.key.string() in names }))
    }

    fun named(from: Cursor, text: String, kind: ReferenceKind): Reference? {
        val [written, target] = target(from, text) ?: return null
        val reference = Reference(
            text = written,
            target = target,
            summary = null,
            description = null,
            location = from.location,
        )
        from.scope.references.request(PendingReference(reference, kind, from))
        return reference
    }

    fun read(cursor: Cursor, kind: ReferenceKind): Reference? {
        val entries = cursor.entries()
        val entry = entries.first { candidate -> candidate.key == Keys.REFERENCE }
        val text = entry.value.text
        if (text == null) entry.value.report(DiagnosticCodes.REFERENCE_SYNTAX, "A reference must be a string")
        val target = text?.let { written -> target(entry.value, written) }
        val reference = target?.let { found -> reference(cursor, entries, found) }
        reference?.let { found -> cursor.scope.references.request(PendingReference(found, kind, entry.value)) }
        return reference
    }

    private fun reference(cursor: Cursor, entries: List<Entry>, target: Pair<String, Target>) = Reference(
        text = target.first,
        target = target.second,
        summary = override(cursor, entries, Keys.SUMMARY),
        description = override(cursor, entries, Keys.DESCRIPTION),
        location = cursor.location,
    )

    private fun target(written: Cursor, text: String): Pair<String, Target>? {
        val scope = written.scope
        val base = scope.baseOf(written.document.uri)
        written.scope.budget.spend(text.length.toLong())
        val uri = UriResolution.parse(text)
        val inner = uri?.let { parsed -> written.base?.target(parsed) }
        val resolved = inner ?: uri?.let { parsed -> UriResolution.target(base, parsed) }
        if (uri != null && inner == null && resolved != null) audit(written, uri, resolved)
        val target = resolved?.let { found -> Target(scope.retrievalOf(found.document), found.pointer) }
        if (target == null) {
            val message = "'$text' names no document and JSON pointer the reader can follow"
            written.report(codeOf(base, uri), message)
        }
        return target?.let { found -> text to found }
    }

    private fun audit(written: Cursor, uri: UriReference, resolved: Target) {
        val base = written.base?.takeUnless { schema -> schema.agreesWith(resolved.document, uri) } ?: return
        val message = "'$uri' stands in a schema with the ${Keys.SCHEMA_ID} '${base.id}', which JSON Schema resolves " +
            "it against; it is resolved against the document"
        written.report(DiagnosticCodes.REFERENCE_BASE, message)
    }

    private fun codeOf(base: DocumentUri, uri: UriReference?): ViolationCode {
        val failures = listOf(
            DiagnosticCodes.REFERENCE_SYNTAX to (uri == null),
            DiagnosticCodes.REFERENCE_POINTER to (uri?.let(UriResolution::pointerOf) == null),
            DiagnosticCodes.REFERENCE_NO_BASE to (uri?.let { UriResolution.documentOf(base, it) } == null),
        )
        return failures.first { [_, isFailed] -> isFailed }.first
    }

    private fun override(cursor: Cursor, entries: List<Entry>, name: String): String? {
        val entry = entries.firstOrNull { candidate -> candidate.key == name }
        val text = entry?.run { value.text }
        return text.takeIf { cursor.scope.family.isAtLeast(VersionFamily.V31) }
    }

    private fun siblingsOf(cursor: Cursor): List<Entry> {
        val overriding = overrides.takeIf { cursor.scope.family.isAtLeast(VersionFamily.V31) }
        val allowed = overriding.orEmpty() + Keys.REFERENCE
        return cursor.named().filterNot { entry -> entry.key in allowed }
    }

    private fun ignore(entry: Entry, hint: String) {
        val message = "${entry.key} stands beside a reference and is ignored$hint"
        entry.report(DiagnosticCodes.REFERENCE_SIBLING, message)
    }
}
