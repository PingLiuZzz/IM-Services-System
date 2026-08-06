package com.im.netty.handler;

import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInboundHandlerAdapter;
import io.netty.handler.codec.http.FullHttpRequest;
import lombok.extern.slf4j.Slf4j;

/**
 * 剥离 FullHttpRequest URI 中的查询字符串。
 * 解决 WebSocketServerProtocolHandler 无法匹配带 ?token=xxx 的 URI 问题。
 */
@Slf4j
public class UriQueryStripHandler extends ChannelInboundHandlerAdapter {

    @Override
    public void channelRead(ChannelHandlerContext ctx, Object msg) throws Exception {
        if (msg instanceof FullHttpRequest request) {
            String uri = request.uri();
            int queryIndex = uri.indexOf('?');
            if (queryIndex >= 0) {
                request.setUri(uri.substring(0, queryIndex));
            }
        }
        super.channelRead(ctx, msg);
    }
}
