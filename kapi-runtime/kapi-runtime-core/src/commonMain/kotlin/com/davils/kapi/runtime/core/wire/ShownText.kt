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

@file:OptIn(DavilsInternal::class)

package com.davils.kapi.runtime.core.wire

import com.davils.kore.core.Limits
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.text.SafeText

private const val NULL: String = "null"

/**
 * Shows the values of generated classes, whose text may come from a peer.
 *
 * Generated code calls it in `toString`; an application has no need to.
 *
 * @since 2.1.0
 */
public object ShownText {
    /**
     * Returns the text of [value] on one line, with control, format and separator characters escaped, so a value
     * that is logged can neither forge a line of the log nor control a terminal.
     *
     * @param value the value to show, which may contain anything.
     * @return the escaped text, shortened to 1,024 characters and marked with the number of characters left out.
     * @since 2.1.0
     */
    public fun of(value: Any?): String = SafeText.text(value?.toString() ?: NULL, Limits.MAX_MESSAGE_LENGTH)
}
