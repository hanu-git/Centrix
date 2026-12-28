package com.goodspace.api.push;

import com.goodspace.api.push.PushDevices.PushDevice;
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
    private final ApnsClient apns;
    private final ThreadPoolTaskExecutor background = new ThreadPoolTaskExecutor();

    PushSender(PushDevices devices, FirebaseClient firebase, ApnsClient apns) {
        this.devices = devices;
        this.firebase = firebase;
        this.apns = apns;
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
        if (!firebase.configured() && !apns.configured()) {
            return;
        }
        try {
            background.execute(() -> message.userIds().forEach(userId -> sendTo(userId, message)));
        } catch (TaskRejectedException exception) {
            log.warn("Too busy to send push notifications about ticket {}.", message.ticketId());
        }
    }

    private void sendTo(long userId, PushMessage message) {
        for (PushDevice device : devices.devicesOf(userId)) {
            try {
                if (device.service() == PushService.FIREBASE) {
                    sendToAndroid(device, message);
                } else {
                    sendToApple(device, message);
                }
            } catch (RestClientException | ApnsClient.ApnsException exception) {
                log.warn("Could not send a push notification about ticket {} to user {}: {}",
                        message.ticketId(), userId, exception.getMessage());
            }
        }
    }

    private void sendToAndroid(PushDevice device, PushMessage message) {
        if (firebase.configured() && !firebase.send(device.token(), message)) {
            devices.removeUnreachable(device.token());
        }
    }

    private void sendToApple(PushDevice device, PushMessage message) {
        if (!apns.configured()) {
            return;
        }
        switch (apns.send(device.token(), device.service(), message)) {
            case DELIVERED -> { }
            case DELIVERED_TO_SANDBOX -> devices.moveToSandbox(device.token());
            case UNREACHABLE -> devices.removeUnreachable(device.token());
        }
    }
}
