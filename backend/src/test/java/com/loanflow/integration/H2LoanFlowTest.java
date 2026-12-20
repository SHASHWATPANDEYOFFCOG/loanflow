package com.loanflow.integration;

import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

/** The end-to-end flow on in-memory H2 (PostgreSQL mode): fast, needs no Docker. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class H2LoanFlowTest extends AbstractLoanFlowTest {
}
