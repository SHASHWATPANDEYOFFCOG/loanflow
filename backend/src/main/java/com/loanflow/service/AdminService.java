package com.loanflow.service;

import com.loanflow.dto.*;
import com.loanflow.entity.Role;
import com.loanflow.entity.ScoreAuditLog;
import com.loanflow.entity.User;
import com.loanflow.exception.BusinessRuleException;
import com.loanflow.exception.ResourceNotFoundException;
import com.loanflow.mapper.UserMapper;
import com.loanflow.repository.ApplicationStatusHistoryRepository;
import com.loanflow.repository.ScoreAuditLogRepository;
import com.loanflow.repository.UserRepository;
import com.loanflow.security.UserPrincipal;
import jakarta.persistence.criteria.Predicate;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

@Service
@RequiredArgsConstructor
public class AdminService {

    private final UserRepository userRepository;
    private final ScoreAuditLogRepository auditRepository;
    private final ApplicationStatusHistoryRepository historyRepository;
    private final PasswordEncoder passwordEncoder;
    private final UserMapper userMapper;

    @Transactional(readOnly = true)
    public PageResponse<UserDto> users(String query, Role role, Pageable pageable) {
        Specification<User> spec = (root, q, cb) -> {
            List<Predicate> p = new ArrayList<>();
            if (role != null) {
                p.add(cb.equal(root.get("role"), role));
            }
            if (query != null && !query.isBlank()) {
                String like = "%" + query.trim().toLowerCase(Locale.ROOT) + "%";
                p.add(cb.or(cb.like(cb.lower(root.get("fullName")), like), cb.like(cb.lower(root.get("email")), like)));
            }
            return cb.and(p.toArray(Predicate[]::new));
        };
        return PageResponse.from(userRepository.findAll(spec, pageable), userMapper::toDto);
    }

    @Transactional
    public UserDto createStaff(CreateStaffRequest request) {
        String email = request.email().trim().toLowerCase(Locale.ROOT);
        if (userRepository.existsByEmailIgnoreCase(email)) {
            throw new BusinessRuleException("EMAIL_TAKEN", "An account with this email already exists");
        }
        User user = userRepository.save(User.builder()
                .fullName(request.fullName().trim())
                .email(email)
                .password(passwordEncoder.encode(request.password()))
                .role(request.role())
                .enabled(true)
                .build());
        return userMapper.toDto(user);
    }

    @Transactional
    public UserDto changeRole(Long userId, Role role, UserPrincipal actor) {
        if (userId.equals(actor.id())) {
            throw new BusinessRuleException("SELF_CHANGE", "You cannot change your own role");
        }
        User user = find(userId);
        user.setRole(role);
        return userMapper.toDto(user);
    }

    @Transactional
    public UserDto setEnabled(Long userId, boolean enabled, UserPrincipal actor) {
        if (userId.equals(actor.id())) {
            throw new BusinessRuleException("SELF_CHANGE", "You cannot disable your own account");
        }
        User user = find(userId);
        user.setEnabled(enabled);
        return userMapper.toDto(user);
    }

    @Transactional(readOnly = true)
    public PageResponse<ScoreAuditDto> scoreAudit(Pageable pageable) {
        return PageResponse.from(auditRepository.findAllByOrderByComputedAtDescIdDesc(pageable), AdminService::toAuditDto);
    }

    @Transactional(readOnly = true)
    public PageResponse<StatusHistoryDto> transitionAudit(Pageable pageable) {
        return PageResponse.from(historyRepository.findAllByOrderByChangedAtDescIdDesc(pageable),
                h -> LoanApplicationService.toHistoryDto(h, h.getApplication().getApplicationNumber()));
    }

    private static ScoreAuditDto toAuditDto(ScoreAuditLog a) {
        return new ScoreAuditDto(a.getId(), a.getApplication().getId(), a.getApplication().getApplicationNumber(),
                a.getScore(), a.getBand(), a.getModelVersion(), a.getInputHash(), a.getTriggerSource(),
                a.getComputedBy() == null ? "System" : a.getComputedBy().getFullName(), a.getComputedAt());
    }

    private User find(Long id) {
        return userRepository.findById(id).orElseThrow(() -> new ResourceNotFoundException("User", id));
    }
}
