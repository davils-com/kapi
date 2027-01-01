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

package com.davils.kapi.mcp.protocol.core

import com.davils.kore.core.annotation.DavilsInternal

/**
 * The methods of the Model Context Protocol kapi knows.
 *
 * @since 2.3.0
 */
@DavilsInternal
public object MethodNames {
    /**
     * Starts a session of a version with a handshake.
     *
     * @since 2.3.0
     */
    public const val INITIALIZE: String = "initialize"

    /**
     * Tells the server that the handshake is over.
     *
     * @since 2.3.0
     */
    public const val INITIALIZED: String = "notifications/initialized"

    /**
     * Asks whether the other side is there.
     *
     * @since 2.3.0
     */
    public const val PING: String = "ping"

    /**
     * Asks what the server speaks and offers.
     *
     * @since 2.3.0
     */
    public const val DISCOVER: String = "server/discover"

    /**
     * Lists the tools.
     *
     * @since 2.3.0
     */
    public const val LIST_TOOLS: String = "tools/list"

    /**
     * Calls a tool.
     *
     * @since 2.3.0
     */
    public const val CALL_TOOL: String = "tools/call"

    /**
     * Lists the resources.
     *
     * @since 2.3.0
     */
    public const val LIST_RESOURCES: String = "resources/list"

    /**
     * Lists the templates of resources.
     *
     * @since 2.3.0
     */
    public const val LIST_TEMPLATES: String = "resources/templates/list"

    /**
     * Reads a resource.
     *
     * @since 2.3.0
     */
    public const val READ_RESOURCE: String = "resources/read"

    /**
     * Asks for the changes of a resource, in a version with a handshake.
     *
     * @since 2.3.0
     */
    public const val SUBSCRIBE: String = "resources/subscribe"

    /**
     * Ends what [SUBSCRIBE] asked for.
     *
     * @since 2.3.0
     */
    public const val UNSUBSCRIBE: String = "resources/unsubscribe"

    /**
     * Asks for every change at once, in the version without sessions.
     *
     * @since 2.3.0
     */
    public const val LISTEN: String = "subscriptions/listen"

    /**
     * Tells which changes a server agrees to tell of, before anything else of a subscription.
     *
     * @since 2.3.0
     */
    public const val ACKNOWLEDGED: String = "notifications/subscriptions/acknowledged"

    /**
     * Asks how far a task is.
     *
     * @since 2.3.0
     */
    public const val GET_TASK: String = "tasks/get"

    /**
     * Answers the questions of a task.
     *
     * @since 2.3.0
     */
    public const val UPDATE_TASK: String = "tasks/update"

    /**
     * Ends a task.
     *
     * @since 2.3.0
     */
    public const val CANCEL_TASK: String = "tasks/cancel"

    /**
     * Tells that a task changed.
     *
     * @since 2.3.0
     */
    public const val TASK_CHANGED: String = "notifications/tasks"

    /**
     * Lists the prompts.
     *
     * @since 2.3.0
     */
    public const val LIST_PROMPTS: String = "prompts/list"

    /**
     * Renders a prompt.
     *
     * @since 2.3.0
     */
    public const val GET_PROMPT: String = "prompts/get"

    /**
     * Completes the value of an argument.
     *
     * @since 2.3.0
     */
    public const val COMPLETE: String = "completion/complete"

    /**
     * Asks the user of the client.
     *
     * @since 2.3.0
     */
    public const val ELICIT: String = "elicitation/create"

    /**
     * Asks the model of the client for a message.
     *
     * @since 2.3.0
     */
    public const val SAMPLE: String = "sampling/createMessage"

    /**
     * Lists the folders the client works in.
     *
     * @since 2.3.0
     */
    public const val LIST_ROOTS: String = "roots/list"

    /**
     * Tells how far a request is.
     *
     * @since 2.3.0
     */
    public const val PROGRESS: String = "notifications/progress"

    /**
     * Says how much a client wants to hear, in a version with a handshake.
     *
     * @since 2.3.0
     */
    public const val SET_LOG_LEVEL: String = "logging/setLevel"

    /**
     * Tells what a server says about a request.
     *
     * @since 2.3.0
     */
    public const val LOGGED: String = "notifications/message"

    /**
     * Gives up a request.
     *
     * @since 2.3.0
     */
    public const val CANCELLED: String = "notifications/cancelled"

    /**
     * Tells the client that the tools changed.
     *
     * @since 2.3.0
     */
    public const val TOOLS_CHANGED: String = "notifications/tools/list_changed"

    /**
     * Tells the client that the prompts changed.
     *
     * @since 2.3.0
     */
    public const val PROMPTS_CHANGED: String = "notifications/prompts/list_changed"

    /**
     * Tells the client that the resources or their templates changed.
     *
     * @since 2.3.0
     */
    public const val RESOURCES_CHANGED: String = "notifications/resources/list_changed"

    /**
     * Tells the client that the contents of a resource changed.
     *
     * @since 2.3.0
     */
    public const val RESOURCE_UPDATED: String = "notifications/resources/updated"
}
