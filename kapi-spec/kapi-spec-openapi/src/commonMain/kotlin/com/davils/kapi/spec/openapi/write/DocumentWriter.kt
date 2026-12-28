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
import com.davils.kapi.spec.core.model.Element
import com.davils.kapi.spec.core.model.Referable
import com.davils.kapi.spec.openapi.Document
import com.davils.kapi.spec.openapi.VersionFamily
import com.davils.kapi.spec.openapi.model.component.Components
import com.davils.kapi.spec.openapi.model.content.Example
import com.davils.kapi.spec.openapi.model.content.Link
import com.davils.kapi.spec.openapi.model.content.MediaType
import com.davils.kapi.spec.openapi.model.content.RequestBody
import com.davils.kapi.spec.openapi.model.content.Response
import com.davils.kapi.spec.openapi.model.info.Tag
import com.davils.kapi.spec.openapi.model.parameter.Header
import com.davils.kapi.spec.openapi.model.parameter.Parameter
import com.davils.kapi.spec.openapi.model.path.Callback
import com.davils.kapi.spec.openapi.model.path.PathItem
import com.davils.kapi.spec.openapi.model.schema.Schema
import com.davils.kapi.spec.openapi.model.security.SecurityRequirement
import com.davils.kapi.spec.openapi.model.security.SecurityScheme
import com.davils.kapi.spec.openapi.read.reference.ReferenceKind
import com.davils.kapi.spec.openapi.read.shape.Keys

internal class DocumentWriter(target: Document, private val edition: Edition = CompleteEdition) {
    private val family: VersionFamily = target.version.family

    private val isCurrent: Boolean = family.isAtLeast(VersionFamily.V32)

    private val info: InfoWriter = InfoWriter(family, edition)

    private val security: SecurityWriter = SecurityWriter(family, edition)

    private val schemas: SchemaWriter = SchemaWriter(family, info, edition)

    private val content: ContentWriter = ContentWriter(schemas, target, edition)

    private val responses: ResponseWriter = ResponseWriter(
        content = content,
        info = info,
        family = family,
        edition = edition,
    )

    private val references: ReferenceWriter = ReferenceWriter(edition)

    private val paths: PathWriter = PathWriter(
        content = content,
        responses = responses,
        info = info,
        security = security,
        family = family,
        edition = edition,
    )

    fun document(document: Document): YamlNode {
        val out = Out(edition)
        out[Keys.OPENAPI] = document.version.literal
        out[Keys.SELF] = document.self?.takeIf { isCurrent }
        out.node(Keys.INFO, info.info(document.info))
        out[Keys.JSON_SCHEMA_DIALECT] = document.jsonSchemaDialect
        out.list(Keys.SERVERS, document.servers, info::server)
        out.node(Keys.PATHS, document.paths?.let(paths::paths))
        out.map(Keys.WEBHOOKS, document.webhooks, paths::pathItem)
        out.node(Keys.COMPONENTS, document.components?.let(::components))
        out.list(Keys.SECURITY, document.security, security::requirement)
        out.list(Keys.TAGS, document.tags, info::tag)
        out.node(Keys.EXTERNAL_DOCS, document.externalDocs?.let(info::externalDocs))
        return out.build(document)
    }

    fun head(document: Document, tags: List<Tag>): YamlNode {
        val out = Out(edition)
        out[Keys.OPENAPI] = document.version.literal
        out.node(Keys.INFO, info.info(document.info))
        out[Keys.JSON_SCHEMA_DIALECT] = document.jsonSchemaDialect
        out.list(Keys.TAGS, tags, info::tag)
        out.node(Keys.EXTERNAL_DOCS, document.externalDocs?.let(info::externalDocs))
        return out.build(document)
    }

    fun pathItem(item: PathItem): YamlNode = paths.pathItem(item)

    fun requirements(requirements: List<SecurityRequirement>): YamlNode =
        yamlSequence(requirements.map(security::requirement))

    fun component(kind: ReferenceKind, content: Referable<Element>): YamlNode =
        references.referable(content) { element -> element(kind, element) }

    private fun element(kind: ReferenceKind, element: Element): YamlNode = when (kind) {
        ReferenceKind.Schema -> schemas.schema(element as Schema)
        ReferenceKind.Response -> responses.response(element as Response)
        ReferenceKind.Parameter -> content.parameter(element as Parameter)
        ReferenceKind.Example -> content.example(element as Example)
        ReferenceKind.RequestBody -> content.requestBody(element as RequestBody)
        ReferenceKind.Header -> content.header(element as Header)
        ReferenceKind.SecurityScheme -> security.scheme(element as SecurityScheme)
        ReferenceKind.Link -> responses.link(element as Link)
        ReferenceKind.Callback -> paths.callback(element as Callback)
        ReferenceKind.PathItem -> paths.pathItem(element as PathItem)
        ReferenceKind.MediaType -> content.mediaType(element as MediaType)
    }

    private fun components(components: Components): YamlNode {
        val out = Out(edition)
        out.map(Keys.SCHEMAS, components.schemas, schemas::schema)
        out.map(Keys.RESPONSES, components.responses, references.referables(responses::response))
        val parameters = content.parameters(components.parameters)
        out.map(Keys.PARAMETERS, parameters, references.referables(content::parameter))
        out.map(Keys.EXAMPLES, components.examples, references.referables(content::example))
        out.map(Keys.REQUEST_BODIES, components.requestBodies, references.referables(content::requestBody))
        out.map(Keys.HEADERS, components.headers, references.referables(content::header))
        out.map(Keys.SECURITY_SCHEMES, components.securitySchemes, references.referables(security::scheme))
        out.map(Keys.LINKS, components.links, references.referables(responses::link))
        out.map(Keys.CALLBACKS, components.callbacks, references.referables(paths::callback))
        out.map(Keys.PATH_ITEMS, components.pathItems, paths::pathItem)
        val media = components.mediaTypes.takeIf { isCurrent }.orEmpty()
        out.map(Keys.MEDIA_TYPES, media, references.referables(content::mediaType))
        return out.build(components)
    }
}
