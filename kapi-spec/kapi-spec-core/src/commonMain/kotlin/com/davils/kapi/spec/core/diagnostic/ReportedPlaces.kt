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

package com.davils.kapi.spec.core.diagnostic

import com.davils.kaml.core.node.YamlNode
import com.davils.kaml.document.pointer.JsonPointer
import com.davils.kore.core.annotation.DavilsInternal

/**
 * What a reader already reported in one document, for the check against the official schema that follows it.
 *
 * Only an error keeps a finding of the official schema silent, because the document is refused anyway. A warning never
 * does. An error that the policy of the reading accepted with a reason counts at exactly its place, so that the
 * official schema does not refuse the same thing again.
 *
 * @since 2.1.0
 */
@DavilsInternal
public class ReportedPlaces internal constructor(
    private val errors: PointerTree,
    private val accepted: PointerTree,
    private val corrections: List<Pair<PointerTree, (YamlNode) -> YamlNode?>>,
) {
    /**
     * Whether an error was reported at [pointer], above it, beside it or below it.
     *
     * @param pointer the place.
     * @return `true` if the document is refused for something around [pointer].
     * @since 2.1.0
     */
    public fun isRefused(pointer: JsonPointer): Boolean = errors.isRelated(pointer)

    /**
     * Whether a finding at [pointer] says nothing new.
     *
     * @param pointer the place of the finding.
     * @return `true` if [pointer] [isRefused], or an error was accepted at exactly this place.
     * @since 2.1.0
     */
    public fun isCovered(pointer: JsonPointer): Boolean = isRefused(pointer) || accepted.isReported(pointer)

    /**
     * Returns the document at [root] as the official schema is to see it, with what the reader let pass corrected.
     *
     * @param root the root of the document.
     * @return the corrected document.
     * @since 2.1.0
     */
    public fun corrected(root: YamlNode): YamlNode =
        corrections.fold(root) { node, [places, correction] -> places.changed(node, correction) }
}
