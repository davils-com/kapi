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

package com.davils.kapi.spec.core.model

/**
 * A place of a document that holds either an element written inline or a reference to one, such as a schema or a
 * response.
 *
 * @param T the type of the element.
 * @since 1.0.0
 */
public sealed interface Referable<out T : Element> {
    /**
     * An element written inline.
     *
     * @param T the type of the element.
     * @property value the element.
     * @since 1.0.0
     */
    public class Inline<out T : Element>(public val value: T) : Referable<T> {
        override fun equals(other: Any?): Boolean = Structure.isSame(left = this, right = other)

        override fun hashCode(): Int = Structure.hashOf(this)

        override fun toString(): String = "Inline($value)"
    }

    /**
     * A reference to an element elsewhere, in this document or another.
     *
     * @property reference the reference.
     * @since 1.0.0
     */
    public class Referenced(public val reference: Reference) : Referable<Nothing> {
        override fun equals(other: Any?): Boolean = other is Referenced && reference == other.reference

        override fun hashCode(): Int = reference.hashCode()

        override fun toString(): String = "Referenced($reference)"
    }
}
