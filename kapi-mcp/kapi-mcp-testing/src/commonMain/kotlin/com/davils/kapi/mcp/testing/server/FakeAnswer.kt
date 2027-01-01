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

package com.davils.kapi.mcp.testing.server

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject

/**
 * What a [FakeServer] says to a request. Immutable.
 *
 * @since 2.3.0
 */
public sealed interface FakeAnswer {
    /**
     * The server answers.
     *
     * @property result the result as the protocol writes it. Nothing checks it, so it may be what no server should
     * send.
     * @since 2.3.0
     */
    public class Result(public val result: JsonObject) : FakeAnswer {
        override fun toString(): String = "Result(${result.keys})"
    }

    /**
     * The server refuses the request with an error of JSON-RPC.
     *
     * @property code the code of the error.
     * @property message the text of the error.
     * @property data more about the error, or `null`.
     * @since 2.3.0
     */
    public class Refusal(public val code: Int, public val message: String, public val data: JsonElement? = null) :
        FakeAnswer {
        override fun toString(): String = "Refusal($code)"
    }

    /**
     * The server says nothing, as one does that hangs.
     *
     * @since 2.3.0
     */
    public data object Silence : FakeAnswer

    /**
     * Makes answers out of text.
     *
     * @since 2.3.0
     */
    public companion object {
        /**
         * Returns the answer with the result [json].
         *
         * @param json the result, one JSON object.
         * @return the answer.
         * @throws IllegalArgumentException if [json] is no JSON object.
         * @since 2.3.0
         */
        public fun result(json: String): FakeAnswer = Result(Json.parseToJsonElement(json).jsonObject)
    }
}
