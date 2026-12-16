package com.school.doceval.notification;

import com.school.doceval.security.CurrentUser;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

@ControllerAdvice
public class GlobalNotificationAdvice {

    private final NotificationRepository notificationRepository;

    public GlobalNotificationAdvice(NotificationRepository notificationRepository) {
        this.notificationRepository = notificationRepository;
    }

    @ModelAttribute("unreadNotificationCount")
    public long unreadNotificationCount(@AuthenticationPrincipal CurrentUser currentUser) {
        if (currentUser == null || currentUser.getId() == null) {
            return 0L;
        }
        try {
            return notificationRepository.countByUserIdAndReadAtIsNull(currentUser.getId());
        } catch (Exception e) {
            return 0L;
        }
    }
}
