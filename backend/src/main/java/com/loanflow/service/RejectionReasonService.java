package com.loanflow.service;

import com.loanflow.dto.RejectionReasonDto;
import com.loanflow.mapper.NotificationMapper;
import com.loanflow.repository.RejectionReasonRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

import static com.loanflow.config.CacheConfig.REJECTION_REASONS;

@Service
@RequiredArgsConstructor
public class RejectionReasonService {

    private final RejectionReasonRepository repository;
    private final NotificationMapper mapper;

    @Cacheable(value = REJECTION_REASONS, key = "'all'")
    @Transactional(readOnly = true)
    public List<RejectionReasonDto> all() {
        return repository.findAll().stream().map(mapper::toDto).toList();
    }
}
