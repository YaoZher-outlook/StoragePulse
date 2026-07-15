package com.storagepulse.realtime;

import com.storagepulse.system.SystemMetricsService;
import lombok.RequiredArgsConstructor;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.messaging.SessionConnectedEvent;
import org.springframework.web.socket.messaging.SessionDisconnectEvent;

@Component
@RequiredArgsConstructor
public class WebSocketPresenceListener {
    private final SystemMetricsService metrics;

    @EventListener public void connected(SessionConnectedEvent event) { metrics.connected(); }
    @EventListener public void disconnected(SessionDisconnectEvent event) { metrics.disconnected(); }
}
