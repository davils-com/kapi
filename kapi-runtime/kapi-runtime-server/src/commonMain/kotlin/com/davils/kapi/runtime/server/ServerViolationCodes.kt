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

package com.davils.kapi.runtime.server

import com.davils.kore.core.validation.violation.ViolationCode

/**
 * The codes of the violations the settings of a server report when they are configured.
 *
 * The codes are stable API: they never change their meaning once released.
 *
 * @since 1.0.0
 */
public object ServerViolationCodes {
    /**
     * The realm of the challenges is empty or holds a character a quoted string cannot carry.
     *
     * @since 1.0.0
     */
    public val REALM_INVALID: ViolationCode = ViolationCode("kapi.server.realm-invalid")

    /**
     * The base of the types of problems is no URI of visible ASCII characters.
     *
     * @since 1.0.0
     */
    public val TYPE_BASE_INVALID: ViolationCode = ViolationCode("kapi.server.type-base-invalid")

    /**
     * A security scheme is given an authorizer twice, or its name is no token.
     *
     * @since 1.0.0
     */
    public val SCHEME_INVALID: ViolationCode = ViolationCode("kapi.server.scheme-invalid")

    /**
     * An allowed origin is no origin in lower case, such as `https://app.example.com`, nor `null` or `*`.
     *
     * @since 2.1.0
     */
    public val ORIGIN_INVALID: ViolationCode = ViolationCode("kapi.server.origin-invalid")

    /**
     * A duration of the settings is not positive.
     *
     * @since 1.0.0
     */
    public val DURATION_INVALID: ViolationCode = ViolationCode("kapi.server.duration-invalid")

    /**
     * A constant attribute of the telemetry has no valid label key, repeats one, takes a key of the server, has a
     * value that is empty, too long or not printable ASCII, or there are more than
     * [com.davils.kapi.runtime.server.telemetry.TelemetrySettings.MAX_ATTRIBUTES] of them.
     *
     * @since 1.3.0
     */
    public val TELEMETRY_ATTRIBUTE_INVALID: ViolationCode = ViolationCode("kapi.server.telemetry-attribute-invalid")

    /**
     * The bounds of the request durations are empty or more than
     * [com.davils.kapi.runtime.server.telemetry.TelemetrySettings.MAX_DURATION_BOUNDS].
     *
     * @since 1.3.0
     */
    public val DURATION_BOUNDS_INVALID: ViolationCode = ViolationCode("kapi.server.duration-bounds-invalid")
}
