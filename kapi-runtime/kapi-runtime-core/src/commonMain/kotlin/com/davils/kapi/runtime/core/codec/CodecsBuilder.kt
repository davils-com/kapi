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

package com.davils.kapi.runtime.core.codec

import com.davils.kapi.runtime.core.codec.form.FormLimits
import com.davils.kapi.runtime.core.codec.form.FormLimitsBuilder
import com.davils.kapi.runtime.core.codec.internal.DefaultJson
import com.davils.kore.core.annotation.DavilsDsl
import com.davils.kore.core.dsl.ValidatingBuilder
import kotlinx.serialization.json.Json
import com.davils.kapi.runtime.core.codec.form.formLimits as formLimitsOf

/**
 * Configures [Codecs]: the JSON of the application, codecs of its own and the limits of decoding.
 *
 * A builder is not thread-safe; the codecs it builds are.
 *
 * @since 1.0.0
 */
@DavilsDsl
public class CodecsBuilder internal constructor() : ValidatingBuilder<Codecs>() {
    internal val codecs: List<Codec>
        field = mutableListOf()

    override val subject: String get() = "codecs"

    /**
     * The JSON configuration that the JSON, CBOR, text, form and octet-stream codecs share; by default it ignores
     * unknown keys and leaves out every member that has its default value.
     *
     * A required member whose value may be null is always written, as `null` too, and an optional one is left out when
     * it is null. Such a required member may be missing when content is read and counts as null then, because kapi
     * before 2.1.0 leaves it out; `json = Json { ignoreUnknownKeys = true }` refuses content without it, once every
     * peer writes it.
     *
     * A `Json` of the application applies exactly as it is, and two of its settings can break the document. With
     * `explicitNulls = false` a required member is left out when it is null, and a missing one is accepted. With
     * `encodeDefaults = true` alone an optional member is written as `null`, even if its schema does not allow that.
     *
     * @since 1.0.0
     */
    public var json: Json = DefaultJson.json
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * The most bytes of content [Codecs.decode] reads, at most [Codecs.HARD_CONTENT_BYTES]; 16 MiB by default.
     *
     * @since 1.0.0
     */
    public var maxContentBytes: Int = DEFAULT_CONTENT_BYTES
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * The deepest nesting of arrays and objects that JSON and CBOR content may have, at most [Codecs.HARD_DEPTH]; 64
     * by default.
     *
     * On Kotlin/Native for Windows and Apple, whose threads have a small stack, a typed value nests at most 64 levels
     * whatever this allows, and deeper content is refused. A free-form value outside a union follows this setting.
     *
     * @since 1.0.0
     */
    public var maxDepth: Int = DEFAULT_DEPTH
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * The most values JSON and CBOR content may hold, each object, array, text, number, flag and `null` counted, at
     * most [Codecs.HARD_NODES]; 250,000 by default.
     *
     * A value takes far more memory than its bytes, so this limit bounds what small content can fill.
     *
     * @since 2.1.0
     */
    public var maxNodes: Int = DEFAULT_NODES
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * The most members an object of JSON or CBOR content may have, at most [Codecs.HARD_MEMBERS]; 10,000 by default.
     *
     * @since 2.1.0
     */
    public var maxMembers: Int = DEFAULT_MEMBERS
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * The limits of the codec of `application/x-www-form-urlencoded`.
     *
     * @since 1.0.0
     */
    public var formLimits: FormLimits = FormLimits.Default
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * Builds the limits of forms with [configure] and sets them, so `formLimits { … }` and
     * `formLimits = formLimits { … }` do the same.
     *
     * [configure] starts from the defaults; a later call or assignment replaces what an earlier one set.
     *
     * @param configure changes the limits from their defaults.
     * @return the limits that were set.
     * @throws com.davils.kore.core.validation.report.ValidationException if a limit is out of range.
     * @since 2.1.0
     */
    @IgnorableReturnValue
    public fun formLimits(configure: FormLimitsBuilder.() -> Unit): FormLimits {
        formLimits = formLimitsOf(configure)
        return formLimits
    }

    /**
     * Adds a codec of the application, which is asked before the built-in ones and before codecs added later.
     *
     * @param codec the codec.
     * @since 1.0.0
     */
    public fun codec(codec: Codec) {
        checkOpen()
        codecs += codec
    }

    override fun assemble(): Codecs = Codecs(this)

    private companion object {
        const val DEFAULT_CONTENT_BYTES: Int = 16 * 1_024 * 1_024
        const val DEFAULT_DEPTH: Int = 64
        const val DEFAULT_NODES: Int = 250_000
        const val DEFAULT_MEMBERS: Int = 10_000
    }
}

/**
 * Builds the codecs of a client or a server.
 *
 * @param configure changes the codecs from their defaults.
 * @return the codecs.
 * @throws com.davils.kore.core.validation.report.ValidationException if a limit is not positive or lies above its
 * hard ceiling.
 * @since 1.0.0
 */
public fun codecs(configure: CodecsBuilder.() -> Unit = {}): Codecs {
    val builder = CodecsBuilder()
    builder.configure()
    return builder.build()
}
