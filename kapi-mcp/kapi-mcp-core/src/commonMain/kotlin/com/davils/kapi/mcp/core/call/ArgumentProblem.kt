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

package com.davils.kapi.mcp.core.call

import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.text.SafeText

/**
 * One thing that is wrong with a value. Immutable.
 *
 * @property pointer where it lies, as a JSON Pointer of RFC 6901; empty for the value as a whole.
 * @property message what is wrong, written for the caller and the model.
 * @since 2.3.0
 */
public class ArgumentProblem(public val pointer: String, public val message: String) {
    /**
     * Compares the place and the message.
     *
     * @param other the object to compare with.
     * @return whether [other] is the same problem.
     * @since 2.3.0
     */
    override fun equals(other: Any?): Boolean =
        other is ArgumentProblem && pointer == other.pointer && message == other.message

    /**
     * Returns the hash code of the problem.
     *
     * @return the hash code.
     * @since 2.3.0
     */
    override fun hashCode(): Int = listOf(pointer, message).hashCode()

    /**
     * Shows the place and the message.
     *
     * @return the problem as text.
     * @since 2.3.0
     */
    @OptIn(DavilsInternal::class)
    override fun toString(): String = "${SafeText.quoted(pointer)}: ${SafeText.text(message)}"
}
