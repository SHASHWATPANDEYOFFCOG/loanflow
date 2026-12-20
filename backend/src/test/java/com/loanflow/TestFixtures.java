package com.loanflow;

import com.loanflow.config.LoanFlowProperties;
import com.loanflow.scoring.ScoringProperties;
import org.springframework.beans.factory.config.YamlPropertiesFactoryBean;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.source.MapConfigurationPropertySource;
import org.springframework.core.io.ClassPathResource;

import java.math.BigDecimal;
import java.util.List;
import java.util.Properties;

/** Builds configuration objects from the real application.yml so unit tests exercise the shipped config. */
public final class TestFixtures {

    private static ScoringProperties scoring;

    private TestFixtures() {
    }

    public static synchronized ScoringProperties scoringProperties() {
        if (scoring == null) {
            YamlPropertiesFactoryBean yaml = new YamlPropertiesFactoryBean();
            yaml.setResources(new ClassPathResource("application.yml"));
            Properties props = yaml.getObject();
            scoring = new Binder(new MapConfigurationPropertySource(props))
                    .bind("loanflow.scoring", ScoringProperties.class)
                    .orElseThrow(() -> new IllegalStateException("loanflow.scoring missing from application.yml"));
        }
        return scoring;
    }

    public static LoanFlowProperties loanFlowProperties() {
        return new LoanFlowProperties(
                new LoanFlowProperties.Jwt("dGVzdC1vbmx5LWxvYW5mbG93LWp3dC1zaWduaW5nLWtleS0wMTIzNDU2Nzg5", 60),
                new LoanFlowProperties.Cors(List.of("http://localhost:4200")),
                new LoanFlowProperties.Storage("target/test-uploads", 5 * 1024 * 1024),
                new LoanFlowProperties.Mail(false, "no-reply@test"),
                new LoanFlowProperties.Workflow(BigDecimal.valueOf(1_000_000)),
                new LoanFlowProperties.Eligibility(new BigDecimal("0.50")),
                new LoanFlowProperties.Performance(false),
                new LoanFlowProperties.Cache(5),
                new LoanFlowProperties.Sla(false, "0 */30 * * * *"),
                new LoanFlowProperties.Seed(false, 0));
    }
}
