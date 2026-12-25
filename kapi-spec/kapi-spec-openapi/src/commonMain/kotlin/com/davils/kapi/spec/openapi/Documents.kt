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

package com.davils.kapi.spec.openapi

import com.davils.kapi.spec.core.model.Element
import com.davils.kapi.spec.core.model.Referable
import com.davils.kapi.spec.core.model.Reference
import com.davils.kapi.spec.openapi.model.path.PathItem

/**
 * Returns the element [reference] leads to.
 *
 * @param reference a reference of this document.
 * @return the element, or `null` if the reading could not resolve the reference.
 * @since 1.0.0
 */
public fun Document.resolve(reference: Reference): Element? = targets[reference.target]

/**
 * Returns the element [referable] holds inline or leads to.
 *
 * @param T the type of the element.
 * @param referable a place of this document.
 * @return the element, or `null` if the reference could not be resolved or leads to an element of another type.
 * @since 1.0.0
 */
public inline fun <reified T : Element> Document.resolve(referable: Referable<T>): T? = when (referable) {
    is Referable.Inline -> referable.value
    is Referable.Referenced -> resolve(referable.reference) as? T
}

/**
 * Returns what [item] describes once its `$ref` is followed: the operations, parameters, servers and extensions of the
 * path items the reference leads to, together with those written beside the reference.
 *
 * What stands beside a reference applies before the same field of its target, which OpenAPI leaves open and a reading
 * reports as [DiagnosticCodes.PATH_REFERENCE_CONFLICT]. A parameter is the same field if its name and its location are.
 * The returned path item has the location of [item] and no reference; its operations and parameters keep their own
 * locations. A reference that could not be resolved, or that leads back to itself, ends the chain.
 *
 * @param item a path item of this document, in its paths, its webhooks, a callback or its components.
 * @return the path item as it applies, which is [item] itself when it has no reference.
 * @since 2.1.0
 */
public fun Document.resolve(item: PathItem): PathItem =
    PathItems.effective(document = this, chain = PathItems.chain(this, item))
