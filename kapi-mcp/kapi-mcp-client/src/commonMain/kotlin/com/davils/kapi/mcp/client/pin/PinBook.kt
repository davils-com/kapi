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

package com.davils.kapi.mcp.client.pin

import com.davils.kapi.mcp.client.DefinitionKind
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.collection.immutableList

/**
 * Everything that was approved of one server. Immutable.
 *
 * @param seen the kinds the server was asked for at least once, also if it offered nothing.
 * @param pins what was approved.
 * @since 2.3.0
 */
@OptIn(DavilsInternal::class)
public class PinBook(seen: Set<DefinitionKind>, pins: List<Pin>) {
    /**
     * The kinds the server was asked for at least once, also if it offered nothing.
     *
     * @since 2.3.0
     */
    public val seen: Set<DefinitionKind> = seen.toSet()

    /**
     * What was approved.
     *
     * @since 2.3.0
     */
    public val pins: List<Pin> = pins.immutableList()

    override fun equals(other: Any?): Boolean = other is PinBook && seen == other.seen && pins == other.pins

    override fun hashCode(): Int = listOf(seen, pins).hashCode()

    override fun toString(): String = "PinBook(${pins.size} pins)"
}
