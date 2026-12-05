package com.dineaura.realtime;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.Objects;
import java.util.Set;

/**
 * Phat su kien toi cac phong. Payload duoc chuyen sang Map/List bang ObjectMapper cua Spring
 * de JSON giong het response REST (_id, ngay dang ISO...). Loi socket khong lam hong request.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class RealtimeNotifier {
    private final SocketServer socketServer;
    private final ObjectMapper objectMapper;

    public void emit(String event, Object data, String... rooms) {
        emit(event, data, java.util.Arrays.asList(rooms));
    }

    public void emit(String event, Object data, Collection<String> rooms) {
        Set<String> targets = new LinkedHashSet<>();
        rooms.stream().filter(Objects::nonNull).filter(r -> !r.endsWith(":null")).forEach(targets::add);
        if (targets.isEmpty()) {
            return;
        }
        try {
            Object payload = data == null ? null : objectMapper.convertValue(data, Object.class);
            socketServer.emitToRooms(event, payload, targets);
        } catch (RuntimeException e) {
            log.warn("Socket emit '{}' failed: {}", event, e.getMessage());
        }
    }
}
