package com.loanflow.controller;

import com.loanflow.dto.LoanSummaryDto;
import com.loanflow.dto.PageResponse;
import com.loanflow.entity.LoanStatus;
import com.loanflow.repository.LoanSearchCriteria;
import com.loanflow.security.CurrentUser;
import com.loanflow.service.ReviewQueueService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Set;

@RestController
@RequestMapping("/api/review-queue")
@RequiredArgsConstructor
@Tag(name = "Review queue")
public class ReviewQueueController {

    private static final ZoneId IST = ZoneId.of("Asia/Kolkata");

    private final ReviewQueueService reviewQueueService;

    @GetMapping
    @Operation(summary = "Paginated, sortable, filterable queue (sort by createdAt, amount, slaDueAt, fairScore, ...)")
    public PageResponse<LoanSummaryDto> queue(
            @RequestParam(required = false) Set<LoanStatus> status,
            @RequestParam(required = false) Long productId,
            @RequestParam(required = false) BigDecimal minAmount,
            @RequestParam(required = false) BigDecimal maxAmount,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) String q,
            @RequestParam(defaultValue = "false") boolean assignedToMe,
            @RequestParam(defaultValue = "false") boolean unassigned,
            @RequestParam(required = false) Boolean slaBreached,
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable) {

        LoanSearchCriteria criteria = LoanSearchCriteria.builder()
                .statuses(status)
                .productId(productId)
                .minAmount(minAmount)
                .maxAmount(maxAmount)
                .createdFrom(from == null ? null : from.atStartOfDay(IST).toInstant())
                .createdTo(to == null ? null : to.plusDays(1).atStartOfDay(IST).toInstant())
                .query(q)
                .assignedOfficerId(assignedToMe ? CurrentUser.get().id() : null)
                .unassignedOnly(unassigned)
                .slaBreached(slaBreached)
                .excludeDrafts(true)
                .build();
        return reviewQueueService.search(criteria, pageable);
    }
}
