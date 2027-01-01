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

package com.davils.kapi.mcp.testing.audit

import com.davils.kapi.mcp.core.audit.AuditRecord
import com.davils.kapi.mcp.core.audit.AuditStage
import com.davils.kapi.mcp.core.audit.CallAudit
import com.davils.kapi.mcp.testing.internal.Record

/**
 * A [CallAudit] that keeps its records in memory, so that a test can say what ran, for whom and who approved it.
 *
 * Safe to use from several coroutines at once. It is test support and never belongs on a production class path.
 *
 * @param before runs before a record is kept; what it throws stands for an audit that cannot write. By default it does
 * nothing.
 * @since 2.3.0
 */
public class RecordingAudit(private val before: suspend (AuditRecord) -> Unit = {}) : CallAudit {
    private val written: Record<AuditRecord> = Record()

    /**
     * Every record so far, in the order they were written.
     *
     * @since 2.3.0
     */
    public val records: List<AuditRecord> get() = written.entries

    /**
     * Returns the stages the calls of a tool went through.
     *
     * @param tool the name of the tool in the catalog.
     * @return the stages, in the order they were written.
     * @since 2.3.0
     */
    public fun stagesOf(tool: String): List<AuditStage> {
        val own = records.filter { record -> record.tool.name == tool }
        return own.map(AuditRecord::stage)
    }

    override suspend fun write(record: AuditRecord) {
        before(record)
        written.add(record)
    }

    /**
     * Forgets every record so far.
     *
     * @since 2.3.0
     */
    public fun clear() {
        written.clear()
    }

    override fun toString(): String = "RecordingAudit(${records.size} records)"
}
