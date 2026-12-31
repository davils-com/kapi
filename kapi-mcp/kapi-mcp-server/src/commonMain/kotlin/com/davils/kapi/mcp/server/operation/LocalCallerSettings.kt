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

package com.davils.kapi.mcp.server.operation

import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.collection.orderedCopy
import com.davils.kore.core.validation.Validatable
import com.davils.kore.core.validation.ValidationScope
import com.davils.kore.core.validation.positive

/**
 * How tools run the operations of the own API. Immutable.
 *
 * @since 2.3.0
 */
@OptIn(DavilsInternal::class)
public class LocalCallerSettings internal constructor(builder: LocalCallerSettingsBuilder) : Validatable {
    /**
     * Under which scheme of the endpoint each scheme of the operations is checked.
     *
     * @since 2.3.0
     */
    public val schemes: Map<String, String> = builder.schemes.orderedCopy()

    /**
     * The largest answer of an operation in bytes.
     *
     * @since 2.3.0
     */
    public val maxAnswerBytes: Int = builder.maxAnswerBytes

    override fun ValidationScope.validate() {
        positive(::maxAnswerBytes, maxAnswerBytes)
    }

    /**
     * Shows the settings.
     *
     * @return the settings as text.
     * @since 2.3.0
     */
    override fun toString(): String = "LocalCallerSettings(schemes=$schemes, maxAnswerBytes=$maxAnswerBytes)"
}
