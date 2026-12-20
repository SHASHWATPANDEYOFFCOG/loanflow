package com.loanflow.controller;

import com.loanflow.config.LoanFlowProperties;
import com.loanflow.config.SecurityConfig;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import com.loanflow.dto.PageResponse;
import com.loanflow.entity.LoanStatus;
import com.loanflow.entity.Role;
import com.loanflow.repository.LoanSearchCriteria;
import com.loanflow.security.JwtService;
import com.loanflow.security.RestAuthenticationEntryPoint;
import com.loanflow.service.ReviewQueueService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.util.List;
import java.util.Set;

import static com.loanflow.controller.WebMvcTestSupport.as;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(ReviewQueueController.class)
@Import({SecurityConfig.class, RestAuthenticationEntryPoint.class})
@EnableConfigurationProperties(LoanFlowProperties.class)
@ActiveProfiles("test")
class ReviewQueueControllerTest {

    @Autowired
    MockMvc mvc;

    @MockitoBean
    JwtService jwtService;
    @MockitoBean
    ReviewQueueService reviewQueueService;

    @Test
    void applicantsCannotSeeTheQueue() throws Exception {
        mvc.perform(get("/api/review-queue").with(as(Role.APPLICANT)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ACCESS_DENIED"));
    }

    @Test
    void staffCanSeeTheQueue() throws Exception {
        when(reviewQueueService.search(any(), any())).thenReturn(new PageResponse<>(List.of(), 0, 20, 0, 0));
        for (Role role : List.of(Role.LOAN_OFFICER, Role.MANAGER, Role.ADMIN)) {
            mvc.perform(get("/api/review-queue").with(as(role))).andExpect(status().isOk())
                    .andExpect(jsonPath("$.totalElements").value(0));
        }
    }

    @Test
    void filtersSortAndPagingAreBoundToTheQuery() throws Exception {
        when(reviewQueueService.search(any(), any())).thenReturn(new PageResponse<>(List.of(), 2, 50, 0, 0));
        mvc.perform(get("/api/review-queue").with(as(Role.LOAN_OFFICER))
                        .param("status", "SUBMITTED", "UNDER_REVIEW")
                        .param("productId", "3")
                        .param("minAmount", "100000").param("maxAmount", "900000")
                        .param("from", "2026-11-01").param("to", "2026-11-30")
                        .param("q", "priya")
                        .param("assignedToMe", "true")
                        .param("page", "2").param("size", "50").param("sort", "amount,asc"))
                .andExpect(status().isOk());

        ArgumentCaptor<LoanSearchCriteria> criteria = ArgumentCaptor.forClass(LoanSearchCriteria.class);
        ArgumentCaptor<Pageable> pageable = ArgumentCaptor.forClass(Pageable.class);
        verify(reviewQueueService).search(criteria.capture(), pageable.capture());

        LoanSearchCriteria c = criteria.getValue();
        assertThat(c.statuses()).isEqualTo(Set.of(LoanStatus.SUBMITTED, LoanStatus.UNDER_REVIEW));
        assertThat(c.productId()).isEqualTo(3L);
        assertThat(c.minAmount()).isEqualByComparingTo(BigDecimal.valueOf(100000));
        assertThat(c.maxAmount()).isEqualByComparingTo(BigDecimal.valueOf(900000));
        assertThat(c.createdFrom()).isBefore(c.createdTo());
        assertThat(c.query()).isEqualTo("priya");
        assertThat(c.assignedOfficerId()).isEqualTo(Role.LOAN_OFFICER.ordinal() + 1L);
        assertThat(c.excludeDrafts()).isTrue();

        assertThat(pageable.getValue().getPageNumber()).isEqualTo(2);
        assertThat(pageable.getValue().getPageSize()).isEqualTo(50);
        assertThat(pageable.getValue().getSort().getOrderFor("amount")).extracting(Sort.Order::getDirection).isEqualTo(Sort.Direction.ASC);
    }

    @Test
    void pageSizeIsCapped() throws Exception {
        when(reviewQueueService.search(any(), any())).thenReturn(new PageResponse<>(List.of(), 0, 100, 0, 0));
        mvc.perform(get("/api/review-queue").with(as(Role.MANAGER)).param("size", "100000")).andExpect(status().isOk());
        ArgumentCaptor<Pageable> pageable = ArgumentCaptor.forClass(Pageable.class);
        verify(reviewQueueService).search(any(), pageable.capture());
        assertThat(pageable.getValue().getPageSize()).isEqualTo(100);
    }
}
