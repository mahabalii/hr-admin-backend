package com.hrportal.config;

public final class ApiPaths {

    private ApiPaths() {
    }

    // Auth
    public static final String AUTH_BASE = "/auth";
    public static final String AUTH_LOGIN = "/login";

    // Dashboard
    public static final String DASHBOARD_BASE = "/dashboard";
    public static final String DASHBOARD_SUMMARY = "/summary";

    // Master Modules
    public static final String DEPARTMENTS_BASE = "/departments";
    public static final String DESIGNATIONS_BASE = "/designations";
    public static final String EMPLOYEE_TYPES_BASE = "/employee-types";

    // Employees & Documents
    public static final String EMPLOYEES_BASE = "/employees";
    public static final String BY_ID = "/{id}";
    public static final String DOCUMENTS = "/{id}/documents";
    public static final String DOCUMENT_DOWNLOAD = "/documents/{docId}/download";
    public static final String DOCUMENT_DELETE = "/documents/{docId}";

    // Attendance & Documents
    public static final String ATTENDANCE_BASE = "/attendance";
    public static final String ATTENDANCE_DOC_DOWNLOAD = "/{id}/document/download";
    public static final String ATTENDANCE_DOC_DELETE = "/{id}/document";

    // Maker-Checker & Audit
    public static final String REQUESTS_BASE = "/requests";
    public static final String REQUEST_UPLOAD_PROOF = "/upload-proof";
    public static final String REQUEST_APPROVE = "/{id}/approve";
    public static final String REQUEST_REJECT = "/{id}/reject";
    public static final String REQUEST_ATTACHMENT_DOWNLOAD = "/{id}/attachment/download";

    // Exports
    public static final String EXPORT_EXCEL = "/export/excel";
    public static final String EXPORT_PDF = "/export/pdf";
}