package com.loanflow.repository;

import com.loanflow.entity.Document;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface DocumentRepository extends JpaRepository<Document, Long> {

    List<Document> findByApplicationIdOrderByUploadedAtDesc(Long applicationId);
}
