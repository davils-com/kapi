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

package com.davils.kapi.runtime.server.fixture

import io.netty.bootstrap.Bootstrap
import io.netty.buffer.Unpooled
import io.netty.channel.Channel
import io.netty.channel.ChannelHandler
import io.netty.channel.ChannelHandlerContext
import io.netty.channel.ChannelInitializer
import io.netty.channel.MultiThreadIoEventLoopGroup
import io.netty.channel.SimpleChannelInboundHandler
import io.netty.channel.nio.NioIoHandler
import io.netty.channel.socket.nio.NioSocketChannel
import io.netty.handler.codec.http2.DefaultHttp2DataFrame
import io.netty.handler.codec.http2.DefaultHttp2Headers
import io.netty.handler.codec.http2.DefaultHttp2HeadersFrame
import io.netty.handler.codec.http2.Http2DataFrame
import io.netty.handler.codec.http2.Http2FrameCodecBuilder
import io.netty.handler.codec.http2.Http2Headers
import io.netty.handler.codec.http2.Http2HeadersFrame
import io.netty.handler.codec.http2.Http2MultiplexHandler
import io.netty.handler.codec.http2.Http2ResetFrame
import io.netty.handler.codec.http2.Http2StreamChannelBootstrap
import io.netty.handler.codec.http2.Http2StreamFrame
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit

private const val PATIENCE: Long = 10

private const val HOST: String = "127.0.0.1"

private const val POST: String = "POST"

private val nothing: ChannelInitializer<Channel> = object : ChannelInitializer<Channel>() {
    override fun initChannel(channel: Channel): Unit = Unit
}

private val preface: ChannelInitializer<Channel> = object : ChannelInitializer<Channel>() {
    override fun initChannel(channel: Channel) {
        val _ = channel.pipeline().addLast(Http2FrameCodecBuilder.forClient().build(), Http2MultiplexHandler(nothing))
    }
}

private fun waiting(status: LinkedBlockingQueue<Int>): SimpleChannelInboundHandler<Http2StreamFrame> =
    object : SimpleChannelInboundHandler<Http2StreamFrame>() {
        override fun channelRead0(context: ChannelHandlerContext, frame: Http2StreamFrame) {
            val head = frame as? Http2HeadersFrame ?: return
            status.put("${head.headers().status()}".toInt())
        }
    }

private fun ending(resets: LinkedBlockingQueue<Boolean>): SimpleChannelInboundHandler<Http2StreamFrame> =
    object : SimpleChannelInboundHandler<Http2StreamFrame>() {
        override fun channelRead0(context: ChannelHandlerContext, frame: Http2StreamFrame) {
            val isLastData = (frame as? Http2DataFrame)?.isEndStream == true
            val isLastHead = (frame as? Http2HeadersFrame)?.isEndStream == true
            if (isLastData || isLastHead) resets.put(false)
        }

        override fun userEventTriggered(context: ChannelHandlerContext, event: Any) {
            if (event is Http2ResetFrame) resets.put(true)
        }
    }

private fun <T : Any> LinkedBlockingQueue<T>.next(): T =
    requireNotNull(poll(PATIENCE, TimeUnit.SECONDS)) { "The server answered nothing in time" }

private fun headOf(method: String, authority: String, path: String): Http2Headers {
    val head = DefaultHttp2Headers()
    val _ = head.method(method).scheme("http")
    val _ = head.authority(authority).path(path)
    return head
}

private suspend fun <R> streamed(
    port: Int,
    handler: ChannelHandler,
    dispatcher: CoroutineDispatcher = Dispatchers.IO,
    block: suspend (Channel) -> R,
): R = withContext(dispatcher) {
    MultiThreadIoEventLoopGroup(1, NioIoHandler.newFactory()).use { group ->
        try {
            val bootstrap = Bootstrap()
            val prepared = bootstrap.group(group).channel(NioSocketChannel::class.java)
            val connecting = prepared.handler(preface).connect(HOST, port)
            val connection = connecting.sync().channel()
            val streams = Http2StreamChannelBootstrap(connection)
            val opening = streams.handler(handler).open()
            block(opening.sync().now)
        } finally {
            val _ = group.shutdownGracefully(0, 0, TimeUnit.SECONDS)
        }
    }
}

internal suspend fun statusOverHttp2(
    port: Int,
    authority: String,
    path: String,
    fields: List<Pair<String, String>>,
): Int {
    val status = LinkedBlockingQueue<Int>()
    return streamed(port, waiting(status)) { stream ->
        val head = headOf(method = POST, authority = authority, path = path)
        fields.forEach { [name, value] -> val _ = head.add(name.lowercase(), value) }
        val _ = stream.writeAndFlush(DefaultHttp2HeadersFrame(head, true)).sync()
        status.next()
    }
}

internal suspend fun isResetOverHttp2(port: Int, path: String): Boolean {
    val resets = LinkedBlockingQueue<Boolean>()
    return streamed(port, ending(resets)) { stream ->
        val head = headOf(method = "GET", authority = HOST, path = path)
        val _ = stream.writeAndFlush(DefaultHttp2HeadersFrame(head, true)).sync()
        resets.next()
    }
}

internal suspend fun abandonedOverHttp2(port: Int, path: String, part: String, awaited: suspend () -> Unit): Unit =
    streamed(port, nothing) { stream ->
        val head = headOf(method = POST, authority = HOST, path = path)
        val _ = head.add("content-type", "application/octet-stream")
        val _ = stream.writeAndFlush(DefaultHttp2HeadersFrame(head, false)).sync()
        val content = Unpooled.wrappedBuffer(part.encodeToByteArray())
        val _ = stream.writeAndFlush(DefaultHttp2DataFrame(content, false)).sync()
        awaited()
    }
