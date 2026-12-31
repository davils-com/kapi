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

import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.collection.immutableList
import com.davils.kore.core.text.SafeText

/**
 * What somebody has to decide about a server. Immutable.
 *
 * @property server the name the application gave the server.
 * @since 2.3.0
 */
@OptIn(DavilsInternal::class)
public class DefinitionReview internal constructor(public val server: String, changes: List<DefinitionChange>) {
    /**
     * What nobody approved yet, all of one kind.
     *
     * @since 2.3.0
     */
    public val changes: List<DefinitionChange> = changes.immutableList()

    override fun toString(): String = "DefinitionReview(${SafeText.quoted(server)}, ${changes.size} changes)"
}
