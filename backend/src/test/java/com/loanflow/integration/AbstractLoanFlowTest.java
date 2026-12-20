package com.loanflow.integration;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.loanflow.entity.Role;
import com.loanflow.entity.User;
import com.loanflow.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Full HTTP flow through the real security chain, services and database:
 * register → apply → statement → submit → review → decide → notifications → dashboard.
 * Runs on H2 locally and on PostgreSQL + Redis (Testcontainers) in CI.
 */
abstract class AbstractLoanFlowTest {

    static final String PASSWORD = "Secret123";

    @Autowired
    MockMvc mvc;
    @Autowired
    ObjectMapper json;
    @Autowired
    UserRepository userRepository;
    @Autowired
    PasswordEncoder passwordEncoder;

    String officerToken;
    String officer2Token;
    String managerToken;

    @BeforeEach
    void staff() throws Exception {
        staffUser("flow.officer@loanflow.test", "Flow Officer", Role.LOAN_OFFICER);
        staffUser("flow.officer2@loanflow.test", "Second Officer", Role.LOAN_OFFICER);
        staffUser("flow.manager@loanflow.test", "Flow Manager", Role.MANAGER);
        officerToken = login("flow.officer@loanflow.test");
        officer2Token = login("flow.officer2@loanflow.test");
        managerToken = login("flow.manager@loanflow.test");
    }

    @Test
    void gigWorkerIsApprovedThroughFairScoreAndNotified() throws Exception {
        String applicant = register("Arjun Flow", 22000);
        long productId = productId("Personal Loan");

        JsonNode draft = body(call(post("/api/loans"), applicant, Map.of("productId", productId, "amount", 100000,
                "tenureMonths", 24, "purpose", "Electric scooter", "employmentType", "GIG_WORKER")).andExpect(status().isCreated()));
        long id = draft.get("id").asLong();
        assertThat(draft.get("status").asText()).isEqualTo("DRAFT");
        assertThat(draft.get("applicationNumber").asText()).matches("LN-\\d{4}-\\d{6}");

        JsonNode score = body(call(post("/api/loans/" + id + "/statement/account-aggregator"), applicant,
                Map.of("accountHandle", "arjun", "consent", true)).andExpect(status().isOk()));
        assertThat(score.get("band").asText()).isEqualTo("GOOD");
        assertThat(score.get("topPositive")).hasSize(3);
        assertThat(score.get("excludedAttributes").toString()).contains("pincode");

        call(get("/api/loans/" + id + "/path-to-yes"), applicant, null)
                .andExpect(status().isOk()).andExpect(jsonPath("$.currentlyEligible").value(true));

        call(post("/api/loans/" + id + "/submit"), applicant, null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUBMITTED"))
                .andExpect(jsonPath("$.expectedDecisionAt").exists());

        call(get("/api/review-queue?status=SUBMITTED&q=Arjun Flow"), officerToken, null)
                .andExpect(status().isOk()).andExpect(jsonPath("$.content[0].id").value(id));

        call(post("/api/loans/" + id + "/pick-up"), officerToken, null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UNDER_REVIEW"))
                .andExpect(jsonPath("$.assignedOfficer.fullName").value("Flow Officer"));

        // Officers may only act on applications assigned to them
        call(post("/api/loans/" + id + "/approve"), officer2Token, Map.of("comment", "Looks fine"))
                .andExpect(status().isForbidden());
        // ... and every decision needs a comment
        call(post("/api/loans/" + id + "/approve"), officerToken, Map.of("comment", ""))
                .andExpect(status().isBadRequest());

        call(post("/api/loans/" + id + "/approve"), officerToken, Map.of("comment", "Regular gig income, clean statement"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("OFFICER_APPROVED"))
                .andExpect(jsonPath("$.requiresManagerApproval").value(false))
                .andExpect(jsonPath("$.decidedAt").exists());

        call(get("/api/loans/" + id + "/history"), applicant, null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(4))
                .andExpect(jsonPath("$[3].comment").value("Regular gig income, clean statement"));

        await().atMost(Duration.ofSeconds(10)).untilAsserted(() ->
                assertThat(body(call(get("/api/notifications"), applicant, null)).get("totalElements").asInt())
                        .isGreaterThanOrEqualTo(3));
        JsonNode notifications = body(call(get("/api/notifications"), applicant, null));
        assertThat(notifications.toString()).contains("Loan approved");

        call(get("/api/dashboard/stats"), managerToken, null).andExpect(status().isOk())
                .andExpect(jsonPath("$.totalApplications").isNumber());
        call(get("/api/dashboard/stats"), officerToken, null).andExpect(status().isForbidden());

        call(post("/api/loans/" + id + "/disburse"), managerToken, Map.of("comment", "Disbursed via NEFT"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("DISBURSED"));
    }

    @Test
    void riskyApplicantIsRejectedWithReasonAndSeesPathToYes() throws Exception {
        String applicant = register("Karthik Flow", 22000);
        long productId = productId("Personal Loan");
        long id = body(call(post("/api/loans"), applicant, Map.of("productId", productId, "amount", 300000,
                "tenureMonths", 36, "employmentType", "FREELANCER")).andExpect(status().isCreated())).get("id").asLong();

        JsonNode score = body(call(post("/api/loans/" + id + "/statement/account-aggregator"), applicant,
                Map.of("accountHandle", "karthik", "consent", true)).andExpect(status().isOk()));
        assertThat(score.get("band").asText()).isEqualTo("RISKY");
        assertThat(score.get("recommendation").asText()).isEqualTo("DECLINE");

        JsonNode path = body(call(get("/api/loans/" + id + "/path-to-yes"), applicant, null).andExpect(status().isOk()));
        assertThat(path.get("currentlyEligible").asBoolean()).isFalse();
        assertThat(path.get("options")).hasSize(3);
        for (JsonNode option : path.get("options")) {
            assertThat(option.get("available").asBoolean()).isTrue();
            assertThat(option.get("eligible").asBoolean()).as(option.get("type").asText()).isTrue();
        }
        BigDecimal maxAmount = path.get("options").get(0).get("amount").decimalValue();
        assertThat(maxAmount).isLessThan(BigDecimal.valueOf(300000));

        JsonNode whatIf = body(call(post("/api/fairscore/what-if"), applicant,
                Map.of("applicationId", id, "amount", maxAmount, "tenureMonths", 36)).andExpect(status().isOk()));
        assertThat(whatIf.get("eligible").asBoolean()).isTrue();
        assertThat(whatIf.get("scoreDelta").asInt()).isPositive();

        call(post("/api/loans/" + id + "/submit"), applicant, null).andExpect(status().isOk());
        call(post("/api/loans/" + id + "/pick-up"), officerToken, null).andExpect(status().isOk());

        call(post("/api/loans/" + id + "/reject"), officerToken, Map.of("comment", "Too many bounces"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("REASON_REQUIRED"));
        call(post("/api/loans/" + id + "/reject"), officerToken,
                Map.of("comment", "4 bounces and betting spends", "reasonCode", "FREQUENT_BOUNCES"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REJECTED"));

        call(get("/api/loans/" + id), applicant, null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.rejectionReason.code").value("FREQUENT_BOUNCES"))
                .andExpect(jsonPath("$.rejectionReason.improvementTip").isNotEmpty())
                .andExpect(jsonPath("$.allowedActions").isEmpty());

        // A terminal application cannot move again
        call(post("/api/loans/" + id + "/approve"), officerToken, Map.of("comment", "Changed my mind"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INVALID_STATUS_TRANSITION"));
    }

    @Test
    void applicantsCannotSeeEachOthersApplications() throws Exception {
        String a = register("Owner Applicant", 50000);
        String b = register("Curious Applicant", 50000);
        long id = body(call(post("/api/loans"), a, Map.of("productId", productId("Car Loan"), "amount", 500000,
                "tenureMonths", 60)).andExpect(status().isCreated())).get("id").asLong();
        call(get("/api/loans/" + id), b, null).andExpect(status().isNotFound());
        call(get("/api/loans/" + id), null, null).andExpect(status().isUnauthorized());
        call(post("/api/loans/" + id + "/submit"), b, null).andExpect(status().isNotFound());
    }

    // ------------------------------------------------------------------ helpers

    private void staffUser(String email, String name, Role role) {
        if (!userRepository.existsByEmailIgnoreCase(email)) {
            userRepository.save(User.builder().fullName(name).email(email).password(passwordEncoder.encode(PASSWORD))
                    .role(role).enabled(true).build());
        }
    }

    String register(String name, int income) throws Exception {
        String email = name.toLowerCase().replace(' ', '.') + "." + UUID.randomUUID().toString().substring(0, 8) + "@test.in";
        return body(call(post("/api/auth/register"), null, Map.of("fullName", name, "email", email,
                "password", PASSWORD, "monthlyIncome", income)).andExpect(status().isCreated())).get("token").asText();
    }

    String login(String email) throws Exception {
        return body(call(post("/api/auth/login"), null, Map.of("email", email, "password", PASSWORD))
                .andExpect(status().isOk())).get("token").asText();
    }

    long productId(String name) throws Exception {
        for (JsonNode p : body(call(get("/api/products"), null, null).andExpect(status().isOk()))) {
            if (p.get("name").asText().equals(name)) {
                return p.get("id").asLong();
            }
        }
        throw new IllegalStateException("No product " + name);
    }

    ResultActions call(MockHttpServletRequestBuilder request, String token, Object body) throws Exception {
        if (token != null) {
            request.header("Authorization", "Bearer " + token);
        }
        if (body != null) {
            request.contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body));
        }
        return mvc.perform(request);
    }

    JsonNode body(ResultActions result) throws Exception {
        return json.readTree(result.andReturn().getResponse().getContentAsString());
    }
}
