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

package com.davils.kapi.runtime.core.validation

import com.davils.kore.core.validation.Validatable
import com.davils.kore.core.validation.ValidationScope
import com.davils.kore.core.validation.validate
import com.davils.kore.core.validation.violation.ViolationPath

private const val OBJECT: String = "object"

private const val FORBIDDEN: String = "is no property of this object"

private val forbidden: Validatable = object : Validatable {
    override fun ValidationScope.validate() {
        fail(FORBIDDEN, ConstraintViolationCodes.ADDITIONAL_PROPERTIES)
    }
}

/**
 * Reports every name of [names] as a property the schema of a closed object does not know, under the name itself, such
 * as `admin`.
 *
 * Generated code checks `additionalProperties: false` this way. As everywhere, a validation collects a limited number
 * of violations, and a name is quoted and escaped wherever a path is shown.
 *
 * @param names the names that were given but are not known, which may come from an attacker.
 * @since 2.1.0
 */
public fun ValidationScope.unknownProperties(names: Iterable<String>) {
    names.forEach { name ->
        val path = ViolationPath.ROOT.takeIf { name.isEmpty() }?.key(name) ?: ViolationPath.ROOT.name(name)
        val found = forbidden.validate(OBJECT).violations
        include(found, under = path)
    }
}
