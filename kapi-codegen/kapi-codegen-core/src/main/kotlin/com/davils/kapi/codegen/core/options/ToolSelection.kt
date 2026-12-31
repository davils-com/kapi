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

package com.davils.kapi.codegen.core.options

/**
 * Which operations of a document the artifact [Artifact.Tools] turns into tools.
 *
 * An operation that is marked with `x-kapi-mcp` decides for itself: `false` keeps it out, and everything else turns it
 * into a tool, whatever is selected here.
 *
 * @since 2.3.0
 */
public enum class ToolSelection {
    /**
     * Only the operations marked with `x-kapi-mcp`, so a new operation is never offered to a model by accident.
     *
     * @since 2.3.0
     */
    Marked,

    /**
     * Also every operation whose method only reads, such as `GET`.
     *
     * @since 2.3.0
     */
    ReadOnly,

    /**
     * Every operation. One that cannot be a tool, such as a stream, is left out with a warning.
     *
     * @since 2.3.0
     */
    All,
}
