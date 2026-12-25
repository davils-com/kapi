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
import com.davils.kore.core.validation.violation.Violation
import com.davils.kore.core.validation.violation.ViolationPath

private const val ELEMENT: String = "element"

/**
 * Checks every item of [items] with [check] and reports what it finds under the index of the item, such as
 * `[1].name`.
 *
 * Generated code checks a list that is no property of a model this way, such as a request body that is a list; a list
 * that is a property is checked through [ValidationScope.each]. As there, a validation collects a limited number of
 * violations, so a list that breaks its schema everywhere cannot grow the report without bound.
 *
 * @param T the type of an item.
 * @param items the items, which may come from an attacker.
 * @param check the rules of an item, which report through [ValidationScope.fail] at the item itself.
 * @since 2.1.0
 */
public fun <T> ValidationScope.eachItem(items: Iterable<T>, check: ValidationScope.(T) -> Unit) {
    items.forEachIndexed { index, item ->
        include(violationsOf(item, check), under = ViolationPath.ROOT.index(index))
    }
}

/**
 * Checks the value of every entry of [entries] with [check] and reports what it finds under the key of the entry,
 * quoted and escaped, such as `["zone"].name`.
 *
 * Generated code checks a map that is no property of a model this way, such as a request body that is a map; a map
 * that is a property is checked through [ValidationScope.each].
 *
 * @param V the type of a value.
 * @param entries the entries, whose keys and values may come from an attacker.
 * @param check the rules of a value, which report through [ValidationScope.fail] at the value itself.
 * @since 2.1.0
 */
public fun <V> ValidationScope.eachEntry(entries: Map<String, V>, check: ValidationScope.(V) -> Unit) {
    entries.forEach { [key, value] ->
        include(violationsOf(value, check), under = ViolationPath.keyed(key))
    }
}

private fun <T> violationsOf(value: T, check: ValidationScope.(T) -> Unit): List<Violation> {
    val element = object : Validatable {
        override fun ValidationScope.validate() = check(value)
    }
    return element.validate(ELEMENT).violations
}
