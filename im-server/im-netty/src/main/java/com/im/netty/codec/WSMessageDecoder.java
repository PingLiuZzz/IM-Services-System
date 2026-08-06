package com.im.netty.codec;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.module.SimpleModule;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import com.im.common.protocol.WSMessage;
import io.netty.channel.ChannelHandlerContext;
import io.netty.handler.codec.MessageToMessageDecoder;
import io.netty.handler.codec.http.websocketx.TextWebSocketFrame;
import lombok.extern.slf4j.Slf4j;

import java.util.List;

@Slf4j
public class WSMessageDecoder extends MessageToMessageDecoder<TextWebSocketFrame> {

    // Long/long 统一序列化为 String，与 Encoder 保持一致
    private static final ObjectMapper MAPPER = new ObjectMapper()
            .registerModule(new SimpleModule()
                    .addSerializer(Long.class, ToStringSerializer.instance)
                    .addSerializer(Long.TYPE, ToStringSerializer.instance));

    @Override
    protected void decode(ChannelHandlerContext ctx, TextWebSocketFrame frame,
                          List<Object> out) throws Exception {
        String text = frame.text();
        try {
            WSMessage message = MAPPER.readValue(text, WSMessage.class);
            log.debug("消息解码成功: type={}, channelId={}", message.getType(), ctx.channel().id().asShortText());
            out.add(message);
        } catch (Exception e) {
            log.warn("消息解码失败: {}", text, e);
        }
    }
}
