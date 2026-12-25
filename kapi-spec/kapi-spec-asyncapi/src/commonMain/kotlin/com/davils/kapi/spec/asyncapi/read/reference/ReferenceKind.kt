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

package com.davils.kapi.spec.asyncapi.read.reference

import com.davils.kapi.spec.core.model.Element
import kotlin.reflect.KClass
import com.davils.kapi.spec.asyncapi.model.binding.ChannelBindings as ChannelBindingsModel
import com.davils.kapi.spec.asyncapi.model.binding.MessageBindings as MessageBindingsModel
import com.davils.kapi.spec.asyncapi.model.binding.OperationBindings as OperationBindingsModel
import com.davils.kapi.spec.asyncapi.model.binding.ServerBindings as ServerBindingsModel
import com.davils.kapi.spec.asyncapi.model.channel.Channel as ChannelModel
import com.davils.kapi.spec.asyncapi.model.channel.Parameter as ParameterModel
import com.davils.kapi.spec.asyncapi.model.info.ExternalDocs as ExternalDocsModel
import com.davils.kapi.spec.asyncapi.model.info.Tag as TagModel
import com.davils.kapi.spec.asyncapi.model.message.CorrelationId as CorrelationIdModel
import com.davils.kapi.spec.asyncapi.model.message.Message as MessageModel
import com.davils.kapi.spec.asyncapi.model.message.MessageTrait as MessageTraitModel
import com.davils.kapi.spec.asyncapi.model.operation.Operation as OperationModel
import com.davils.kapi.spec.asyncapi.model.operation.OperationReply as OperationReplyModel
import com.davils.kapi.spec.asyncapi.model.operation.OperationTrait as OperationTraitModel
import com.davils.kapi.spec.asyncapi.model.operation.ReplyAddress as ReplyAddressModel
import com.davils.kapi.spec.asyncapi.model.schema.Schema as SchemaModel
import com.davils.kapi.spec.asyncapi.model.security.SecurityScheme as SecuritySchemeModel
import com.davils.kapi.spec.asyncapi.model.server.Server as ServerModel
import com.davils.kapi.spec.asyncapi.model.server.ServerVariable as ServerVariableModel

internal enum class ReferenceKind(val label: String, val type: KClass<out Element>) {
    Schema("a schema", SchemaModel::class),
    Server("a server", ServerModel::class),
    ServerVariable("a server variable", ServerVariableModel::class),
    Channel("a channel", ChannelModel::class),
    Operation("an operation", OperationModel::class),
    Message("a message", MessageModel::class),
    SecurityScheme("a security scheme", SecuritySchemeModel::class),
    Parameter("a parameter", ParameterModel::class),
    CorrelationId("a correlation id", CorrelationIdModel::class),
    OperationReply("a reply", OperationReplyModel::class),
    ReplyAddress("a reply address", ReplyAddressModel::class),
    ExternalDocs("external documentation", ExternalDocsModel::class),
    Tag("a tag", TagModel::class),
    OperationTrait("an operation trait", OperationTraitModel::class),
    MessageTrait("a message trait", MessageTraitModel::class),
    ServerBindings("server bindings", ServerBindingsModel::class),
    ChannelBindings("channel bindings", ChannelBindingsModel::class),
    OperationBindings("operation bindings", OperationBindingsModel::class),
    MessageBindings("message bindings", MessageBindingsModel::class),
}
