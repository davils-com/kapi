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

import com.davils.kapi.runtime.server.internal.PathRoute
import com.davils.kapi.runtime.server.internal.PathTemplates
import com.davils.kapi.runtime.server.reply.Reply
import com.davils.kapi.runtime.server.request.Request
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.concurrency.Criticality
import com.davils.kore.core.text.SafeText

/**
 * An operation of an API that a server serves: its name, its method, its path template, its security and its
 * handler.
 *
 * The method is any token of RFC 9110 §9, kept exactly as written because methods are case-sensitive: the methods of
 * OpenAPI in upper case, `QUERY` and the arbitrary methods of the `additionalOperations` of OpenAPI 3.2, so `purge`
 * and `PURGE` are served as different methods. The path template starts with `/` and names its parameters in
 * braces, such as `/pets/{petId}` or `/files/{name}.{kind}`; a parameter name consists of letters, digits, `_`, `-` and
 * `.`, two parameters have a text between them, and no segment in the middle is empty. A parameter takes at least one
 * character and never more than its segment, so no name can smuggle a routing wildcard of Ktor into the template. The
 * security lists the alternatives of OpenAPI 3.2 §4.26: an
 * empty list asks for nothing, and an empty alternative lets a caller in without credentials. A delivery is a webhook
 * or a callback the server receives, which is verified by the
 * [com.davils.kapi.runtime.server.webhook.DeliveryVerifier] of the server before it is authorized.
 *
 * The handler is code of the application: it runs contained, and whatever it throws becomes a problem with status 500
 * that reveals nothing of the failure. An operation is immutable.
 *
 * @property name the `operationId`, which names the operation in telemetry.
 * @property method the method, such as `GET` or `QUERY`.
 * @property path the path template, such as `/pets/{petId}`.
 * @param security the alternatives of security requirements, in order.
 * @property isDelivery whether the operation receives a webhook or a callback.
 * @property rateLimit the rate limit of the operation, which applies in addition to the rate limit of the server, or
 * `null` for none; since 1.2.0.
 * @property criticality how important the requests of the operation are when the server cannot serve all of them, as
 * the document declares it with `x-kapi-criticality`, or `null` when it declares none; an
 * [com.davils.kapi.runtime.server.admission.OperationAdmission] reads it, and a caller cannot change it; since 1.3.0.
 * @property isStreaming whether a reply of the operation holds the connection open beyond the handler, such as
 * server-sent events, a stream of records or bytes, or a switch to another protocol, so that an admission can keep
 * such requests apart from short ones; its requests take a place of
 * [ServerLimits.maxConcurrentStreams][com.davils.kapi.runtime.server.ServerLimits.maxConcurrentStreams] before the
 * handler runs; since 1.3.0.
 * @property handler answers a request that passed the checks of the server.
 * @throws IllegalArgumentException if [name] is blank, [method] is no token, or [path] is no path
 * template.
 * @since 1.0.0
 */
public class Operation(
    public val name: String,
    public val method: String,
    public val path: String,
    security: List<List<SchemeUse>> = emptyList(),
    public val isDelivery: Boolean = false,
    public val rateLimit: OperationRateLimit? = null,
    public val criticality: Criticality? = null,
    public val isStreaming: Boolean = false,
    public val handler: suspend (Request) -> Reply,
) {
    /**
     * The alternatives of security requirements, in order.
     *
     * @since 1.0.0
     */
    public val security: List<List<SchemeUse>> = security.map(List<SchemeUse>::toList)

    init {
        require(name.isNotBlank()) { "An operation has a name" }
        require(PathTemplates.isMethod(method)) { "The method of an operation is a token" }
        require(PathTemplates.isTemplate(path)) { "The path of an operation is a template such as /pets/{petId}" }
    }

    internal val route: PathRoute = PathTemplates.parse(path)

    internal var resourceMetadata: String? = null
        private set

    /**
     * Creates an operation without a criticality and not streaming; kept for code compiled against kapi 1.2.
     *
     * @param name the `operationId`.
     * @param method the method.
     * @param path the path template.
     * @param security the alternatives of security requirements, in order.
     * @param isDelivery whether the operation receives a webhook or a callback.
     * @param rateLimit the rate limit of the operation, or `null` for none.
     * @param handler answers a request that passed the checks of the server.
     * @throws IllegalArgumentException if [name] is blank, [method] is no token, or [path] is no path template.
     * @since 1.2.0
     */
    @Deprecated(
        message = "Kept for binary compatibility; use the constructor with a criticality",
        replaceWith = ReplaceWith(
            "Operation(name, method, path, security, isDelivery, rateLimit, null, false, handler)",
        ),
        level = DeprecationLevel.HIDDEN,
    )
    public constructor(
        name: String,
        method: String,
        path: String,
        security: List<List<SchemeUse>> = emptyList(),
        isDelivery: Boolean = false,
        rateLimit: OperationRateLimit? = null,
        handler: suspend (Request) -> Reply,
    ) : this(
        name = name,
        method = method,
        path = path,
        security = security,
        isDelivery = isDelivery,
        rateLimit = rateLimit,
        criticality = null,
        isStreaming = false,
        handler = handler,
    )

    /**
     * Creates an operation without a rate limit of its own; kept for code compiled against kapi 1.1.
     *
     * @param name the `operationId`.
     * @param method the method.
     * @param path the path template.
     * @param security the alternatives of security requirements, in order.
     * @param isDelivery whether the operation receives a webhook or a callback.
     * @param handler answers a request that passed the checks of the server.
     * @throws IllegalArgumentException if [name] is blank, [method] is no token, or [path] is no path template.
     * @since 1.0.0
     */
    @Deprecated(
        message = "Kept for binary compatibility; use the constructor with a rate limit",
        replaceWith = ReplaceWith("Operation(name, method, path, security, isDelivery, null, null, false, handler)"),
        level = DeprecationLevel.HIDDEN,
    )
    public constructor(
        name: String,
        method: String,
        path: String,
        security: List<List<SchemeUse>> = emptyList(),
        isDelivery: Boolean = false,
        handler: suspend (Request) -> Reply,
    ) : this(
        name = name,
        method = method,
        path = path,
        security = security,
        isDelivery = isDelivery,
        rateLimit = null,
        criticality = null,
        isStreaming = false,
        handler = handler,
    )

    /**
     * Returns the same operation, which tells a client without a sufficient token where to learn how to get one.
     *
     * A refusal by a scheme that reads a bearer token then names the document of RFC 9728 as `resource_metadata` in
     * `WWW-Authenticate`, and with `401 Unauthorized` also the scopes the operation demands.
     *
     * @param url the absolute URL of the metadata of the protected resource, such as
     * `https://api.example.com/.well-known/oauth-protected-resource`.
     * @return the operation.
     * @throws IllegalArgumentException if [url] is no absolute `https` or `http` URL.
     * @since 2.3.0
     */
    public fun withResourceMetadata(url: String): Operation {
        require(schemes.any(url::startsWith) && url.all(::isUrlChar)) {
            "The metadata of a protected resource has an absolute URL"
        }
        val described = Operation(
            name = name,
            method = method,
            path = path,
            security = security,
            isDelivery = isDelivery,
            rateLimit = rateLimit,
            criticality = criticality,
            isStreaming = isStreaming,
            handler = handler,
        )
        described.resourceMetadata = url
        return described
    }

    @OptIn(DavilsInternal::class)
    override fun toString(): String = "Operation(${SafeText.text(name)}, $method ${SafeText.text(path)})"

    private companion object {
        val schemes: List<String> = listOf("https://", "http://")

        fun isUrlChar(char: Char): Boolean = char in '!'..'~' && char != '"' && char != '\\'
    }
}
