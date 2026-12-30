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

package com.davils.kapi.mcp.core.call

/**
 * Declares what comes with a call besides its arguments, for a server that hands calls to a catalog and for tests.
 *
 * @param block the declaration.
 * @return the context.
 * @throws com.davils.kore.core.validation.report.ValidationException if a limit is violated.
 * @since 2.3.0
 */
public fun callContext(block: CallContextBuilder.() -> Unit): CallContext {
    val builder = CallContextBuilder()
    builder.block()
    return builder.build()
}
