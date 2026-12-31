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

package com.davils.kapi.mcp.client.process

import com.davils.kore.core.validation.violation.ViolationCode

/**
 * The codes of the violations only lines to programs have.
 *
 * @since 2.3.0
 */
public object ProcessLineViolationCodes {
    /**
     * A server that is no program on this machine is connected to as one.
     *
     * @since 2.3.0
     */
    public val NO_PROGRAM: ViolationCode = ViolationCode("kapi.mcp.process.no-program")

    /**
     * A program is named without an absolute path, but [ProcessLineSettings.isSearched] is not set.
     *
     * @since 2.3.0
     */
    public val PATH_NOT_ABSOLUTE: ViolationCode = ViolationCode("kapi.mcp.process.path-not-absolute")

    /**
     * A variable of the program is a secret, but there is nothing to ask for one.
     *
     * @since 2.3.0
     */
    public val SECRETS_MISSING: ViolationCode = ViolationCode("kapi.mcp.process.secrets-missing")
}
