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

/**
 * Makes an empty catalog.
 * ```
 * val catalog = catalog(schemas) {
 *     approvalGate = ApprovalGate { request -> dialog.ask(request) }
 *     limits { callTimeout = 30.seconds }
 * }
 * catalog.add(files)
 * ```
 *
 * @param schemas compiles the schemas of the tools, such as `JsonSchemas` of `kapi-mcp-operation`.
 * @param block the settings.
 * @return the catalog.
 * @throws com.davils.kore.core.validation.report.ValidationException if a setting is out of its range.
 * @since 2.3.0
 */
public fun catalog(schemas: SchemaCompiler, block: CatalogSettingsBuilder.() -> Unit = {}): Catalog {
    val builder = CatalogSettingsBuilder()
    builder.block()
    return Catalog(schemas, builder.build())
}
