package com.loanflow.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.loanflow.dto.FactorDto;
import com.loanflow.entity.FairScoreResult;
import com.loanflow.scoring.CashFlowSignals;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.List;

/** (De)serialises the JSON columns of {@link FairScoreResult}. */
@Component
@RequiredArgsConstructor
public class FairScoreJson {

    private static final TypeReference<List<FactorDto>> FACTOR_LIST = new TypeReference<>() {};

    private final ObjectMapper objectMapper;

    public String write(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Could not serialise FairScore data", e);
        }
    }

    public List<FactorDto> factors(FairScoreResult result) {
        try {
            return objectMapper.readValue(result.getFactors(), FACTOR_LIST);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Corrupt FairScore factors for result " + result.getId(), e);
        }
    }

    public CashFlowSignals signals(FairScoreResult result) {
        try {
            return objectMapper.readValue(result.getSignals(), CashFlowSignals.class);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Corrupt FairScore signals for result " + result.getId(), e);
        }
    }
}
