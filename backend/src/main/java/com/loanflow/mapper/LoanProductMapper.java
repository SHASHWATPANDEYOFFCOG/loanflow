package com.loanflow.mapper;

import com.loanflow.dto.LoanProductDto;
import com.loanflow.dto.LoanProductRequest;
import com.loanflow.entity.LoanProduct;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingTarget;

import java.util.List;

@Mapper
public interface LoanProductMapper {

    LoanProductDto toDto(LoanProduct product);

    List<LoanProductDto> toDtos(List<LoanProduct> products);

    @Mapping(target = "id", ignore = true)
    @Mapping(target = "createdAt", ignore = true)
    @Mapping(target = "updatedAt", ignore = true)
    LoanProduct toEntity(LoanProductRequest request);

    @Mapping(target = "id", ignore = true)
    @Mapping(target = "createdAt", ignore = true)
    @Mapping(target = "updatedAt", ignore = true)
    void update(LoanProductRequest request, @MappingTarget LoanProduct product);
}
