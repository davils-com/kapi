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

package com.davils.kapi.codegen.core.emit

import com.davils.kapi.codegen.core.ModelKind
import com.davils.kapi.codegen.core.model.plan.ScalarKind
import com.davils.kapi.codegen.core.model.plan.TypeShape
import com.davils.kapi.codegen.core.model.plan.TypeUse

internal data class ShownField(val name: String, val isMasked: Boolean = false, val isForeign: Boolean = false) {
    companion object {
        private val texts: Set<ScalarKind> = setOf(ScalarKind.Text, ScalarKind.Json)

        fun isForeign(use: TypeUse): Boolean = when (val shape = use.shape) {
            is TypeShape.Scalar -> shape.kind in texts
            is TypeShape.Named -> shape.kind == ModelKind.Enum
            is TypeShape.Items -> isForeign(shape.item)
            is TypeShape.External, is TypeShape.Entries -> true
        }
    }
}
