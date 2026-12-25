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

package com.davils.kapi.codegen.core.asyncapi.schema

import com.davils.kapi.codegen.core.model.ModelPlanner
import com.davils.kapi.codegen.core.model.PlanScope
import com.davils.kapi.codegen.core.model.plan.TypeUse
import com.davils.kapi.codegen.core.naming.NameTable
import com.davils.kapi.codegen.core.naming.SchemaNames
import com.davils.kapi.codegen.core.options.GeneratorOptions
import com.davils.kapi.codegen.core.pipeline.Findings
import com.davils.kapi.spec.openapi.Document

internal object PayloadUses {
    fun of(options: GeneratorOptions, document: Document): Map<String, TypeUse> {
        val planned = Findings()
        val table = NameTable(planned)
        val scope = PlanScope(
            document = document,
            names = SchemaNames(options, table).name(document),
            findings = planned,
            table = table,
            catalogs = emptyList(),
        )
        return ModelPlanner(scope).components()
    }
}
