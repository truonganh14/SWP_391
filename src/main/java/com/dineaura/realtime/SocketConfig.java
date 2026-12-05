package com.dineaura.realtime;

import io.socket.engineio.server.EngineIoServer;
import io.socket.engineio.server.EngineIoWebSocket;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.websocket.CloseReason;
import jakarta.websocket.Endpoint;
import jakarta.websocket.EndpointConfig;
import jakarta.websocket.HandshakeResponse;
import jakarta.websocket.MessageHandler;
import jakarta.websocket.Session;
import jakarta.websocket.server.HandshakeRequest;
import jakarta.websocket.server.ServerEndpointConfig;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.web.servlet.ServletRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.socket.server.standard.ServerEndpointExporter;
import org.springframework.web.socket.server.standard.ServerEndpointRegistration;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Gan Socket.IO vao Tomcat tai /socket.io/ (chung port API):
 * - long-polling: servlet /socket.io/* (async) goi EngineIoServer.handleRequest
 * - websocket:   endpoint Jakarta WebSocket /socket.io/ chuyen tiep sang EngineIoServer.handleWebSocket
 */
@Configuration
@ConditionalOnProperty(prefix = "app.socket", name = "enabled", havingValue = "true", matchIfMissing = true)
public class SocketConfig {
    public static final String PATH = "/socket.io/";
    private static final String HEADERS_KEY = "engineio.headers";

    @Bean
    public ServletRegistrationBean<HttpServlet> engineIoServlet(SocketServer socketServer) {
        HttpServlet servlet = new HttpServlet() {
            @Override
            protected void service(HttpServletRequest req, HttpServletResponse resp) throws IOException {
                EngineIoServer engine = socketServer.engine();
                if (engine == null) {
                    resp.sendError(HttpServletResponse.SC_NOT_FOUND);
                    return;
                }
                engine.handleRequest(req, resp);
            }
        };
        ServletRegistrationBean<HttpServlet> bean = new ServletRegistrationBean<>(servlet, PATH + "*");
        bean.setName("engineIoServlet");
        bean.setAsyncSupported(true);
        bean.setLoadOnStartup(1);
        return bean;
    }

    @Bean
    public ServerEndpointExporter serverEndpointExporter() {
        return new ServerEndpointExporter();
    }

    @Bean
    public ServerEndpointRegistration engineIoWebSocketEndpoint(SocketServer socketServer) {
        return new ServerEndpointRegistration(PATH, new EngineIoEndpoint(socketServer)) {
            @Override
            public boolean checkOrigin(String originHeaderValue) {
                return socketServer.originAllowed(originHeaderValue);
            }

            @Override
            public void modifyHandshake(ServerEndpointConfig sec, HandshakeRequest request, HandshakeResponse response) {
                // Tomcat cap userProperties rieng cho tung ket noi, nen luu header vao day an toan.
                sec.getUserProperties().put(HEADERS_KEY, Map.copyOf(request.getHeaders()));
            }
        };
    }

    /** Endpoint dung chung cho moi ket noi; trang thai tung ket noi nam trong EngineIoWebSocket rieng. */
    private static final class EngineIoEndpoint extends Endpoint {
        private final SocketServer socketServer;

        EngineIoEndpoint(SocketServer socketServer) {
            this.socketServer = socketServer;
        }

        @Override
        public void onOpen(Session session, EndpointConfig config) {
            EngineIoServer engine = socketServer.engine();
            if (engine == null) {
                closeQuietly(session);
                return;
            }
            session.setMaxTextMessageBufferSize(1024 * 1024);
            session.setMaxBinaryMessageBufferSize(1024 * 1024);
            @SuppressWarnings("unchecked")
            Map<String, List<String>> headers = (Map<String, List<String>>) config.getUserProperties()
                    .getOrDefault(HEADERS_KEY, Map.of());
            JakartaEngineIoWebSocket socket = new JakartaEngineIoWebSocket(session, headers);
            session.getUserProperties().put(JakartaEngineIoWebSocket.class.getName(), socket);
            session.addMessageHandler(String.class, (MessageHandler.Whole<String>) msg -> socket.emit("message", msg));
            session.addMessageHandler(ByteBuffer.class, (MessageHandler.Whole<ByteBuffer>) buf -> {
                byte[] bytes = new byte[buf.remaining()];
                buf.get(bytes);
                socket.emit("message", (Object) bytes);
            });
            engine.handleWebSocket(socket);
        }

        @Override
        public void onClose(Session session, CloseReason closeReason) {
            JakartaEngineIoWebSocket socket = socketOf(session);
            if (socket != null) {
                socket.emit("close");
            }
        }

        @Override
        public void onError(Session session, Throwable error) {
            JakartaEngineIoWebSocket socket = socketOf(session);
            if (socket != null) {
                socket.emit("error", "write error", error.getMessage());
            }
        }

        private static JakartaEngineIoWebSocket socketOf(Session session) {
            return (JakartaEngineIoWebSocket) session.getUserProperties().get(JakartaEngineIoWebSocket.class.getName());
        }
    }

    /** Cau noi giua Jakarta WebSocket Session va engine.io. Ghi duoc dong bo vi nhieu luong cung gui. */
    private static final class JakartaEngineIoWebSocket extends EngineIoWebSocket {
        private final Session session;
        private final Map<String, String> query = new HashMap<>();
        private final Map<String, List<String>> headers;

        JakartaEngineIoWebSocket(Session session, Map<String, List<String>> headers) {
            this.session = session;
            this.headers = headers;
            session.getRequestParameterMap().forEach((k, v) -> {
                if (v != null && !v.isEmpty()) {
                    query.put(k, v.get(0));
                }
            });
        }

        @Override
        public Map<String, String> getQuery() {
            return query;
        }

        @Override
        public Map<String, List<String>> getConnectionHeaders() {
            return headers;
        }

        @Override
        public synchronized void write(String message) throws IOException {
            if (session.isOpen()) {
                session.getBasicRemote().sendText(message);
            }
        }

        @Override
        public synchronized void write(byte[] message) throws IOException {
            if (session.isOpen()) {
                session.getBasicRemote().sendBinary(ByteBuffer.wrap(message));
            }
        }

        @Override
        public void close() {
            closeQuietly(session);
        }
    }

    private static void closeQuietly(Session session) {
        try {
            session.close();
        } catch (IOException ignored) {
            // da dong
        }
    }
}
