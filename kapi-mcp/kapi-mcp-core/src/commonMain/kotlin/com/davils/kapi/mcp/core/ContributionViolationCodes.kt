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

package com.davils.kapi.mcp.core

import com.davils.kore.core.validation.violation.ViolationCode

/**
 * The codes of the violations that are specific to contributions and catalogs.
 *
 * Codes are stable API; the codes of [ViolationCode] are used for everything else.
 *
 * @since 2.3.0
 */
public object ContributionViolationCodes {
    /**
     * A name holds a character the protocol does not allow or a namespace does not follow its rule.
     *
     * @since 2.3.0
     */
    public val INVALID_NAME: ViolationCode = ViolationCode("kapi.mcp.name-invalid")

    /**
     * A schema does not describe an object, or nests deeper or holds more values than allowed.
     *
     * @since 2.3.0
     */
    public val INVALID_SCHEMA: ViolationCode = ViolationCode("kapi.mcp.schema-invalid")

    /**
     * A URI or a template of one is empty, too long or malformed.
     *
     * @since 2.3.0
     */
    public val INVALID_URI: ViolationCode = ViolationCode("kapi.mcp.uri-invalid")

    /**
     * A definition has nothing that serves its calls.
     *
     * @since 2.3.0
     */
    public val MISSING_HANDLER: ViolationCode = ViolationCode("kapi.mcp.handler-missing")

    /**
     * A combination of settings contradicts itself, such as a read-only tool that is destructive.
     *
     * @since 2.3.0
     */
    public val CONTRADICTION: ViolationCode = ViolationCode("kapi.mcp.contradiction")
}
