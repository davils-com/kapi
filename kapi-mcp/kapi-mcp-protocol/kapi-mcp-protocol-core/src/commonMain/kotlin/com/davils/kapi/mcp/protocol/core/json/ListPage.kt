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

package com.davils.kapi.mcp.protocol.core.json

import com.davils.kapi.mcp.protocol.core.internal.Reading
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.outcome.Outcome
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject

/**
 * One page of a list a foreign server answered. Immutable.
 *
 * @property entries what is on the page, as the server wrote it.
 * @property next what the next page is asked for with, or `null` on the last one.
 * @property freshness how long the page may be kept, and for whom.
 * @since 2.3.0
 */
@DavilsInternal
public class ListPage internal constructor(
    public val entries: List<JsonObject>,
    public val next: String?,
    public val freshness: Freshness,
) {
    /**
     * Shows the size of the page.
     *
     * @return the page as text.
     * @since 2.3.0
     */
    override fun toString(): String = "ListPage(${entries.size} entries)"

    /**
     * Reads pages.
     *
     * @since 2.3.0
     */
    @DavilsInternal
    public companion object {
        /**
         * Reads a page.
         *
         * @param json the result of the list.
         * @param name the member that holds the entries, such as `tools`.
         * @return the page, or why there is none.
         * @since 2.3.0
         */
        public fun of(json: JsonObject, name: String): Outcome<ListPage, String> = Reading.of {
            val entries = requireNotNull(json[name] as? JsonArray) { "$name must be a list" }
            ListPage(
                entries = entries.map { entry -> Reading.objectOf(entry, name) },
                next = Reading.textOrNull(json, "nextCursor"),
                freshness = Freshness.of(json),
            )
        }
    }
}
