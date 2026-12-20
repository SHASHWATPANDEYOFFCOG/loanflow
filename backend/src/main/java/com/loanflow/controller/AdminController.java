package com.loanflow.controller;

import com.loanflow.dto.*;
import com.loanflow.entity.Role;
import com.loanflow.security.CurrentUser;
import com.loanflow.service.AdminService;
import com.loanflow.service.DocumentService;
import com.loanflow.service.ProductService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.Resource;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequiredArgsConstructor
@Tag(name = "Administration")
public class AdminController {

    private final ProductService productService;
    private final AdminService adminService;
    private final DocumentService documentService;

    @GetMapping("/api/admin/products")
    public List<LoanProductDto> allProducts() {
        return productService.allProducts();
    }

    @PostMapping("/api/admin/products")
    @ResponseStatus(HttpStatus.CREATED)
    public LoanProductDto createProduct(@Valid @RequestBody LoanProductRequest request) {
        return productService.create(request);
    }

    @PutMapping("/api/admin/products/{id}")
    public LoanProductDto updateProduct(@PathVariable Long id, @Valid @RequestBody LoanProductRequest request) {
        return productService.update(id, request);
    }

    @DeleteMapping("/api/admin/products/{id}")
    public LoanProductDto deactivateProduct(@PathVariable Long id) {
        return productService.deactivate(id);
    }

    @GetMapping("/api/admin/users")
    public PageResponse<UserDto> users(@RequestParam(required = false) String q,
                                       @RequestParam(required = false) Role role,
                                       @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable) {
        return adminService.users(q, role, pageable);
    }

    @PostMapping("/api/admin/users")
    @ResponseStatus(HttpStatus.CREATED)
    public UserDto createStaff(@Valid @RequestBody CreateStaffRequest request) {
        return adminService.createStaff(request);
    }

    @PutMapping("/api/admin/users/{id}/role")
    public UserDto changeRole(@PathVariable Long id, @Valid @RequestBody RoleUpdateRequest request) {
        return adminService.changeRole(id, request.role(), CurrentUser.get());
    }

    @PutMapping("/api/admin/users/{id}/status")
    public UserDto setStatus(@PathVariable Long id, @RequestBody UserStatusRequest request) {
        return adminService.setEnabled(id, request.enabled(), CurrentUser.get());
    }

    @GetMapping("/api/admin/audit/scores")
    public PageResponse<ScoreAuditDto> scoreAudit(@PageableDefault(size = 20) Pageable pageable) {
        return adminService.scoreAudit(pageable);
    }

    @GetMapping("/api/admin/audit/transitions")
    public PageResponse<StatusHistoryDto> transitionAudit(@PageableDefault(size = 20) Pageable pageable) {
        return adminService.transitionAudit(pageable);
    }

    @GetMapping("/api/documents/{id}/download")
    public ResponseEntity<Resource> download(@PathVariable Long id) {
        DocumentService.StoredFile file = documentService.download(id, CurrentUser.get());
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(file.contentType()))
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.inline().filename(file.fileName()).build().toString())
                .header("X-Content-Type-Options", "nosniff")
                .body(file.resource());
    }
}
