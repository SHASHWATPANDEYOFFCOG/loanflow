package com.loanflow.service;

import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

import static org.assertj.core.api.Assertions.assertThat;

/** The baseline (entity) review queue must accept the same sort keys as the optimised projection. */
class ReviewQueueSortTest {

    @Test
    void fairScoreMapsToTheScoreAssociation() {
        Pageable mapped = ReviewQueueService.toEntitySort(PageRequest.of(2, 20, Sort.by(Sort.Direction.DESC, "fairScore")));

        assertThat(mapped.getPageNumber()).isEqualTo(2);
        assertThat(mapped.getPageSize()).isEqualTo(20);
        assertThat(mapped.getSort().getOrderFor("fairScoreResult.score")).isNotNull()
                .extracting(Sort.Order::getDirection).isEqualTo(Sort.Direction.DESC);
        assertThat(mapped.getSort().getOrderFor("fairScore")).isNull();
    }

    @Test
    void unknownKeysAreDroppedAndDefaultOrderApplies() {
        Pageable mapped = ReviewQueueService.toEntitySort(PageRequest.of(0, 20, Sort.by("applicant.password")));

        assertThat(mapped.getSort().getOrderFor("applicant.password")).isNull();
        assertThat(mapped.getSort().getOrderFor("createdAt")).isNotNull();
        assertThat(mapped.getSort().getOrderFor("id")).isNotNull(); // deterministic paging
    }

    @Test
    void knownKeysPassThrough() {
        Pageable mapped = ReviewQueueService.toEntitySort(PageRequest.of(0, 20, Sort.by(Sort.Direction.ASC, "amount")));

        assertThat(mapped.getSort().getOrderFor("amount").getDirection()).isEqualTo(Sort.Direction.ASC);
    }
}
