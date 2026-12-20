package com.loanflow.controller;

import com.loanflow.config.LoanFlowProperties;
import com.loanflow.config.SecurityConfig;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import com.loanflow.dto.EmiResponse;
import com.loanflow.entity.LoanStatus;
import com.loanflow.entity.Role;
import com.loanflow.exception.InvalidStatusTransitionException;
import com.loanflow.security.JwtService;
import com.loanflow.security.RestAuthenticationEntryPoint;
import com.loanflow.service.*;
import com.loanflow.workflow.WorkflowAction;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.util.List;

import static com.loanflow.controller.WebMvcTestSupport.as;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(LoanController.class)
@Import({SecurityConfig.class, RestAuthenticationEntryPoint.class})
@EnableConfigurationProperties(LoanFlowProperties.class)
@ActiveProfiles("test")
class LoanControllerTest {

    private static final String DRAFT = """
            {"productId": 2, "amount": 100000, "tenureMonths": 24, "employmentType": "GIG_WORKER"}""";
    private static final String DECISION = """
            {"comment": "Income verified"}""";

    @Autowired
    MockMvc mvc;

    @MockitoBean
    JwtService jwtService;
    @MockitoBean
    EmiCalculator emiCalculator;
    @MockitoBean
    EligibilityService eligibilityService;
    @MockitoBean
    AuthService authService;
    @MockitoBean
    LoanApplicationService loanService;
    @MockitoBean
    LoanWorkflowService workflowService;
    @MockitoBean
    DocumentService documentService;
    @MockitoBean
    FairScoreService fairScoreService;
    @MockitoBean
    PathToYesService pathToYesService;

    @Test
    void emiCalculatorIsPublic() throws Exception {
        when(emiCalculator.schedule(any(), any(), anyInt())).thenReturn(new EmiResponse(BigDecimal.valueOf(100000),
                BigDecimal.TEN, 12, new BigDecimal("8791.59"), new BigDecimal("5499.08"), new BigDecimal("105499.08"), List.of()));
        mvc.perform(get("/api/loans/emi").param("principal", "100000").param("rate", "10").param("tenure", "12"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.emi").value(8791.59));
    }

    @Test
    void emiCalculatorValidatesInput() throws Exception {
        mvc.perform(get("/api/loans/emi").param("principal", "100000").param("rate", "10").param("tenure", "0"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("BAD_REQUEST"));
    }

    @Test
    void anonymousUsersGet401WithJsonBody() throws Exception {
        mvc.perform(get("/api/loans/5"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
    }

    @Test
    void onlyApplicantsCanCreateApplications() throws Exception {
        for (Role role : List.of(Role.LOAN_OFFICER, Role.MANAGER, Role.ADMIN)) {
            mvc.perform(post("/api/loans").with(as(role)).contentType(MediaType.APPLICATION_JSON).content(DRAFT))
                    .andExpect(status().isForbidden());
        }
        mvc.perform(post("/api/loans").with(as(Role.APPLICANT)).contentType(MediaType.APPLICATION_JSON).content(DRAFT))
                .andExpect(status().isCreated());
        verify(loanService).createDraft(any(), any());
    }

    @Test
    void createValidatesTheBody() throws Exception {
        mvc.perform(post("/api/loans").with(as(Role.APPLICANT)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"productId\": 2, \"amount\": 10, \"tenureMonths\": 0}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.amount").exists())
                .andExpect(jsonPath("$.fieldErrors.tenureMonths").exists());
    }

    @Test
    void applicantsCannotApproveOrReject() throws Exception {
        mvc.perform(post("/api/loans/5/approve").with(as(Role.APPLICANT)).contentType(MediaType.APPLICATION_JSON).content(DECISION))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/loans/5/reject").with(as(Role.APPLICANT)).contentType(MediaType.APPLICATION_JSON).content(DECISION))
                .andExpect(status().isForbidden());
        verifyNoInteractions(workflowService);
    }

    @Test
    void officersApproveWithAComment() throws Exception {
        mvc.perform(post("/api/loans/5/approve").with(as(Role.LOAN_OFFICER)).contentType(MediaType.APPLICATION_JSON).content(DECISION))
                .andExpect(status().isOk());
        verify(workflowService).perform(eq(5L), eq(WorkflowAction.APPROVE), any(), any());
    }

    @Test
    void decisionsWithoutCommentAreRejected() throws Exception {
        mvc.perform(post("/api/loans/5/approve").with(as(Role.LOAN_OFFICER)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"comment\": \"  \"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.comment").value("A comment is required for every decision"));
    }

    @Test
    void onlyOfficersPickUpAndRequestInfo() throws Exception {
        mvc.perform(post("/api/loans/5/pick-up").with(as(Role.MANAGER))).andExpect(status().isForbidden());
        mvc.perform(post("/api/loans/5/request-info").with(as(Role.MANAGER)).contentType(MediaType.APPLICATION_JSON).content(DECISION))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/loans/5/pick-up").with(as(Role.LOAN_OFFICER))).andExpect(status().isOk());
    }

    @Test
    void onlyManagersAndAdminsDisburse() throws Exception {
        mvc.perform(post("/api/loans/5/disburse").with(as(Role.LOAN_OFFICER)).contentType(MediaType.APPLICATION_JSON).content(DECISION))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/loans/5/disburse").with(as(Role.ADMIN)).contentType(MediaType.APPLICATION_JSON).content(DECISION))
                .andExpect(status().isOk());
    }

    @Test
    void invalidTransitionsMapTo409() throws Exception {
        when(workflowService.perform(anyLong(), any(), any(), any()))
                .thenThrow(new InvalidStatusTransitionException(LoanStatus.REJECTED, LoanStatus.OFFICER_APPROVED));
        mvc.perform(post("/api/loans/5/approve").with(as(Role.LOAN_OFFICER)).contentType(MediaType.APPLICATION_JSON).content(DECISION))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INVALID_STATUS_TRANSITION"))
                .andExpect(jsonPath("$.path").value("/api/loans/5/approve"));
    }

    @Test
    void accountAggregatorRequiresConsent() throws Exception {
        mvc.perform(post("/api/loans/5/statement/account-aggregator").with(as(Role.APPLICANT))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"accountHandle\": \"arjun\", \"consent\": false}"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(fairScoreService);
    }
}
