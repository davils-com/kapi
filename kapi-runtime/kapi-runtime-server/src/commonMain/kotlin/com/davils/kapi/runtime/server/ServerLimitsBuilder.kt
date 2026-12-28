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

package com.davils.kapi.runtime.server

import com.davils.kapi.runtime.core.FieldLimits
import com.davils.kapi.runtime.core.codec.multipart.MultipartLimits
import com.davils.kore.core.annotation.DavilsDsl
import com.davils.kore.core.dsl.ValidatingBuilder
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/**
 * Configures [ServerLimits]; every limit starts at its default.
 *
 * A builder is not thread-safe; the limits it builds are.
 *
 * @since 1.0.0
 */
@DavilsDsl
public class ServerLimitsBuilder internal constructor() : ValidatingBuilder<ServerLimits>() {
    private val own: MutableList<Pair<String, ServerLimitsBuilder.() -> Unit>> = mutableListOf()

    private var isNested: Boolean = false

    override val subject: String get() = "server limits"

    /**
     * See [ServerLimits.maxRequestBytes].
     *
     * @since 1.0.0
     */
    public var maxRequestBytes: Long = DEFAULT_REQUEST_BYTES
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * See [ServerLimits.maxUploadBytes].
     *
     * @since 1.0.0
     */
    public var maxUploadBytes: Long = DEFAULT_UPLOAD_BYTES
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * See [ServerLimits.maxDecompressedBytes].
     *
     * @since 1.0.0
     */
    public var maxDecompressedBytes: Long = DEFAULT_DECOMPRESSED_BYTES
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * See [ServerLimits.maxQueryLength].
     *
     * @since 1.0.0
     */
    public var maxQueryLength: Int = DEFAULT_QUERY_LENGTH
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * See [ServerLimits.maxQueryParameters].
     *
     * @since 1.0.0
     */
    public var maxQueryParameters: Int = DEFAULT_QUERY_PARAMETERS
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * See [ServerLimits.maxHeaders].
     *
     * @since 1.0.0
     */
    public var maxHeaders: Int = DEFAULT_HEADERS
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * See [ServerLimits.maxHeaderBytes].
     *
     * @since 1.0.0
     */
    public var maxHeaderBytes: Int = DEFAULT_HEADER_BYTES
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * See [ServerLimits.multipart].
     *
     * @since 1.0.0
     */
    public var multipart: MultipartLimits = MultipartLimits.Default
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * See [ServerLimits.fields].
     *
     * @since 1.0.0
     */
    public var fields: FieldLimits = FieldLimits.Default
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * See [ServerLimits.maxConcurrentRequests].
     *
     * @since 1.1.0
     */
    public var maxConcurrentRequests: Int = DEFAULT_CONCURRENT_REQUESTS
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * See [ServerLimits.maxConcurrentStreams]; 4,096 by default.
     *
     * @since 2.1.0
     */
    public var maxConcurrentStreams: Int = DEFAULT_CONCURRENT_STREAMS
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * See [ServerLimits.maxStreamIdle]; 5 minutes by default.
     *
     * @since 2.1.0
     */
    public var maxStreamIdle: Duration = DEFAULT_STREAM_IDLE
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * See [ServerLimits.maxBodyStall]; 20 seconds by default.
     *
     * @since 2.1.0
     */
    public var maxBodyStall: Duration = DEFAULT_BODY_STALL
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * See [ServerLimits.minBodyRate]; 500 bytes per second by default.
     *
     * @since 2.1.0
     */
    public var minBodyRate: Int = DEFAULT_BODY_RATE
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * Gives the operation [name] limits of its own, such as a larger upload.
     *
     * [configure] runs when the limits are built and starts with the limits of the server, wherever they are set, so
     * it names only what differs. A name no operation has is not noticed here, since a server mounts its operations
     * later; [ServerLimits.operations] holds the names for a check. A name that is given twice fails the build.
     *
     * @param name the name of the operation, its `operationId`.
     * @param configure configures the limits.
     * @throws IllegalArgumentException when [name] is blank.
     * @throws IllegalStateException when it is called within the limits of an operation, or after the limits were
     * built.
     * @since 2.2.0
     */
    public fun operation(name: String, configure: ServerLimitsBuilder.() -> Unit) {
        checkOpen()
        check(!isNested) { "An operation has no operations of its own" }
        require(name.isNotBlank()) { "The name of an operation must not be blank" }
        own += name to configure
    }

    internal fun operations(): Map<String, ServerLimits> {
        val limits = mutableMapOf<String, ServerLimits>()
        own.forEach { [name, configure] ->
            val builder = ServerLimitsBuilder()
            builder.isNested = true
            builder.startWith(this)
            collect(
                target = limits,
                key = name,
                builder = builder,
                property = ServerLimits::operations,
                block = configure,
            )
        }
        return limits.toMap()
    }

    private fun startWith(server: ServerLimitsBuilder) {
        maxRequestBytes = server.maxRequestBytes
        maxUploadBytes = server.maxUploadBytes
        maxDecompressedBytes = server.maxDecompressedBytes
        maxQueryLength = server.maxQueryLength
        maxQueryParameters = server.maxQueryParameters
        maxHeaders = server.maxHeaders
        maxHeaderBytes = server.maxHeaderBytes
        multipart = server.multipart
        fields = server.fields
        maxConcurrentRequests = server.maxConcurrentRequests
        maxConcurrentStreams = server.maxConcurrentStreams
        maxStreamIdle = server.maxStreamIdle
        maxBodyStall = server.maxBodyStall
        minBodyRate = server.minBodyRate
    }

    override fun assemble(): ServerLimits = ServerLimits(this)

    private companion object {
        const val DEFAULT_REQUEST_BYTES: Long = 4L * 1_024 * 1_024
        const val DEFAULT_UPLOAD_BYTES: Long = 64L * 1_024 * 1_024
        const val DEFAULT_DECOMPRESSED_BYTES: Long = 16L * 1_024 * 1_024
        const val DEFAULT_QUERY_LENGTH: Int = 8_192
        const val DEFAULT_QUERY_PARAMETERS: Int = 256
        const val DEFAULT_HEADERS: Int = 100
        const val DEFAULT_HEADER_BYTES: Int = 32 * 1_024
        const val DEFAULT_CONCURRENT_REQUESTS: Int = 512
        const val DEFAULT_CONCURRENT_STREAMS: Int = 4_096
        const val DEFAULT_BODY_RATE: Int = 500

        val DEFAULT_STREAM_IDLE: Duration = 5.minutes
        val DEFAULT_BODY_STALL: Duration = 20.seconds
    }
}
