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
import com.davils.kaml.core.node.yamlScalar
import com.davils.kapi.spec.openapi.VersionFamily
import com.davils.kapi.spec.openapi.model.schema.Discriminator
import com.davils.kapi.spec.openapi.model.schema.FixedSchema
import com.davils.kapi.spec.openapi.model.schema.Schema
import com.davils.kapi.spec.openapi.model.schema.SchemaDefinition
import com.davils.kapi.spec.openapi.model.schema.Xml
import com.davils.kapi.spec.openapi.read.shape.Keys

internal class SchemaWriter(family: VersionFamily, private val info: InfoWriter) {
    private val isCurrent: Boolean = family.isAtLeast(VersionFamily.V32)

    private val keywords: SchemaKeywordWriter = SchemaKeywordWriter(family)

    private val writing = DeepRecursiveFunction<Schema, YamlNode> { schema -> node(schema) }

    fun schema(schema: Schema): YamlNode = writing(schema)

    private suspend fun DeepRecursiveScope<Schema, YamlNode>.node(schema: Schema): YamlNode = when (schema) {
        is FixedSchema -> yamlScalar(schema.isAccepting)
        is SchemaDefinition -> definition(schema)
    }

    private suspend fun DeepRecursiveScope<Schema, YamlNode>.definition(schema: SchemaDefinition): YamlNode {
        val out = Out()
        out[Keys.REFERENCE] = schema.reference?.text
        identity(out, schema)
        keywords.typing(out, schema)
        keywords.constraints(out, schema)
        structure(out, schema)
        composition(out, schema)
        annotations(out, schema)
        schema.unknownKeywords.forEach { [name, value] -> out.node(name, Nodes.of(value)) }
        return out.build(schema)
    }

    private suspend fun DeepRecursiveScope<Schema, YamlNode>.identity(out: Out, schema: SchemaDefinition) {
        out[Keys.SCHEMA_ID] = schema.id
        out[Keys.DIALECT] = schema.dialect
        out[Keys.ANCHOR] = schema.anchor
        out[Keys.DYNAMIC_ANCHOR] = schema.dynamicAnchor
        out[Keys.DYNAMIC_REFERENCE] = schema.dynamicReference
        out[Keys.COMMENT] = schema.comment
        out.map(Keys.DEFINITIONS, schema.definitions) { nested -> callRecursive(nested) }
        out[Keys.TITLE] = schema.title
        out[Keys.DESCRIPTION] = schema.description
    }

    private suspend fun DeepRecursiveScope<Schema, YamlNode>.structure(out: Out, schema: SchemaDefinition) {
        out.node(Keys.ITEMS, nested(schema.items))
        out.list(Keys.PREFIX_ITEMS, schema.prefixItems) { nested -> callRecursive(nested) }
        out.node(Keys.CONTAINS, nested(schema.contains))
        out.node(Keys.UNEVALUATED_ITEMS, nested(schema.unevaluatedItems))
        out.map(Keys.PROPERTIES, schema.properties) { nested -> callRecursive(nested) }
        out.map(Keys.PATTERN_PROPERTIES, schema.patternProperties) { nested -> callRecursive(nested) }
        out.node(Keys.ADDITIONAL_PROPERTIES, nested(schema.additionalProperties))
        out.node(Keys.PROPERTY_NAMES, nested(schema.propertyNames))
        out.map(Keys.DEPENDENT_SCHEMAS, schema.dependentSchemas) { nested -> callRecursive(nested) }
        out.node(Keys.UNEVALUATED_PROPERTIES, nested(schema.unevaluatedProperties))
    }

    private suspend fun DeepRecursiveScope<Schema, YamlNode>.composition(out: Out, schema: SchemaDefinition) {
        out.list(Keys.ALL_OF, schema.allOf) { nested -> callRecursive(nested) }
        out.list(Keys.ANY_OF, schema.anyOf) { nested -> callRecursive(nested) }
        out.list(Keys.ONE_OF, schema.oneOf) { nested -> callRecursive(nested) }
        out.node(Keys.NOT, nested(schema.not))
        out.node(Keys.IF, nested(schema.condition))
        out.node(Keys.THEN, nested(schema.consequence))
        out.node(Keys.ELSE, nested(schema.alternative))
        out.node(Keys.CONTENT_SCHEMA, nested(schema.contentSchema))
    }

    private suspend fun DeepRecursiveScope<Schema, YamlNode>.nested(schema: Schema?): YamlNode? {
        val present = schema ?: return null
        return callRecursive(present)
    }

    private fun annotations(out: Out, schema: SchemaDefinition) {
        out.node(Keys.DEFAULT, schema.default?.let(Nodes::of))
        out.flag(Keys.DEPRECATED, schema.isDeprecated)
        out.flag(Keys.READ_ONLY, schema.isReadOnly)
        out.flag(Keys.WRITE_ONLY, schema.isWriteOnly)
        out[Keys.CONTENT_ENCODING] = schema.contentEncoding
        out[Keys.CONTENT_MEDIA_TYPE] = schema.contentMediaType
        out.node(Keys.DISCRIMINATOR, schema.discriminator?.let(::discriminator))
        out.node(Keys.XML, schema.xml?.let(::xml))
        out.node(Keys.EXTERNAL_DOCS, schema.externalDocs?.let(info::externalDocs))
    }

    private fun discriminator(discriminator: Discriminator): YamlNode {
        val out = Out()
        out[Keys.PROPERTY_NAME] = discriminator.propertyName
        out.map(Keys.MAPPING, discriminator.mapping) { target -> yamlScalar(target) }
        out[Keys.DEFAULT_MAPPING] = discriminator.defaultMapping?.takeIf { isCurrent }
        return out.build(discriminator)
    }

    private fun xml(xml: Xml): YamlNode {
        val out = Out()
        out[Keys.NAME] = xml.name
        out[Keys.NAMESPACE] = xml.namespace
        out[Keys.PREFIX] = xml.prefix
        out.flag(Keys.ATTRIBUTE, xml.isAttribute)
        out.flag(Keys.WRAPPED, xml.isWrapped)
        out[Keys.NODE_TYPE] = xml.nodeType?.takeIf { isCurrent }?.keyword
        return out.build(xml)
    }
}
