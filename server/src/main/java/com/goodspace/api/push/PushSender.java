package com.goodspace.api.push;

import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.task.TaskRejectedException;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.web.client.RestClientException;

/** Sends push notifications in the background. They are not retried, because every ticket event is also emailed. */
@Component
class PushSender {
    private static final Logger log = LoggerFactory.getLogger(PushSender.class);

    private final PushDevices devices;
    private final FirebaseClient firebase;
    private final ThreadPoolTaskExecutor background = new ThreadPoolTaskExecutor();

    PushSender(PushDevices devices, FirebaseClient firebase) {
        this.devices = devices;
        this.firebase = firebase;
        background.setCorePoolSize(2);
        background.setQueueCapacity(500);
        background.setThreadNamePrefix("push-");
        background.setWaitForTasksToCompleteOnShutdown(true);
        background.setAwaitTerminationSeconds(20);
        background.initialize();
    }

    @PreDestroy
    void stop() {
        background.shutdown();
    }

    @TransactionalEventListener
    void send(PushMessage message) {
        if (!firebase.configured()) {
            return;
        }
        try {
            background.execute(() -> message.userIds().forEach(userId -> sendTo(userId, message)));
        } catch (TaskRejectedException exception) {
            log.warn("Too busy to send push notifications about ticket {}.", message.ticketId());
        }
    }

    private void sendTo(long userId, PushMessage message) {
        for (String token : devices.tokensOf(userId)) {
            try {
                if (!firebase.send(token, message)) {
                    devices.removeUnreachable(token);
                }
            } catch (RestClientException exception) {
                log.warn("Could not send a push notification about ticket {} to user {}: {}",
                        message.ticketId(), userId, exception.getMessage());
            }
        }
    }
}
