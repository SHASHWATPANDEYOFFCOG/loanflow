package com.loanflow.scoring;

import com.loanflow.entity.TransactionDirection;
import com.loanflow.exception.InvalidStatementException;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class StatementParserTest {

    private final StatementParser parser = new StatementParser();

    private static InputStream csv(String content) {
        return new ByteArrayInputStream(content.getBytes(StandardCharsets.UTF_8));
    }

    @Test
    void parsesValidStatementAndSortsByDate() {
        List<ParsedTransaction> rows = parser.parse(csv("""
                date,description,debit,credit,balance
                2026-06-05,RENT TRANSFER,"18,000.00",,24000.00
                2026-06-01,SALARY CREDIT ACME,,42000.00,42000.00
                03/06/2026,BESCOM ELECTRICITY,1200.50,,40799.50
                """));
        assertThat(rows).hasSize(3);
        assertThat(rows.get(0).date()).isEqualTo(LocalDate.of(2026, 6, 1));
        assertThat(rows.get(0).direction()).isEqualTo(TransactionDirection.CREDIT);
        assertThat(rows.get(0).amount()).isEqualByComparingTo("42000");
        assertThat(rows.get(1).description()).isEqualTo("BESCOM ELECTRICITY");
        assertThat(rows.get(2).amount()).isEqualByComparingTo(new BigDecimal("18000"));
        assertThat(rows.get(2).direction()).isEqualTo(TransactionDirection.DEBIT);
    }

    @Test
    void headerIsCaseInsensitiveAndBalanceIsOptional() {
        List<ParsedTransaction> rows = parser.parse(csv("Date,Description,Debit,Credit,Balance\n2026-06-01,UPI/CR TIP,,250,\n"));
        assertThat(rows).singleElement().satisfies(r -> assertThat(r.balance()).isNull());
    }

    @Test
    void rejectsMalformedRowsWithLineNumbers() {
        assertThatThrownBy(() -> parser.parse(csv("""
                date,description,debit,credit,balance
                2026-06-01,SALARY,,42000,42000
                not-a-date,RENT,18000,,24000
                2026-06-07,BOTH SIDES,100,100,24000
                2026-06-08,NEGATIVE,-5,,24000
                2026-06-09,,10,,24000
                """)))
                .isInstanceOf(InvalidStatementException.class)
                .satisfies(e -> {
                    List<String> details = ((InvalidStatementException) e).getDetails();
                    assertThat(details).hasSize(4);
                    assertThat(details.get(0)).startsWith("Line 3").contains("invalid date");
                    assertThat(details.get(1)).startsWith("Line 4").contains("exactly one");
                    assertThat(details.get(2)).startsWith("Line 5").contains("negative");
                    assertThat(details.get(3)).startsWith("Line 6").contains("description");
                });
    }

    @Test
    void rejectsWrongColumnCount() {
        assertThatThrownBy(() -> parser.parse(csv("date,description,debit,credit,balance\n2026-06-01,SALARY,,42000\n")))
                .isInstanceOf(InvalidStatementException.class);
    }

    @Test
    void rejectsEmptyFile() {
        assertThatThrownBy(() -> parser.parse(csv("")))
                .isInstanceOf(InvalidStatementException.class)
                .hasMessageContaining("empty");
    }

    @Test
    void rejectsHeaderOnlyFile() {
        assertThatThrownBy(() -> parser.parse(csv("date,description,debit,credit,balance\n")))
                .isInstanceOf(InvalidStatementException.class)
                .hasMessageContaining("no transactions");
    }

    @Test
    void rejectsMissingColumns() {
        assertThatThrownBy(() -> parser.parse(csv("date,narration,amount\n2026-06-01,SALARY,42000\n")))
                .isInstanceOf(InvalidStatementException.class)
                .hasMessageContaining("Missing column");
    }
}
