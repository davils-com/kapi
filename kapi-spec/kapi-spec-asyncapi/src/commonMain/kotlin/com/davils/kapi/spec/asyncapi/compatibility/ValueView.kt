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

import com.davils.kapi.spec.asyncapi.model.schema.Schema
import com.davils.kapi.spec.asyncapi.model.schema.SchemaFormat
import com.davils.kapi.spec.core.collection.associateKeyed
import com.davils.kapi.spec.core.collection.frozenSet
import com.davils.kapi.spec.core.compatibility.FixedSchemaView
import com.davils.kapi.spec.core.compatibility.SchemaView
import com.davils.kapi.spec.core.diagnostic.Location
import com.davils.kapi.spec.core.model.UriResolution
import com.davils.kapi.spec.core.value.NumberValue
import com.davils.kapi.spec.core.value.Value
import com.davils.kore.core.annotation.DavilsInternal

private const val REFERENCE: String = $$"$ref"

private const val DISCRIMINATOR: String = "discriminator"

private const val NULL: String = "null"

private const val MINIMUM: String = "minimum"

private const val MAXIMUM: String = "maximum"

private const val EXCLUSIVE_MINIMUM: String = "exclusiveMinimum"

private const val EXCLUSIVE_MAXIMUM: String = "exclusiveMaximum"

private val interpreted: Set<SchemaFormat> = setOf(SchemaFormat.AsyncApi, SchemaFormat.JsonSchema, SchemaFormat.OpenApi)

private val conditional: List<String> = listOf(
    "not",
    "if",
    "then",
    "else",
    "contains",
    "propertyNames",
    "unevaluatedItems",
    "unevaluatedProperties",
    "contentSchema",
)

private val nesting: List<String> = listOf("patternProperties", "dependencies", "dependentSchemas")

private val unjudged: List<String> = listOf("minContains", "maxContains", $$"$dynamicRef", $$"$dynamicAnchor", "xml")

internal class ValueView(
    private val mapping: Value.Mapping,
    private val side: Side,
    private val schemaFormat: SchemaFormat,
) : SchemaView() {
    private val reference: String? = text(REFERENCE)

    private val resolved: Schema? by lazy { schemaOf(reference) }

    override val location: Location? get() = mapping.location

    override val target: SchemaView? get() = resolved?.let { schema -> of(schema, side) }

    override val isUnresolved: Boolean get() = reference != null && resolved == null

    override val isAccepting: Boolean? get() = null

    override val opaque: Value? get() = null

    override val types: Set<String>?
        get() {
            val written = mapping["type"]
            val types = textsOf(written) ?: return null
            val nullable = NULL.takeIf { schemaFormat == SchemaFormat.OpenApi && flag("nullable") }
            return (types + listOfNotNull(nullable)).frozenSet()
        }

    override val format: String? get() = text("format")

    override val pattern: String? get() = text("pattern")

    override val enumeration: List<Value>? get() = (mapping["enum"] as? Value.Sequence)?.items

    override val constant: Value? get() = mapping["const"]

    override val minLength: NumberValue? get() = number("minLength")

    override val maxLength: NumberValue? get() = number("maxLength")

    override val minimum: NumberValue?
        get() = number(EXCLUSIVE_MINIMUM).takeIf { hasTighterMinimum() } ?: number(MINIMUM)

    override val isMinimumExclusive: Boolean get() = hasTighterMinimum() || flag(EXCLUSIVE_MINIMUM)

    override val maximum: NumberValue?
        get() = number(EXCLUSIVE_MAXIMUM).takeIf { hasTighterMaximum() } ?: number(MAXIMUM)

    override val isMaximumExclusive: Boolean get() = hasTighterMaximum() || flag(EXCLUSIVE_MAXIMUM)

    override val multipleOf: NumberValue? get() = number("multipleOf")

    override val minItems: NumberValue? get() = number("minItems")

    override val maxItems: NumberValue? get() = number("maxItems")

    override val hasUniqueItems: Boolean get() = flag("uniqueItems")

    override val minProperties: NumberValue? get() = number("minProperties")

    override val maxProperties: NumberValue? get() = number("maxProperties")

    override val properties: Map<String, SchemaView> by lazy {
        entriesOf("properties").associateKeyed { [name, value] -> name to nested(value) }
    }

    override val required: List<String> get() = textsOf(mapping["required"]).orEmpty()

    override val dependentRequired: Map<String, List<String>> by lazy {
        val written = entriesOf("dependencies") + entriesOf("dependentRequired")
        val listed = written.filter { [_, value] -> value is Value.Sequence }
        listed.associateKeyed { [name, value] -> name to textsOf(value).orEmpty() }
    }

    override val additionalProperties: SchemaView? get() = mapping["additionalProperties"]?.let(::nested)

    override val items: SchemaView?
        get() {
            val written = mapping["items"]
            return written?.takeIf { value -> value !is Value.Sequence }?.let(::nested)
        }

    override val allOf: List<SchemaView> get() = list("allOf")

    override val anyOf: List<SchemaView> get() = list("anyOf")

    override val oneOf: List<SchemaView> get() = list("oneOf")

    override val discriminator: String?
        get() {
            val written = mapping[DISCRIMINATOR] as? Value.Mapping
            val property = written?.get("propertyName") as? Value.Text
            return text(DISCRIMINATOR) ?: property?.value
        }

    override val subtypes: Map<String, SchemaView> by lazy { subtypesOf() }

    override val conditions: Map<String, SchemaView> by lazy {
        val single = conditional.mapNotNull { keyword -> mapping[keyword]?.let { value -> keyword to value } }
        val named = nesting.flatMap { keyword -> entriesOf(keyword).map { [name, value] -> "$keyword/$name" to value } }
        val schemas = named.filterNot { [_, value] -> value is Value.Sequence }
        (single + schemas + tuple()).associateKeyed { [keyword, value] -> keyword to nested(value) }
    }

    override val details: Map<String, Any>
        get() {
            val written = unjudged.mapNotNull { keyword -> mapping[keyword]?.let { value -> keyword to value } }
            return written.associateKeyed { pair -> pair }
        }

    override val isDeprecated: Boolean get() = flag("deprecated")

    override val isReadOnly: Boolean get() = flag("readOnly")

    override val isWriteOnly: Boolean get() = flag("writeOnly")

    private fun tuple(): List<Pair<String, Value>> {
        val items = (mapping["items"] as? Value.Sequence)?.items.orEmpty()
        val prefix = (mapping["prefixItems"] as? Value.Sequence)?.items.orEmpty()
        val rest = mapping["additionalItems"]?.takeIf { items.isNotEmpty() }
        val numbered = (items + prefix).mapIndexed { index, value -> "items/$index" to value }
        return numbered + listOfNotNull(rest?.let { value -> "additionalItems" to value })
    }

    private fun subtypesOf(): Map<String, SchemaView> {
        if (discriminator == null) return emptyMap()
        val written = (mapping[DISCRIMINATOR] as? Value.Mapping)?.get("mapping") as? Value.Mapping
        val entries = written?.entries.orEmpty()
        val mapped = entries.entries.mapNotNull { [value, text] ->
            schemaOf((text as? Value.Text)?.value)?.let { schema -> value to of(schema, side) }
        }
        return side.subtypes.of(view = this, mapped = mapped.associateKeyed { pair -> pair })
    }

    private fun schemaOf(text: String?): Schema? {
        val base = mapping.location?.document
        val uri = text?.let(UriResolution::parse)
        if (base == null || uri == null) return null
        return UriResolution.target(base, uri)?.let(side.document.targets::get) as? Schema
    }

    private fun hasTighterMinimum(): Boolean {
        val exclusive = number(EXCLUSIVE_MINIMUM) ?: return false
        return number(MINIMUM)?.let { inclusive -> exclusive >= inclusive } ?: true
    }

    private fun hasTighterMaximum(): Boolean {
        val exclusive = number(EXCLUSIVE_MAXIMUM) ?: return false
        return number(MAXIMUM)?.let { inclusive -> exclusive <= inclusive } ?: true
    }

    private fun entriesOf(name: String): List<Map.Entry<String, Value>> {
        val written = mapping[name] as? Value.Mapping
        val entries = written?.entries.orEmpty()
        return entries.entries.toList()
    }

    private fun nested(value: Value): SchemaView = viewOf(value = value, side = side, format = schemaFormat)

    private fun list(name: String): List<SchemaView> {
        val written = (mapping[name] as? Value.Sequence)?.items
        return written.orEmpty().map(::nested)
    }

    private fun text(name: String): String? = (mapping[name] as? Value.Text)?.value

    private fun number(name: String): NumberValue? = (mapping[name] as? Value.Number)?.value

    private fun flag(name: String): Boolean = (mapping[name] as? Value.Flag)?.isTrue == true

    private fun textsOf(value: Value?): List<String>? {
        val items = (value as? Value.Sequence)?.items ?: listOfNotNull(value)
        val texts = items.filterIsInstance<Value.Text>()
        return texts.map(Value.Text::value).takeIf { value != null }
    }

    companion object {
        fun of(schema: Schema, side: Side): SchemaView {
            val isRead = schema.format in interpreted
            if (!isRead) return OpaqueView(location = schema.location, value = schema.definition)
            return viewOf(value = schema.definition, side = side, format = schema.format)
        }

        fun viewOf(value: Value, side: Side, format: SchemaFormat): SchemaView = when (value) {
            is Value.Flag -> FixedSchemaView(location = value.location, isAccepting = value.isTrue)
            is Value.Mapping -> ValueView(mapping = value, side = side, schemaFormat = format)
            is Value.Null, is Value.Number, is Value.Text, is Value.Sequence -> opaqueOf(value)
        }

        private fun opaqueOf(value: Value): SchemaView = OpaqueView(location = value.location, value = value)
    }
}
