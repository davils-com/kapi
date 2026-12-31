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
import com.davils.kapi.mcp.client.DefinitionKind.Instructions
import com.davils.kapi.mcp.client.DefinitionKind.Prompt
import com.davils.kapi.mcp.client.DefinitionKind.Tool
import com.davils.kore.core.validation.Validatable
import com.davils.kore.core.validation.ValidationScope

/**
 * How a connection holds a server to what it said when it was approved. A server that changes the description of a tool
 * after somebody agreed to it may make a model do something nobody agreed to, so a change blocks what changed until it
 * is approved again. Immutable.
 *
 * @since 2.3.0
 */
public class PinSettings internal constructor(builder: PinSettingsBuilder) : Validatable {
    /**
     * What is accepted without a review.
     *
     * @since 2.3.0
     */
    public val trust: PinTrust = builder.trust

    /**
     * The kinds that are held to what was approved.
     *
     * @since 2.3.0
     */
    public val kinds: Set<DefinitionKind> = builder.kinds.toSet()

    /**
     * Where what was approved is kept.
     *
     * @since 2.3.0
     */
    public val store: PinStore = builder.store

    /**
     * Who decides about everything else, or `null` if nobody does and it stays blocked.
     *
     * @since 2.3.0
     */
    public val reviewer: DefinitionReviewer? = builder.reviewer

    /**
     * The members of a definition whose changes do not count.
     *
     * @since 2.3.0
     */
    public val ignoredMembers: Set<String> = builder.ignoredMembers.toSet()

    override fun ValidationScope.validate(): Unit = Unit

    override fun toString(): String = "PinSettings($trust, $kinds, hasReviewer=${reviewer != null})"

    /**
     * The defaults of the settings.
     *
     * @since 2.3.0
     */
    public companion object {
        /**
         * What is held to what was approved by default: everything a model reads before it decides.
         *
         * @since 2.3.0
         */
        public val DEFAULT_KINDS: Set<DefinitionKind> = setOf(Tool, Prompt, Instructions)
    }
}
