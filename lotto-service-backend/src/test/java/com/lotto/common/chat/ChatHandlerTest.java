package com.lotto.common.chat;

import com.lotto.common.properties.ChatProperties;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.net.InetSocketAddress;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

import org.junit.jupiter.api.Test;
import org.springframework.context.support.StaticMessageSource;
import org.springframework.http.HttpHeaders;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;

import tools.jackson.databind.json.JsonMapper;

class ChatHandlerTest {

    private static final String HEADER = "X-Client-IP";
    private static final TextMessage MESSAGE = new TextMessage(
            """
            {"type":"SEND","nickname":"tester","text":"hello"}
            """);

    private final List<String> sent = new ArrayList<>();

    @Test
    void trustedProxyUsesVisitorIpForRateLimitAndBan() throws Exception {
        final ChatHandler handler = handler(List.of("172.28.10.8/29"));
        final WebSocketSession first = session("first", "172.28.10.10", "203.0.113.1");
        final WebSocketSession sameVisitor = session("same", "172.28.10.11", "203.0.113.1");
        final WebSocketSession otherVisitor = session("other", "172.28.10.10", "203.0.113.2");
        handler.afterConnectionEstablished(first);
        handler.afterConnectionEstablished(sameVisitor);
        handler.afterConnectionEstablished(otherVisitor);

        handler.handleTextMessage(first, MESSAGE);
        handler.handleTextMessage(sameVisitor, MESSAGE);
        assertThat(sent.get(sent.size() - 1)).contains("RATE_LIMITED");
        handler.handleTextMessage(otherVisitor, MESSAGE);
        assertThat(sent.get(sent.size() - 1)).contains("\"type\":\"MESSAGE\"");

        handler.ban("203.0.113.1");
        final WebSocketSession reconnect = session("reconnect", "172.28.10.11", "203.0.113.1");
        handler.afterConnectionEstablished(reconnect);
        verify(reconnect).close(CloseStatus.POLICY_VIOLATION);
        assertThat(sent.get(sent.size() - 1)).contains("BANNED");
    }

    @Test
    void untrustedPeerIgnoresHeaderEvenWhenVisitorIsBanned() throws Exception {
        final ChatHandler handler = handler(List.of("172.28.10.8/29"));
        handler.ban("203.0.113.1");
        handler.afterConnectionEstablished(session("direct", "172.28.10.16", "203.0.113.1"));
        assertThat(sent).singleElement().asString().contains("HISTORY");
    }

    @Test
    void missingInvalidAndRepeatedHeadersFallBackToTrustedPeer() throws Exception {
        final ChatHandler handler = handler(List.of("2001:db8::/64"));
        handler.ban("2001:db8::a");
        handler.afterConnectionEstablished(session("visitor", "2001:db8::a", "203.0.113.1"));
        assertThat(sent).singleElement().asString().contains("HISTORY");
        for (final List<String> headers : List.of(List.<String>of(), List.of("example.org"),
                List.of("203.0.113.1, 203.0.113.2"), List.of("203.0.113.1", "203.0.113.2"))) {
            final WebSocketSession session = session("proxy", "2001:db8::a", headers.toArray(String[]::new));
            handler.afterConnectionEstablished(session);
            verify(session).close(CloseStatus.POLICY_VIOLATION);
        }
    }

    @Test
    void emptyTrustListAlwaysUsesTheDirectPeer() throws Exception {
        final ChatHandler handler = handler(List.of());
        handler.ban("172.28.10.10");
        final WebSocketSession session = session("direct", "172.28.10.10", "203.0.113.1");
        handler.afterConnectionEstablished(session);
        verify(session).close(CloseStatus.POLICY_VIOLATION);
    }

    private ChatHandler handler(final List<String> trustedProxies) {
        final ChatProperties properties = new ChatProperties("/ws/chat", Duration.ofSeconds(5), 200, 12,
                Duration.ofHours(12), 100, Duration.ofDays(1), Pattern.compile("https?://"),
                List.of(), List.of(), HEADER, trustedProxies);
        final StaticMessageSource messages = new StaticMessageSource();
        messages.setUseCodeAsDefaultMessage(true);
        return new ChatHandler(properties, JsonMapper.builder().build(), messages,
                Clock.fixed(Instant.EPOCH, ZoneOffset.UTC), new ChatClientIp(properties));
    }

    private WebSocketSession session(final String id, final String peer, final String... headers) throws Exception {
        final WebSocketSession session = mock(WebSocketSession.class);
        final HttpHeaders handshake = new HttpHeaders();
        for (final String header : headers) {
            handshake.add(HEADER, header);
        }
        when(session.getId()).thenReturn(id);
        when(session.getRemoteAddress()).thenReturn(new InetSocketAddress(peer, 12345));
        when(session.getHandshakeHeaders()).thenReturn(handshake);
        doAnswer(invocation -> {
            sent.add(invocation.getArgument(0, TextMessage.class).getPayload());
            return null;
        }).when(session).sendMessage(any(TextMessage.class));
        return session;
    }
}
