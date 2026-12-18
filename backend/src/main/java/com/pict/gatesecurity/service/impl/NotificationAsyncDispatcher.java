package com.pict.gatesecurity.service.impl;

import com.pict.gatesecurity.entity.Notification;
import com.pict.gatesecurity.entity.enums.NotificationStatus;
import com.pict.gatesecurity.repository.NotificationRepository;
import com.pict.gatesecurity.service.EmailService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;

@Component
@RequiredArgsConstructor
@Slf4j
public class NotificationAsyncDispatcher {

    private final EmailService emailService;
    private final NotificationRepository notificationRepository;

    @Async("notificationExecutor")
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void sendEmailAsync(Notification notification) {
        sendEmailSync(notification);
    }

    public void sendEmailSync(Notification notification) {
        try {
            emailService.sendEmail(notification);
            notification.setStatus(NotificationStatus.SENT);
            notification.setSentAt(OffsetDateTime.now());
            log.info("Notification {} sent to {}", notification.getId(), notification.getRecipient());
        } catch (Exception e) {
            log.error("Failed to send notification {} to {}: {}",
                    notification.getId(), notification.getRecipient(), e.getMessage());
            notification.setStatus(NotificationStatus.FAILED);
            notification.setErrorMessage(e.getMessage());
            notification.setRetryCount(notification.getRetryCount() + 1);
            notification.setLastAttemptAt(OffsetDateTime.now());
        }
        notificationRepository.save(notification);
    }
}
