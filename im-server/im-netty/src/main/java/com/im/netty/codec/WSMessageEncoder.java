package com.im.netty.codec;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.module.SimpleModule;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import com.im.common.protocol.WSMessage;
import io.netty.channel.ChannelHandlerContext;
import io.netty.handler.codec.MessageToMessageEncoder;
import io.netty.handler.codec.http.websocketx.TextWebSocketFrame;
import lombok.extern.slf4j.Slf4j;

import java.util.List;

@Slf4j
public class WSMessageEncoder extends MessageToMessageEncoder<WSMessage> {

    // Long/long 统一序列化为 String，避免前端 JavaScript 大数精度丢失
    private static final ObjectMapper MAPPER = new ObjectMapper()
            .registerModule(new SimpleModule()
                    .addSerializer(Long.class, ToStringSerializer.instance)
                    .addSerializer(Long.TYPE, ToStringSerializer.instance));

    @Override
    protected void encode(ChannelHandlerContext ctx, WSMessage message,
                          List<Object> out) throws Exception {
        String json = MAPPER.writeValueAsString(message);
        log.debug("编码出站消息: type={}, channelId={}, 长度={}",
                message.getType(), ctx.channel().id().asShortText(), json.length());
        out.add(new TextWebSocketFrame(json));
    }
}
