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

package com.davils.kapi.runtime.server.local

import com.davils.kore.core.annotation.DavilsInternal

/**
 * Why a [LocalRequest] has no answer.
 *
 * @since 2.3.0
 */
@DavilsInternal
public enum class LocalFailure {
    /**
     * The routes have no such operation, or its path is another one.
     *
     * @since 2.3.0
     */
    Unknown,

    /**
     * The answer is larger than allowed.
     *
     * @since 2.3.0
     */
    TooLarge,

    /**
     * The answer broke off.
     *
     * @since 2.3.0
     */
    Broken,
}
