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
import com.davils.kore.core.collection.immutableList
import com.davils.kore.core.text.SafeText

/**
 * Why a catalog did not take a contribution. The catalog is unchanged then. Immutable.
 *
 * @since 2.3.0
 */
@OptIn(DavilsInternal::class)
public sealed interface CatalogRefusal {
    /**
     * Another contribution has the namespace.
     *
     * @property namespace the namespace.
     * @since 2.3.0
     */
    public class NamespaceTaken(public val namespace: String) : CatalogRefusal {
        override fun equals(other: Any?): Boolean = other is NamespaceTaken && namespace == other.namespace

        override fun hashCode(): Int = namespace.hashCode()

        override fun toString(): String = "NamespaceTaken($namespace)"
    }

    /**
     * Another contribution offers something under the same name or URI.
     *
     * @param names the names and URIs that are taken.
     * @since 2.3.0
     */
    public class NameTaken(names: List<String>) : CatalogRefusal {
        /**
         * The names and URIs that are taken.
         *
         * @since 2.3.0
         */
        public val names: List<String> = names.immutableList()

        override fun equals(other: Any?): Boolean = other is NameTaken && names == other.names

        override fun hashCode(): Int = names.hashCode()

        override fun toString(): String = "NameTaken(${names.map(SafeText::quoted)})"
    }

    /**
     * Names are longer than the catalog allows once its naming was applied.
     *
     * @param names the names.
     * @property maximum the longest name the catalog allows.
     * @since 2.3.0
     */
    public class NameTooLong(names: List<String>, public val maximum: Int) : CatalogRefusal {
        /**
         * The names that are too long.
         *
         * @since 2.3.0
         */
        public val names: List<String> = names.immutableList()

        override fun equals(other: Any?): Boolean =
            other is NameTooLong && names == other.names && maximum == other.maximum

        override fun hashCode(): Int = listOf(names, maximum).hashCode()

        override fun toString(): String = "NameTooLong(${names.map(SafeText::quoted)}, maximum=$maximum)"
    }

    /**
     * The schema of a tool cannot be checked.
     *
     * @property tool the name of the tool within its contribution.
     * @property reason what is wrong with the schema.
     * @since 2.3.0
     */
    public class SchemaRefused(public val tool: String, public val reason: String) : CatalogRefusal {
        override fun equals(other: Any?): Boolean =
            other is SchemaRefused && tool == other.tool && reason == other.reason

        override fun hashCode(): Int = listOf(tool, reason).hashCode()

        override fun toString(): String = "SchemaRefused($tool, ${SafeText.quoted(reason)})"
    }

    /**
     * The catalog would hold more than its limits allow.
     *
     * @property limit the name of the limit in [CatalogLimits], such as `maxTools`.
     * @since 2.3.0
     */
    public class Full(public val limit: String) : CatalogRefusal {
        override fun equals(other: Any?): Boolean = other is Full && limit == other.limit

        override fun hashCode(): Int = limit.hashCode()

        override fun toString(): String = "Full($limit)"
    }

    /**
     * The catalog was closed.
     *
     * @since 2.3.0
     */
    public data object Closed : CatalogRefusal
}
