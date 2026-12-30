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

package com.davils.kapi.mcp.core.catalog

import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.text.SafeText

/**
 * What a completion belongs to. Immutable.
 *
 * @since 2.3.0
 */
@OptIn(DavilsInternal::class)
public sealed interface CompletionTarget {
    /**
     * An argument of a prompt.
     *
     * @property name the name of the prompt in the catalog.
     * @since 2.3.0
     */
    public class Prompt(public val name: String) : CompletionTarget {
        override fun equals(other: Any?): Boolean = other is Prompt && name == other.name

        override fun hashCode(): Int = name.hashCode()

        override fun toString(): String = "Prompt(${SafeText.quoted(name)})"
    }

    /**
     * A variable of a template of resources.
     *
     * @property uriTemplate the URI template.
     * @since 2.3.0
     */
    public class Template(public val uriTemplate: String) : CompletionTarget {
        override fun equals(other: Any?): Boolean = other is Template && uriTemplate == other.uriTemplate

        override fun hashCode(): Int = uriTemplate.hashCode()

        override fun toString(): String = "Template(${SafeText.quoted(uriTemplate)})"
    }
}
