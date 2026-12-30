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
 * Keeps a record of the calls of tools, such as in a file only the audit can write.
 *
 * The record of [AuditStage.Starting] is written before the tool runs and the call waits for it; if it cannot be
 * written the tool does not run. A record of another stage that cannot be written changes nothing for the caller and is
 * reported as [com.davils.kapi.mcp.core.telemetry.CatalogEvent.AuditFailed].
 *
 * @since 2.3.0
 */
public fun interface CallAudit {
    /**
     * Writes [record] and returns once it is safe.
     *
     * @param record the record.
     * @since 2.3.0
     */
    public suspend fun write(record: AuditRecord)
}
