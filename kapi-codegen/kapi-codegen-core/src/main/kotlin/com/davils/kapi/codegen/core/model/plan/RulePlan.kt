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

package com.davils.kapi.codegen.core.model.plan

import com.davils.kapi.runtime.core.pattern.PatternCompilation
import com.davils.kapi.spec.core.value.NumberValue
import com.davils.kapi.spec.core.value.Value
import com.davils.kapi.runtime.core.pattern.Pattern as CompiledPattern

private val bounds: Map<Pair<Boolean, Boolean>, String> = mapOf(
    true to true to "exclusiveMinimum",
    true to false to "minimum",
    false to true to "exclusiveMaximum",
    false to false to "maximum",
)

internal sealed interface RulePlan {
    val keyword: String

    data class Limit(val kind: LimitKind, val value: Int) : RulePlan {
        override val keyword: String get() = kind.keyword
    }

    data class Bound(val isMinimum: Boolean, val value: NumberValue, val isExclusive: Boolean) : RulePlan {
        override val keyword: String get() = bounds.getValue(isMinimum to isExclusive)
    }

    data class MultipleOf(val factor: NumberValue) : RulePlan {
        override val keyword: String get() = "multipleOf"
    }

    data class Pattern(val pattern: String) : RulePlan {
        val compilation: PatternCompilation by lazy(LazyThreadSafetyMode.NONE) {
            CompiledPattern.compile(pattern)
        }

        override val keyword: String get() = "pattern"
    }

    data class Constant(val value: Value) : RulePlan {
        override val keyword: String get() = "const"
    }

    data object Unique : RulePlan {
        override val keyword: String get() = "uniqueItems"
    }
}
