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

package com.davils.kapi.spec.core.write

import com.davils.kaml.core.limit.YamlLimits
import com.davils.kaml.core.node.YamlNode
import com.davils.kaml.core.yaml
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.validation.report.ValidationException

/**
 * Writes the tree of a document as YAML, for every tree a reading of kapi can have built.
 *
 * @since 2.1.0
 */
@DavilsInternal
public object DocumentOutput {
    /**
     * Writes [root] and returns its text of at most [maximumOutputLength] UTF-16 code units.
     *
     * @param root the root of the document.
     * @param maximumOutputLength the most the text may hold.
     * @return the YAML text.
     * @throws ValidationException if [maximumOutputLength] is outside its bounds.
     * @throws IllegalArgumentException if [root] nests as deep as [YamlLimits.HARD_DEPTH] or deeper, or if a text holds
     * a character YAML cannot carry.
     * @throws IllegalStateException if the text would be longer than [maximumOutputLength].
     * @since 2.1.0
     */
    public fun write(root: YamlNode, maximumOutputLength: Int = YamlLimits.HARD_INPUT_LENGTH): String {
        val yaml = yaml {
            limits {
                maximumDepth = YamlLimits.HARD_DEPTH
                this.maximumOutputLength = maximumOutputLength
            }
        }
        return yaml.emit(root)
    }
}
