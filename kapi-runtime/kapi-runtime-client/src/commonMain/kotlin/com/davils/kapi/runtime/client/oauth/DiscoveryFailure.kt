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

package com.davils.kapi.runtime.client.oauth

/**
 * Why an [AuthorizationDiscovery] found nothing.
 *
 * @since 2.3.0
 */
public enum class DiscoveryFailure {
    /**
     * The address is none that may be asked: neither protected nor on this machine, or refused by the
     * [com.davils.kapi.runtime.core.destination.DestinationPolicy].
     *
     * @since 2.3.0
     */
    Refused,

    /**
     * Nobody answered in time.
     *
     * @since 2.3.0
     */
    Unreachable,

    /**
     * No place the standards name holds the document.
     *
     * @since 2.3.0
     */
    Missing,

    /**
     * The document is too large or none the standard describes.
     *
     * @since 2.3.0
     */
    Malformed,

    /**
     * The document speaks of another resource or another issuer than the one asked for, so nothing in it counts.
     *
     * @since 2.3.0
     */
    Mismatched,

    /**
     * The server does not register clients, or refused this one.
     *
     * @since 2.3.0
     */
    Unregistered,
}
