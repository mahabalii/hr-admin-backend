package com.hrportal.entity;

import io.quarkus.hibernate.orm.panache.PanacheEntityBase;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDateTime;

@Entity
@Table(name = "employee_documents")
public class EmployeeDocument extends PanacheEntityBase {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;

    public Long employeeId;
    public String documentType; // RESUME, PROFILE_PHOTO, OFFER_LETTER, ID_PROOF, CERTIFICATE
    public String fileName;
    public String objectKey;
    public String contentType;
    public Long fileSize;
    public String uploadedBy;
    public LocalDateTime uploadedAt;
}