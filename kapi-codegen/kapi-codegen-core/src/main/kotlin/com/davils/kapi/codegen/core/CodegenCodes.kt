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

package com.davils.kapi.codegen.core

import com.davils.kore.core.validation.violation.ViolationCode

/**
 * The codes of the diagnostics of the generator, each under `codegen.`.
 *
 * @since 1.0.0
 */
public object CodegenCodes {
    /**
     * An extension keyword under `x-kapi-` that the generator does not know.
     *
     * @since 1.0.0
     */
    public val EXTENSION_UNKNOWN: ViolationCode = code("extension.unknown")

    /**
     * An extension keyword where it does not belong, such as a keyword of a schema on an operation.
     *
     * @since 1.0.0
     */
    public val EXTENSION_SITE: ViolationCode = code("extension.site")

    /**
     * An extension keyword whose value is not what the keyword takes.
     *
     * @since 1.0.0
     */
    public val EXTENSION_VALUE: ViolationCode = code("extension.value")

    /**
     * Two things of the document that become the same Kotlin name, or a name the generated code uses itself.
     *
     * @since 1.0.0
     */
    public val NAME_COLLISION: ViolationCode = code("name.collision")

    /**
     * A schema the generator has no faithful Kotlin for, refused instead of emitting something weaker.
     *
     * @since 1.0.0
     */
    public val SCHEMA_UNSUPPORTED: ViolationCode = code("schema.unsupported")

    /**
     * A keyword of a schema that the generated code does not check, such as a format it cannot assert.
     *
     * @since 1.0.0
     */
    public val SCHEMA_UNCHECKED: ViolationCode = code("schema.unchecked")

    /**
     * A reference the generator cannot follow to a model, such as one into another document without a catalog.
     *
     * @since 1.0.0
     */
    public val REFERENCE_UNSUPPORTED: ViolationCode = code("reference.unsupported")

    /**
     * An enumeration whose values cannot become constants, such as values of mixed types.
     *
     * @since 1.0.0
     */
    public val ENUM_VALUES: ViolationCode = code("enum.values")

    /**
     * A property the generated model leaves out, because the document asks for it.
     *
     * @since 1.0.0
     */
    public val PROPERTY_IGNORED: ViolationCode = code("property.ignored")

    /**
     * An operation, parameter, body or response the generator has no faithful Kotlin for.
     *
     * @since 1.0.0
     */
    public val OPERATION_UNSUPPORTED: ViolationCode = code("operation.unsupported")

    /**
     * An extension keyword the generator reads but does not act on yet.
     *
     * @since 1.0.0
     */
    public val EXTENSION_PENDING: ViolationCode = code("extension.pending")

    /**
     * A header parameter the generated client sets itself, such as `Accept`, which gets no parameter.
     *
     * @since 1.0.0
     */
    public val PARAMETER_RESERVED_HEADER: ViolationCode = code("parameter.reserved-header")

    /**
     * An `x-kapi-pagination` that does not fit the parameters or the response of its operation.
     *
     * @since 1.0.0
     */
    public val PAGINATION_INVALID: ViolationCode = code("pagination.invalid")

    /**
     * A model for which no sample satisfies the rules of its schema.
     *
     * @since 1.0.0
     */
    public val SAMPLE_UNAVAILABLE: ViolationCode = code("sample.unavailable")

    /**
     * An operation whose mock is left to a subclass, because none of its responses has a sample.
     *
     * @since 1.0.0
     */
    public val MOCK_UNANSWERED: ViolationCode = code("mock.unanswered")

    /**
     * A body of XML whose schema has no faithful mapping to XML, such as an attribute, a wrapped array, a namespace, a
     * map or a free-form value, refused instead of written in a shape the document does not describe.
     *
     * @since 1.2.0
     */
    public val XML_UNSUPPORTED: ViolationCode = code("xml.unsupported")

    /**
     * An operation that streams, such as one that answers with server-sent events, records or bytes or switches the
     * protocol, without an `x-kapi-criticality` in a document that declares it on another operation; a warning, since
     * an admission that keeps streaming requests apart from short ones needs no criticality to do so.
     *
     * @since 1.3.0
     */
    public val CRITICALITY_MISSING: ViolationCode = code("criticality.missing")

    /**
     * A role demanded of a scheme of type `apiKey`; a warning, since an API key carries no roles and the generated
     * server authorizes every known key, so the operation has to check the role of the caller itself.
     *
     * @since 2.1.0
     */
    public val ROLE_UNENFORCED: ViolationCode = code("security.role-unenforced")

    /**
     * Something a schema allows that the generated classes leave out, such as additional properties next to declared
     * ones, or a schema with a discriminator itself among the schemas that extend it; a warning.
     *
     * @since 2.1.0
     */
    public val SCHEMA_OMITTED: ViolationCode = code("schema.omitted")

    /**
     * A media type of a body or a response that the generated code leaves out, because it implements one; a warning.
     *
     * @since 2.1.0
     */
    public val MEDIA_TYPE_OMITTED: ViolationCode = code("media-type.omitted")

    /**
     * A query parameter that may be empty by `allowEmptyValue`, which the generated server refuses, because an empty
     * text is no value of its type; a warning.
     *
     * @since 2.1.0
     */
    public val PARAMETER_EMPTY_VALUE: ViolationCode = code("parameter.empty-value")

    /**
     * An operation or a path with `servers` of its own, which the generated client calls at the one address it is given
     * as every other operation; a warning.
     *
     * @since 2.1.0
     */
    public val OPERATION_SERVER: ViolationCode = code("operation.server")

    /**
     * A document the server cannot carry faithfully as one of its own, such as one with a dynamic reference, when the
     * artifact `Document` asks for it.
     *
     * @since 2.2.0
     */
    public val DOCUMENT_UNSUPPORTED: ViolationCode = code("document.unsupported")

    /**
     * An operation marked with `x-kapi-mcp` that cannot be a tool, such as one that streams its answer.
     *
     * @since 2.3.0
     */
    public val TOOL_UNSUPPORTED: ViolationCode = code("tool.unsupported")

    /**
     * An operation the options select that cannot be a tool and is left out, or a document without any tool; a warning.
     *
     * @since 2.3.0
     */
    public val TOOL_OMITTED: ViolationCode = code("tool.omitted")

    /**
     * A tool without a description, by which a model decides when to use it; a warning.
     *
     * @since 2.3.0
     */
    public val TOOL_DESCRIPTION: ViolationCode = code("tool.description")

    /**
     * A tool whose answer holds a value marked with `x-kapi-sensitive`, which a model then sees; a warning.
     *
     * @since 2.3.0
     */
    public val TOOL_SENSITIVE: ViolationCode = code("tool.sensitive")

    /**
     * An argument of a tool with a name some models refuse; a warning.
     *
     * @since 2.3.0
     */
    public val TOOL_ARGUMENT: ViolationCode = code("tool.argument")

    /**
     * A tool that says nothing about its result, because the schema of it is too large; a warning.
     *
     * @since 2.3.0
     */
    public val TOOL_OUTPUT: ViolationCode = code("tool.output")

    /**
     * Every code of the generator; codes are stable API.
     *
     * @since 1.0.0
     */
    public val all: List<ViolationCode> = listOf(
        EXTENSION_UNKNOWN,
        EXTENSION_SITE,
        EXTENSION_VALUE,
        NAME_COLLISION,
        SCHEMA_UNSUPPORTED,
        SCHEMA_UNCHECKED,
        REFERENCE_UNSUPPORTED,
        ENUM_VALUES,
        PROPERTY_IGNORED,
        OPERATION_UNSUPPORTED,
        EXTENSION_PENDING,
        PARAMETER_RESERVED_HEADER,
        PAGINATION_INVALID,
        SAMPLE_UNAVAILABLE,
        MOCK_UNANSWERED,
        XML_UNSUPPORTED,
        CRITICALITY_MISSING,
        ROLE_UNENFORCED,
        SCHEMA_OMITTED,
        MEDIA_TYPE_OMITTED,
        PARAMETER_EMPTY_VALUE,
        OPERATION_SERVER,
        DOCUMENT_UNSUPPORTED,
        TOOL_UNSUPPORTED,
        TOOL_OMITTED,
        TOOL_DESCRIPTION,
        TOOL_SENSITIVE,
        TOOL_ARGUMENT,
        TOOL_OUTPUT,
    )

    private fun code(name: String): ViolationCode = ViolationCode("codegen.$name")
}
