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

/**
 * Decides about what a server says that nobody approved yet, such as by showing it to a person. What a server says may
 * be meant to mislead a model or a person, so it is shown as plain text and in full.
 *
 * @since 2.3.0
 */
public fun interface DefinitionReviewer {
    /**
     * Decides. Everything that uses the list waits for it, without a time limit of its own.
     *
     * @param review what to decide about.
     * @return the changes that are approved, out of the ones of the review. A failure approves nothing.
     * @since 2.3.0
     */
    public suspend fun review(review: DefinitionReview): Collection<DefinitionChange>
}
