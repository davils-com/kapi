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

package com.davils.kapi.mcp.core

/**
 * The hard limits of what a [Contribution] may hold and of what a caller may send with a call.
 *
 * Definitions may come from a foreign server and calls from any client, so every size is bounded before it is used. The
 * limits of a catalog lie below these and are set with [com.davils.kapi.mcp.core.catalog.CatalogLimits].
 *
 * @since 2.3.0
 */
public object ContributionLimits {
    /**
     * The longest name of a tool or a prompt, as the protocol sets it.
     *
     * @since 2.3.0
     */
    public const val MAX_NAME_LENGTH: Int = 128

    /**
     * The longest namespace of a contribution.
     *
     * @since 2.3.0
     */
    public const val MAX_NAMESPACE_LENGTH: Int = 48

    /**
     * The longest title.
     *
     * @since 2.3.0
     */
    public const val MAX_TITLE_LENGTH: Int = 256

    /**
     * The longest description and the longest instructions.
     *
     * @since 2.3.0
     */
    public const val MAX_DESCRIPTION_LENGTH: Int = 16_384

    /**
     * The longest URI of a resource, a template, a link or an icon.
     *
     * @since 2.3.0
     */
    public const val MAX_URI_LENGTH: Int = 8_192

    /**
     * The most icons of one definition.
     *
     * @since 2.3.0
     */
    public const val MAX_ICONS: Int = 16

    /**
     * The most values a schema, metadata or a state may hold, each member and element counted.
     *
     * @since 2.3.0
     */
    public const val MAX_NODES: Int = 20_000

    /**
     * The deepest nesting of a schema, metadata or a state.
     *
     * @since 2.3.0
     */
    public const val MAX_DEPTH: Int = 64

    /**
     * The most arguments of a prompt and the most variables of a template.
     *
     * @since 2.3.0
     */
    public const val MAX_PARAMETERS: Int = 64

    /**
     * The most entries of one kind in a contribution, such as its tools.
     *
     * @since 2.3.0
     */
    public const val MAX_ENTRIES: Int = 10_000

    /**
     * The most suggestions one completion may return, as the protocol sets it.
     *
     * @since 2.3.0
     */
    public const val MAX_SUGGESTIONS: Int = 100

    /**
     * The most questions one reply may ask.
     *
     * @since 2.3.0
     */
    public const val MAX_QUESTIONS: Int = 16

    /**
     * How often a call may lead to another call through the catalogs and servers it passes.
     *
     * @since 2.3.0
     */
    public const val MAX_CALL_DEPTH: Int = 8
}
