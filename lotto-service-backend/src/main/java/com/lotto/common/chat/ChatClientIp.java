package com.lotto.common.chat;

import com.lotto.common.properties.ChatProperties;

import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.UnknownHostException;
import java.util.Arrays;
import java.util.List;

import org.springframework.stereotype.Component;
import org.springframework.web.socket.WebSocketSession;

@Component
public class ChatClientIp {

    private final String clientIpHeader;
    private final List<Cidr> trustedProxies;

    public ChatClientIp(final ChatProperties properties) {
        clientIpHeader = properties.clientIpHeader();
        trustedProxies = properties.trustedProxies()
                .stream()
                .map(Cidr::parse)
                .toList();
    }

    InetAddress resolve(final WebSocketSession session) {
        final InetSocketAddress remote = session.getRemoteAddress();
        final InetAddress peer = remote == null ? null : remote.getAddress();
        if (peer == null || trustedProxies.stream().noneMatch(cidr -> cidr.matches(peer))) {
            return peer;
        }
        final List<String> headers = session.getHandshakeHeaders().get(clientIpHeader);
        if (headers == null || headers.size() != 1) {
            return peer;
        }
        try {
            return parseIp(headers.get(0));
        } catch (final IllegalArgumentException invalid) {
            return peer;
        }
    }

    static InetAddress parseIp(final String address) {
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

    private record Cidr(byte[] address, int prefix) {

        private static Cidr parse(final String cidr) {
            try {
                final String[] parts = cidr.strip().split("/", -1);
                if (parts.length != 2) {
                    throw new IllegalArgumentException();
                }
                final byte[] address = parseIp(parts[0]).getAddress();
                final int prefix = Integer.parseInt(parts[1]);
                if (prefix < 0 || prefix > address.length * Byte.SIZE) {
                    throw new IllegalArgumentException();
                }
                return new Cidr(address, prefix);
            } catch (final IllegalArgumentException invalid) {
                throw new IllegalArgumentException("lotto.chat.trusted-proxies: " + cidr, invalid);
            }
        }

        private boolean matches(final InetAddress peer) {
            final byte[] other = peer.getAddress();
            final int bytes = prefix / Byte.SIZE;
            final int bits = prefix % Byte.SIZE;
            if (address.length != other.length || !Arrays.equals(address, 0, bytes, other, 0, bytes)) {
                return false;
            }
            return bits == 0 || ((address[bytes] ^ other[bytes]) & (0xff << (Byte.SIZE - bits))) == 0;
        }
    }
}
