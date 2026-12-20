package com.loanflow.service;

import com.loanflow.dto.LoanProductDto;
import com.loanflow.dto.LoanProductRequest;
import com.loanflow.entity.LoanProduct;
import com.loanflow.exception.BusinessRuleException;
import com.loanflow.exception.ResourceNotFoundException;
import com.loanflow.mapper.LoanProductMapper;
import com.loanflow.repository.LoanProductRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

import static com.loanflow.config.CacheConfig.PRODUCTS;

@Service
@RequiredArgsConstructor
public class ProductService {

    private final LoanProductRepository repository;
    private final LoanProductMapper mapper;

    /** Read on every wizard load, changed a few times a year: cached for 5 minutes, evicted on any write. */
    @Cacheable(value = PRODUCTS, key = "'active'")
    @Transactional(readOnly = true)
    public List<LoanProductDto> activeProducts() {
        return mapper.toDtos(repository.findByActiveTrueOrderByIdAsc());
    }

    @Transactional(readOnly = true)
    public List<LoanProductDto> allProducts() {
        return mapper.toDtos(repository.findAllByOrderByIdAsc());
    }

    @Transactional
    @CacheEvict(value = PRODUCTS, allEntries = true)
    public LoanProductDto create(LoanProductRequest request) {
        if (repository.existsByNameIgnoreCase(request.name())) {
            throw new BusinessRuleException("DUPLICATE_PRODUCT", "A product named " + request.name() + " already exists");
        }
        return mapper.toDto(repository.save(mapper.toEntity(request)));
    }

    @Transactional
    @CacheEvict(value = PRODUCTS, allEntries = true)
    public LoanProductDto update(Long id, LoanProductRequest request) {
        LoanProduct product = repository.findById(id).orElseThrow(() -> new ResourceNotFoundException("Loan product", id));
        if (repository.existsByNameIgnoreCaseAndIdNot(request.name(), id)) {
            throw new BusinessRuleException("DUPLICATE_PRODUCT", "A product named " + request.name() + " already exists");
        }
        mapper.update(request, product);
        return mapper.toDto(product);
    }

    /** Soft delete: products referenced by applications are deactivated, never removed. */
    @Transactional
    @CacheEvict(value = PRODUCTS, allEntries = true)
    public LoanProductDto deactivate(Long id) {
        LoanProduct product = repository.findById(id).orElseThrow(() -> new ResourceNotFoundException("Loan product", id));
        product.setActive(false);
        return mapper.toDto(product);
    }
}
