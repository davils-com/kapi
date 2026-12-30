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

package com.davils.kapi.mcp.core.audit

/**
 * When an [AuditRecord] is written.
 *
 * @since 2.3.0
 */
public enum class AuditStage {
    /**
     * The call was refused or waits for an answer of the caller, and nothing ran.
     *
     * @since 2.3.0
     */
    Withheld,

    /**
     * The tool runs next.
     *
     * @since 2.3.0
     */
    Starting,

    /**
     * The tool ended.
     *
     * @since 2.3.0
     */
    Finished,
}
