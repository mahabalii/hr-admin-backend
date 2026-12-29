package com.hrportal.entity;

import io.quarkus.hibernate.orm.panache.PanacheEntityBase;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDateTime;

@Entity
@Table(name = "requests")
public class ApprovalRequest extends PanacheEntityBase {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;

    public String requestCode;
    public String module;
    public String action;
    public String title;
    public String description;
    public String recordId;

    @Column(columnDefinition = "TEXT")
    public String oldData;

    @Column(columnDefinition = "TEXT")
    public String newData;

    @Column(columnDefinition = "TEXT")
    public String payload;

    public String status;
    public String remarks;

    // Optional attached proof (linked across Approval Requests & Audit)
    public String attachmentType;
    public String attachmentName;
    public String attachmentObjectKey;
    public String attachmentContentType;
    public Long attachmentSize;

    public Long createdById;
    public String createdByUsername;
    public String createdByName;

    public Long reviewedById;
    public String reviewedByUsername;

    public LocalDateTime createdAt;
    public LocalDateTime reviewedAt;
}