# HR Admin Portal — Backend (`hr-admin-backend`)

RESTful backend service for the HR Admin Portal built with **Quarkus (Java 21)**, **Hibernate ORM with Panache**, **PostgreSQL**, and **MinIO** object storage.

## Key Features
- **Maker–Checker Workflow:** Multi-level approval flow (`PENDING`, `APPROVED`, `REJECTED`) with audit history across Employees, Employee Types, Departments, Designations, and Attendance.
- **Role-Based Access Control (RBAC):** Stateless token authentication supporting `MAKER`, `CHECKER`, and `COMMON` user roles.
- **Encrypted Document Storage:** MinIO S3-compatible storage (`hr-portal` bucket) for client-side AES-256-GCM encrypted employee documents and attendance/request proofs, with presigned download URLs.
- **Reporting & Exports:** Dynamic PDF and Excel (`.xlsx`) export endpoints for modules, approval requests, and audit logs.

---

## Tech Stack
- **Framework:** Quarkus `3.40.x` (Java 21)
- **Database:** PostgreSQL (`localhost:5432/hr_portal`)
- **Object Storage:** MinIO (`localhost:9000`)
- **Build Tool:** Maven Wrapper (`./mvnw`)

---

## Prerequisites & Local Setup

### 1. Start PostgreSQL & MinIO (Podman / Docker)
Make sure PostgreSQL and MinIO are running locally with the configured credentials in `src/main/resources/application.properties`:

- **PostgreSQL:**
  - Host/Port: `localhost:5432`
  - Database: `hr_portal`
  - Username / Password: `hr_admin` / `hr_password`
- **MinIO:**
  - API Endpoint: `http://localhost:9000` (Console: `http://localhost:9001`)
  - Access Key / Secret Key: `minioadmin` / `minioadmin`
  - Bucket: `hr-portal` (auto-created if not present)

### 2. Run Backend in Development Mode
```bash
./mvnw quarkus:dev