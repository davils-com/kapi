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

import com.davils.kapi.spec.core.value.ExtensionName

/**
 * The extension keywords of documents that the generator reads.
 *
 * @since 1.0.0
 */
public object Keywords {
    /**
     * `x-kapi-name`: the Kotlin name of a schema, property, parameter, field or operation.
     *
     * @since 1.0.0
     */
    public val NAME: ExtensionName = ExtensionName("x-kapi-name")

    /**
     * `x-kapi-type`: a Kotlin type of the application that a schema stands for, with its serializer.
     *
     * @since 1.0.0
     */
    public val TYPE: ExtensionName = ExtensionName("x-kapi-type")

    /**
     * `x-kapi-ignore`: leaves a property, an operation or a schema of the components out of the generated code.
     *
     * A property whose schema is left out is left out as well; any other reference to such a schema is refused.
     *
     * @since 1.0.0
     */
    public val IGNORE: ExtensionName = ExtensionName("x-kapi-ignore")

    /**
     * `x-kapi-sensitive`: masks a property in the `toString` of its model, and a body in that of the result it is in.
     *
     * The mark holds on the schema itself, on the target of a `$ref`, in a member of `allOf`, in a choice with `null`
     * and on the items of a list or the values of a map.
     *
     * @since 1.0.0
     */
    public val SENSITIVE: ExtensionName = ExtensionName("x-kapi-sensitive")

    /**
     * `x-kapi-enum-names`: the names of the constants of an enumeration.
     *
     * @since 1.0.0
     */
    public val ENUM_NAMES: ExtensionName = ExtensionName("x-kapi-enum-names")

    /**
     * `x-enum-varnames`: the names of the constants of an enumeration, as other generators write them.
     *
     * @since 1.0.0
     */
    public val ENUM_NAMES_ALIAS: ExtensionName = ExtensionName("x-enum-varnames")

    /**
     * `x-kapi-group`: the client and the service an operation belongs to, instead of its first tag, or the
     * sender and the receiver of a webhook or a callback, instead of the one group of all webhooks or callbacks.
     *
     * @since 1.0.0
     */
    public val GROUP: ExtensionName = ExtensionName("x-kapi-group")

    /**
     * `x-kapi-idempotent`: whether an operation may be sent again, before what its method says; with `false` the
     * client sends even a `GET`, a `PUT` or a `DELETE` once.
     *
     * @since 1.0.0
     */
    public val IDEMPOTENT: ExtensionName = ExtensionName("x-kapi-idempotent")

    /**
     * `x-kapi-timeout`: the timeouts of the calls of an operation.
     *
     * On a path they are those of its operations; an operation that declares some of `request`, `connect` and `socket`
     * replaces these and keeps the others of its path.
     *
     * @since 1.0.0
     */
    public val TIMEOUT: ExtensionName = ExtensionName("x-kapi-timeout")

    /**
     * `x-kapi-pagination`: how the pages of an operation follow each other.
     *
     * @since 1.0.0
     */
    public val PAGINATION: ExtensionName = ExtensionName("x-kapi-pagination")

    /**
     * `x-kapi-tri-state`: a body that tells an absent property from a null one, for merge patches of RFC 7396.
     *
     * The distinction reaches every property of the body and of the objects nested in it, also below
     * `additionalProperties`, where an entry of `null` is one to remove. A list is replaced as a whole, so its items
     * stay the ordinary models, and so is a type that `x-kapi-type` names. A choice between several schemas and a model
     * of another document have no patch shape and are refused with `codegen.operation.unsupported`.
     *
     * @since 1.0.0
     */
    public val TRI_STATE: ExtensionName = ExtensionName("x-kapi-tri-state")

    /**
     * `x-kapi-stream`: reads a response as records, events or bytes.
     *
     * @since 1.0.0
     */
    public val STREAM: ExtensionName = ExtensionName("x-kapi-stream")

    /**
     * `x-kapi-upgrade`: the protocol an operation switches the connection to.
     *
     * @since 1.0.0
     */
    public val UPGRADE: ExtensionName = ExtensionName("x-kapi-upgrade")

    /**
     * `x-kapi-rate-limit`: how many requests one caller, principal or address may send to an operation per period,
     * which the generated server enforces in addition to the rate limit of the server. It belongs to an operation of
     * OpenAPI; an AsyncAPI document that names it is refused, because the handshake of a WebSocket is not counted.
     *
     * @since 1.2.0
     */
    public val RATE_LIMIT: ExtensionName = ExtensionName("x-kapi-rate-limit")

    /**
     * `x-kapi-criticality`: how important the requests of an operation are when a server cannot serve all of them, one
     * of `critical-plus`, `critical`, `sheddable-plus` and `sheddable`; the generated server and client carry it as
     * `Operation.criticality` and `Call.criticality`. Once a document declares it on one operation, an operation that
     * streams without it is reported with a warning.
     *
     * @since 1.3.0
     */
    public val CRITICALITY: ExtensionName = ExtensionName("x-kapi-criticality")

    /**
     * `x-kapi-mcp`: whether an operation becomes a tool or a resource of the Model Context Protocol, and how a model
     * sees it, for the artifact `Tools`.
     *
     * `true` and `false` decide it, a text also names the tool, and a mapping takes any of:
     *
     * - `name`, `title` and `description`, before the operation id, the summary and the description of the operation.
     * - `as`: `tool` or `resource`; a resource is a `GET` with a `uri`, a template that names its required arguments.
     * - `hints`: `readOnly`, `destructive`, `idempotent` and `openWorld`, before what the method says.
     * - `approval`: with `true` every call needs an approval, whatever the policy of the application.
     * - `fixed`: values by the names of their arguments, which are sent without the model seeing or changing them.
     * - `hidden`: the names of optional arguments the model does not see.
     *
     * @since 2.3.0
     */
    public val TOOL: ExtensionName = ExtensionName("x-kapi-mcp")

    /**
     * Every extension keyword the generator reads.
     *
     * @since 1.0.0
     */
    public val all: List<ExtensionName> = listOf(
        NAME,
        TYPE,
        IGNORE,
        SENSITIVE,
        ENUM_NAMES,
        ENUM_NAMES_ALIAS,
        GROUP,
        IDEMPOTENT,
        TIMEOUT,
        PAGINATION,
        TRI_STATE,
        STREAM,
        UPGRADE,
        RATE_LIMIT,
        CRITICALITY,
        TOOL,
    )
}
