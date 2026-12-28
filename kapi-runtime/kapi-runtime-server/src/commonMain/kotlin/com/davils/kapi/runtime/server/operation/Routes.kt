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

package com.davils.kapi.runtime.server.operation

import com.davils.kapi.runtime.server.channel.ChannelEndpoint

/**
 * What a generated server class offers to be mounted into the routing of an application: its operations and its
 * WebSocket channels.
 *
 * An application mounts it with [mount][com.davils.kapi.runtime.server.mount], such as
 * `routing { mount(PetsRoutes(service)) }`. An implementation returns the same lists every time.
 *
 * @since 1.0.0
 */
public interface Routes {
    /**
     * The operations, each served on its method and path template.
     *
     * @since 1.0.0
     */
    public val operations: List<Operation>

    /**
     * The WebSocket channels, each served on its path; none by default.
     *
     * @since 1.0.0
     */
    public val channels: List<ChannelEndpoint<*, *>> get() = emptyList()

    /**
     * The OpenAPI document the routes were generated from, for an application that serves it; `null` by default.
     *
     * Generated routes have one when the generator was given the artifact `Document`, except those that receive the
     * webhooks and callbacks of a document, which describes the API of someone else. The routes of all groups of one
     * document share one instance, so an application tells by its identity which operations it can reduce it to at
     * once. Nothing serves it by itself: [mount][com.davils.kapi.runtime.server.mount] adds no route for it.
     *
     * @since 2.2.0
     */
    public val document: ApiDocument? get() = null
}
