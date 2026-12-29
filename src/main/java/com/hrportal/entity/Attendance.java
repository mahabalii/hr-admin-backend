package com.hrportal.entity;

import io.quarkus.hibernate.orm.panache.PanacheEntityBase;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDate;

@Entity
@Table(name = "attendance")
public class Attendance extends PanacheEntityBase {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;

    public String employeeId;
    public String employeeName;

    @Column(name = "attendance_date")
    public LocalDate date;

    public String checkIn;
    public String checkOut;
    public String status;

    // Optional MinIO supporting document
    public String documentType; // MEDICAL_CERTIFICATE, CORRECTION_PROOF, SUPPORTING_DOCUMENT
    public String fileName;
    public String objectKey;
    public String contentType;
    public Long fileSize;
}