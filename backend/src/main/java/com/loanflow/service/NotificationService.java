package com.loanflow.service;

import com.loanflow.dto.NotificationDto;
import com.loanflow.dto.PageResponse;
import com.loanflow.entity.Notification;
import com.loanflow.exception.ResourceNotFoundException;
import com.loanflow.mapper.NotificationMapper;
import com.loanflow.repository.NotificationRepository;
import com.loanflow.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

@Service
@RequiredArgsConstructor
public class NotificationService {

    private final NotificationRepository notificationRepository;
    private final UserRepository userRepository;
    private final NotificationMapper mapper;

    @Transactional
    public Notification create(Long userId, Long applicationId, String title, String message) {
        Notification notification = Notification.builder()
                .user(userRepository.getReferenceById(userId))
                .applicationId(applicationId)
                .title(title)
                .message(message)
                .read(false)
                .createdAt(Instant.now())
                .build();
        return notificationRepository.save(notification);
    }

    @Transactional(readOnly = true)
    public PageResponse<NotificationDto> list(Long userId, Pageable pageable) {
        return PageResponse.from(notificationRepository.findByUserIdOrderByCreatedAtDesc(userId, pageable), mapper::toDto);
    }

    @Transactional(readOnly = true)
    public long unreadCount(Long userId) {
        return notificationRepository.countByUserIdAndReadFalse(userId);
    }

    @Transactional
    public NotificationDto markRead(Long userId, Long notificationId) {
        Notification n = notificationRepository.findByIdAndUserId(notificationId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Notification", notificationId));
        n.setRead(true);
        return mapper.toDto(n);
    }

    @Transactional
    public int markAllRead(Long userId) {
        return notificationRepository.markAllRead(userId);
    }
}
