package com.im.netty.server;

import com.im.netty.codec.WSMessageDecoder;
import com.im.netty.codec.WSMessageEncoder;
import com.im.netty.handler.AuthHandler;
import com.im.netty.handler.ChatMessageHandler;
import com.im.netty.handler.HeartbeatHandler;
import com.im.netty.handler.MessageDispatcher;
import com.im.netty.handler.UriQueryStripHandler;
import com.im.netty.session.SessionManager;
import io.netty.bootstrap.ServerBootstrap;
import io.netty.channel.ChannelInitializer;
import io.netty.channel.ChannelOption;
import io.netty.channel.EventLoopGroup;
import io.netty.channel.nio.NioEventLoopGroup;
import io.netty.channel.socket.SocketChannel;
import io.netty.channel.socket.nio.NioServerSocketChannel;
import io.netty.handler.codec.http.HttpObjectAggregator;
import io.netty.handler.codec.http.HttpServerCodec;
import io.netty.handler.codec.http.websocketx.WebSocketServerProtocolHandler;
import io.netty.handler.logging.LogLevel;
import io.netty.handler.logging.LoggingHandler;
import io.netty.handler.timeout.IdleStateHandler;
import jakarta.annotation.PreDestroy;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;

import java.util.concurrent.TimeUnit;

@Slf4j
@Component
@RequiredArgsConstructor
public class NettyWebSocketServer implements CommandLineRunner {

    @Value("${netty.websocket.port:9090}")
    private int port;

    @Value("${netty.websocket.path:/ws}")
    private String wsPath;

    @Value("${netty.websocket.reader-idle-time:60}")
    private int readerIdleTime;

    private final SessionManager sessionManager;
    private final AuthHandler authHandler;
    private final HeartbeatHandler heartbeatHandler;
    private final MessageDispatcher messageDispatcher;
    private final ChatMessageHandler chatMessageHandler;

    private EventLoopGroup bossGroup;
    private EventLoopGroup workerGroup;

    @Override
    public void run(String... args) {
        bossGroup = new NioEventLoopGroup(1);
        workerGroup = new NioEventLoopGroup();

        try {
            ServerBootstrap bootstrap = new ServerBootstrap();
            bootstrap.group(bossGroup, workerGroup)
                    .channel(NioServerSocketChannel.class)
                    .handler(new LoggingHandler(LogLevel.INFO))
                    .childHandler(new ChannelInitializer<SocketChannel>() {
                        @Override
                        protected void initChannel(SocketChannel ch) {
                            ch.pipeline()
                                    .addLast(new HttpServerCodec())
                                    .addLast(new HttpObjectAggregator(65536))
                                    .addLast(authHandler)
                                    .addLast(new UriQueryStripHandler())
                                    .addLast(new WebSocketServerProtocolHandler(wsPath))
                                    .addLast(new IdleStateHandler(readerIdleTime, 0, 0, TimeUnit.SECONDS))
                                    .addLast(new WSMessageDecoder())
                                    .addLast(heartbeatHandler)
                                    .addLast(messageDispatcher)
                                    .addLast(chatMessageHandler)
                                    .addLast(new WSMessageEncoder());
                        }
                    })
                    .option(ChannelOption.SO_BACKLOG, 128)
                    .childOption(ChannelOption.SO_KEEPALIVE, true);

            bootstrap.bind(port).sync();
            log.info("Netty WebSocket 服务启动成功，端口: {}", port);
        } catch (InterruptedException e) {
            log.error("Netty 服务启动失败", e);
            Thread.currentThread().interrupt();
        }
    }

    @PreDestroy
    public void shutdown() {
        log.info("Netty WebSocket 服务正在关闭...");
        if (bossGroup != null) {
            bossGroup.shutdownGracefully();
        }
        if (workerGroup != null) {
            workerGroup.shutdownGracefully();
        }
    }
}
