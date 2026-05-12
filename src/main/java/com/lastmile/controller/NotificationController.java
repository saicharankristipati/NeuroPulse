package com.lastmile.controller;

import com.lastmile.dto.NotificationDto;
import com.lastmile.repository.NotificationRepository;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/notifications")
public class NotificationController {

    private final NotificationRepository notificationRepository;

    public NotificationController(NotificationRepository notificationRepository) {
        this.notificationRepository = notificationRepository;
    }

    @GetMapping
    public List<NotificationDto> list(@RequestParam(name = "all", defaultValue = "false") boolean all) {
        var src = all
                ? notificationRepository.findAllByOrderByCreatedAtDesc()
                : notificationRepository.findByReadFalseOrderByCreatedAtDesc();
        return src.stream().map(NotificationDto::from).toList();
    }

    @GetMapping("/count")
    public Map<String, Long> unreadCount() {
        return Map.of("unread", notificationRepository.countByReadFalse());
    }

    @PostMapping("/{id}/acknowledge")
    public ResponseEntity<NotificationDto> acknowledge(@PathVariable Long id) {
        return notificationRepository.findById(id)
                .map(n -> {
                    n.setRead(true);
                    n.setAcknowledgedAt(Instant.now());
                    notificationRepository.save(n);
                    return ResponseEntity.ok(NotificationDto.from(n));
                })
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        if (!notificationRepository.existsById(id)) {
            return ResponseEntity.notFound().build();
        }
        notificationRepository.deleteById(id);
        return ResponseEntity.noContent().build();
    }
}
