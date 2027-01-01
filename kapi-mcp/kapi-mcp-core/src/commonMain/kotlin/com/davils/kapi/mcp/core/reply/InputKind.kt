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

package com.davils.kapi.mcp.core.reply

/**
 * What a server may ask a client for.
 *
 * @since 2.3.0
 */
public enum class InputKind {
    /**
     * Input of a person.
     *
     * @since 2.3.0
     */
    Form,

    /**
     * That a person visits an address.
     *
     * @since 2.3.0
     */
    Link,

    /**
     * A message of the model of the client. The version 2026-07-28 of the protocol advises against it.
     *
     * @since 2.3.0
     */
    Sampling,

    /**
     * The folders the client works in. The version 2026-07-28 of the protocol advises against it.
     *
     * @since 2.3.0
     */
    Roots,
}
