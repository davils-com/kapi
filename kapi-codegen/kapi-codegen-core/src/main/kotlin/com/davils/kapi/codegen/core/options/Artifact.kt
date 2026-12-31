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

package com.davils.kapi.codegen.core.options

/**
 * What a generation emits.
 *
 * @since 1.0.0
 */
public enum class Artifact {
    /**
     * The models of the schemas, common Kotlin with kotlinx.serialization.
     *
     * @since 1.0.0
     */
    Models,

    /**
     * A client per group of operations on the client runtime, common Kotlin.
     *
     * @since 1.0.0
     */
    Client,

    /**
     * Routes and a service per group of operations on the server runtime, for the JVM and Kotlin/Native.
     *
     * @since 1.0.0
     */
    Server,

    /**
     * Services that answer every operation with samples of its documented success, for the JVM and Kotlin/Native.
     *
     * @since 1.0.0
     */
    Mocks,

    /**
     * Clients that deliver the webhooks and callbacks of the document, common Kotlin.
     *
     * @since 1.0.0
     */
    Senders,

    /**
     * Routes that receive the webhooks and callbacks of the document, for the JVM and Kotlin/Native.
     *
     * @since 1.0.0
     */
    Receivers,

    /**
     * The document itself, which the routes of [Server] then offer at runtime as `Routes.document`, for an
     * application that serves its own description; needs [Server], and only OpenAPI has it.
     *
     * One internal object beside the routes holds what the generated operations need of the document, in JSON and
     * without what is not meant for callers: `servers`, `webhooks`, `links`, every extension, comments and the
     * addresses of files. A document split over files becomes one. Everything else is published as it is written.
     *
     * @since 2.2.0
     */
    Document,

    /**
     * Tools of the Model Context Protocol, one per operation [ToolSelection] and the keyword `x-kapi-mcp` choose, as
     * descriptions that `kapi-mcp-operation` turns into calls; common Kotlin, needs no other artifact, and only
     * OpenAPI has it.
     *
     * @since 2.3.0
     */
    Tools,
}
