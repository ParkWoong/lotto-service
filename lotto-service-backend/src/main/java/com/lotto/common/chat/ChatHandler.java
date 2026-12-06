package com.lotto.common.chat;

import com.lotto.common.exception.ErrorCode;
import com.lotto.common.exception.LottoException;
import com.lotto.common.properties.ChatProperties;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.UnknownHostException;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

import org.springframework.context.MessageSource;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.TextWebSocketHandler;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@Slf4j
@Component
@RequiredArgsConstructor
public class ChatHandler extends TextWebSocketHandler {

    private final ChatProperties properties;
    private final ObjectMapper mapper;
    private final MessageSource messages;
    private final Clock clock;
    private final Deque<ChatMessage> history = new ArrayDeque<>();
    private final Map<InetAddress, Instant> bans = new HashMap<>();
    private final Map<InetAddress, Instant> nextAllowed = new HashMap<>();
    private final Map<String, WebSocketSession> sessions = new HashMap<>();

    @Override
    public synchronized void afterConnectionEstablished(final WebSocketSession session) throws IOException {
        final Instant now = clock.instant();
        prune(now);
        final InetAddress ip = remoteIp(session);
        if (ip == null) {
            session.close(CloseStatus.POLICY_VIOLATION);
            return;
        }
        if (bans.containsKey(ip)) {
            error(session, ChatError.BANNED);
            session.close(CloseStatus.POLICY_VIOLATION);
            return;
        }
        if (send(session, Map.of("type", "HISTORY", "messages", List.copyOf(history)))) {
            sessions.put(session.getId(), session);
            log.info("[CHAT] action: connected, ip: ***");
        }
    }

    @Override
    protected synchronized void handleTextMessage(final WebSocketSession session, final TextMessage payload) {
        if (!sessions.containsKey(session.getId())) {
            return;
        }
        final Instant now = clock.instant();
        prune(now);
        final InetAddress ip = remoteIp(session);
        if (bans.containsKey(ip)) {
            error(session, ChatError.BANNED);
            return;
        }
        if (nextAllowed.containsKey(ip)) {
            error(session, ChatError.RATE_LIMITED);
            return;
        }

        final JsonNode input;
        try {
            input = mapper.readTree(payload.getPayload());
        } catch (final JacksonException malformed) {
            error(session, ChatError.INVALID_MESSAGE);
            return;
        }
        if (input == null || !"SEND".equals(text(input.path("type")))) {
            error(session, ChatError.INVALID_MESSAGE);
            return;
        }

        final String nickname = text(input.path("nickname")).strip();
        final String rawText = text(input.path("text"));
        final ChatError violation = validate(nickname, rawText);
        if (violation != null) {
            error(session, violation);
            return;
        }

        final ChatMessage message = new ChatMessage(UUID.randomUUID().toString(), nickname, rawText.strip(), now);
        history.addLast(message);
        // 접속 때 보내는 개수보다 많이 들고 있을 이유가 없다.
        while (history.size() > properties.historyLimit()) {
            history.removeFirst();
        }
        nextAllowed.put(ip, now.plus(properties.messageInterval()));
        broadcast(Map.of("type", "MESSAGE", "id", message.id(), "nickname", message.nickname(),
                "text", message.text(), "sentAt", message.sentAt()));
    }

    @Override
    public synchronized void afterConnectionClosed(final WebSocketSession session, final CloseStatus status) {
        sessions.remove(session.getId());
    }

    @Override
    public synchronized void handleTransportError(final WebSocketSession session, final Throwable failure) {
        discard(session);
    }

    public synchronized void delete(final String id) {
        prune(clock.instant());
        if (!history.removeIf(message -> message.id().equals(id))) {
            throw new LottoException(ErrorCode.NOT_FOUND);
        }
        broadcast(Map.of("type", "DELETED", "id", id));
        log.info("[CHAT] action: deleted, id: {}", id);
    }

    public synchronized void ban(final String address) {
        final Instant now = clock.instant();
        prune(now);
        bans.put(parseIp(address), now.plus(properties.banDuration()));
        log.info("[CHAT] action: banned, ip: ***");
    }

    private ChatError validate(final String nickname, final String body) {
        if (nickname.isBlank() || body.isBlank()
                || nickname.codePointCount(0, nickname.length()) > properties.maxNicknameLength()) {
            return ChatError.INVALID_MESSAGE;
        }
        if (body.codePointCount(0, body.length()) > properties.maxMessageLength()) {
            return ChatError.TOO_LONG;
        }
        if (properties.linkPattern().matcher(body).find() || properties.linkPattern().matcher(nickname).find()) {
            return ChatError.LINK_NOT_ALLOWED;
        }
        final String content = (nickname + "\n" + body).toLowerCase(Locale.ROOT);
        return properties.blockedWords().stream()
                .anyMatch(word -> content.contains(word.toLowerCase(Locale.ROOT))) ? ChatError.BLOCKED_WORD : null;
    }

    private void prune(final Instant now) {
        history.removeIf(message -> !message.sentAt().plus(properties.retention()).isAfter(now));
        bans.values().removeIf(expiry -> !expiry.isAfter(now));
        nextAllowed.values().removeIf(expiry -> !expiry.isAfter(now));
    }

    private void broadcast(final Object event) {
        final TextMessage payload = new TextMessage(mapper.writeValueAsString(event));
        for (final WebSocketSession session : List.copyOf(sessions.values())) {
            send(session, payload);
        }
    }

    private void error(final WebSocketSession session, final ChatError code) {
        final String key = "chat." + code.name().toLowerCase(Locale.ROOT).replace('_', '-');
        final String message = messages.getMessage(key,
                new Object[] {code == ChatError.TOO_LONG ? properties.maxMessageLength() : properties.maxNicknameLength()},
                Locale.KOREAN);
        send(session, Map.of("type", "ERROR", "code", code.name(), "message", message));
    }

    private boolean send(final WebSocketSession session, final Object event) {
        return send(session, new TextMessage(mapper.writeValueAsString(event)));
    }

    private boolean send(final WebSocketSession session, final TextMessage message) {
        try {
            session.sendMessage(message);
            return true;
        } catch (final IOException | IllegalStateException failure) {
            discard(session);
            return false;
        }
    }

    private void discard(final WebSocketSession session) {
        sessions.remove(session.getId());
        try {
            session.close(CloseStatus.SERVER_ERROR);
        } catch (final IOException ignored) {
            // 소켓이 이미 끊어졌다면 세션 목록만 정리한다.
        }
    }

    private String text(final JsonNode value) {
        return value.isString() ? value.stringValue() : "";
    }

    private InetAddress remoteIp(final WebSocketSession session) {
        // shortcut: 직접 연결의 원격 주소만 사용한다. 신뢰 프록시를 도입할 때 전달 헤더 정책을 추가한다.
        final InetSocketAddress remote = session.getRemoteAddress();
        return remote == null ? null : remote.getAddress();
    }

    private InetAddress parseIp(final String address) {
        if (address == null || address.isEmpty()) {
            throw new IllegalArgumentException();
        }
        try {
            if (address.indexOf(':') >= 0) {
                if (!address.chars().allMatch(ch -> ch == ':' || ch == '.'
                        || ch < 128 && Character.digit(ch, 16) >= 0)) {
                    throw new IllegalArgumentException();
                }
                return InetAddress.getByName(address);
            }
            final String[] parts = address.split("\\.", -1);
            if (parts.length != 4) {
                throw new IllegalArgumentException();
            }
            final byte[] bytes = new byte[parts.length];
            for (int i = 0; i < parts.length; i++) {
                final String part = parts[i];
                if (part.isEmpty() || part.length() > 3 || (part.length() > 1 && part.charAt(0) == '0')
                        || !part.chars().allMatch(ch -> ch >= '0' && ch <= '9')) {
                    throw new IllegalArgumentException();
                }
                final int octet = Integer.parseInt(part);
                if (octet > 255) {
                    throw new IllegalArgumentException();
                }
                bytes[i] = (byte) octet;
            }
            return InetAddress.getByAddress(bytes);
        } catch (final UnknownHostException invalid) {
            throw new IllegalArgumentException();
        }
    }

    private record ChatMessage(String id, String nickname, String text, Instant sentAt) {
    }

    private enum ChatError {
        RATE_LIMITED, TOO_LONG, BLOCKED_WORD, LINK_NOT_ALLOWED, BANNED, INVALID_MESSAGE
    }
}
