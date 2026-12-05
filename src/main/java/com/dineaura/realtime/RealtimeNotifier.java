package com.dineaura.realtime;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.Objects;
import java.util.Set;

/**
 * Phat su kien toi cac phong. SocketServer chuyen payload sang JSON bang ObjectMapper cua Spring
 * de giong het response REST (_id, ngay dang ISO...). Loi socket khong lam hong request.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class RealtimeNotifier {
    private final SocketServer socketServer;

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
            socketServer.emitToRooms(event, data, targets);
        } catch (RuntimeException e) {
            log.warn("Socket emit '{}' failed: {}", event, e.getMessage());
        }
    }
}
