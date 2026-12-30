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

package com.davils.kapi.mcp.core.catalog

import com.davils.kore.core.outcome.Outcome
import kotlinx.serialization.json.JsonObject

/**
 * Makes a [SchemaCheck] from a JSON Schema. A catalog takes no contribution with a schema it cannot check.
 *
 * `kapi-mcp-operation` brings one on the validator of kapi. A schema may come from a foreign server, so a compiler
 * works within limits and never loads a reference from elsewhere.
 *
 * @since 2.3.0
 */
public fun interface SchemaCompiler {
    /**
     * Compiles [schema].
     *
     * @param schema the schema, JSON Schema 2020-12 unless it says otherwise.
     * @return the check, or why there is none.
     * @since 2.3.0
     */
    public fun compile(schema: JsonObject): Outcome<SchemaCheck, String>
}
