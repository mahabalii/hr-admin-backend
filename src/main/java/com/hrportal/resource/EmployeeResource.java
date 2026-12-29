package com.hrportal.resource;

import io.quarkus.panache.common.Sort;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.DELETE;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.HeaderParam;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import java.io.InputStream;
import java.nio.file.Files;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.jboss.resteasy.reactive.RestForm;
import org.jboss.resteasy.reactive.multipart.FileUpload;

import com.hrportal.config.ApiPaths;
import com.hrportal.entity.Employee;
import com.hrportal.entity.EmployeeDocument;
import com.hrportal.entity.User;
import com.hrportal.service.ExportService;
import com.hrportal.service.ObjectStorageService;

@Path(ApiPaths.EMPLOYEES_BASE)
@Produces(MediaType.APPLICATION_JSON)
public class EmployeeResource {

    @Inject
    ObjectStorageService storageService;

    @Inject
    ExportService exportService;

    @GET
    public Response getAllEmployees(@HeaderParam("Authorization") String authHeader) {
        User user = AuthResource.getUserFromToken(authHeader);
        if (user == null) {
            return AuthResource.errorResponse(Response.Status.UNAUTHORIZED, "Login required");
        }

        List<Employee> employees = Employee.listAll(Sort.ascending("id"));

        Map<String, Object> response = new LinkedHashMap<>();
        response.put("success", true);
        response.put("message", "Employees fetched successfully");
        response.put("data", employees);
        return Response.ok(response).build();
    }

    @POST
    @Consumes(MediaType.APPLICATION_JSON)
    @Transactional
    public Response createEmployee(
            @HeaderParam("Authorization") String authHeader,
            Employee employee) {
        User user = AuthResource.getUserFromToken(authHeader);
        if (user == null) {
            return AuthResource.errorResponse(Response.Status.UNAUTHORIZED, "Login required");
        }
        if (!AuthResource.isActionUser(user)) {
            return AuthResource.errorResponse(Response.Status.FORBIDDEN, "You do not have permission to create employees");
        }
        if (employee == null) {
            return AuthResource.errorResponse(Response.Status.BAD_REQUEST, "Request body is required");
        }

        employee.id = null;
        employee.persist();

        Map<String, Object> response = new LinkedHashMap<>();
        response.put("success", true);
        response.put("message", "Employee created successfully");
        response.put("data", employee);
        return Response.status(Response.Status.CREATED).entity(response).build();
    }

    @PUT
    @Path(ApiPaths.BY_ID)
    @Consumes(MediaType.APPLICATION_JSON)
    @Transactional
    public Response updateEmployee(
            @HeaderParam("Authorization") String authHeader,
            @PathParam("id") Long id,
            Employee updated) {
        User user = AuthResource.getUserFromToken(authHeader);
        if (user == null) {
            return AuthResource.errorResponse(Response.Status.UNAUTHORIZED, "Login required");
        }
        if (!AuthResource.isActionUser(user)) {
            return AuthResource.errorResponse(Response.Status.FORBIDDEN, "You do not have permission to update employees");
        }

        Employee existing = Employee.findById(id);
        if (existing == null) {
            return AuthResource.errorResponse(Response.Status.NOT_FOUND, "Employee not found");
        }
        if (updated == null) {
            return AuthResource.errorResponse(Response.Status.BAD_REQUEST, "Request body is required");
        }

        if (updated.employeeId != null) existing.employeeId = updated.employeeId;
        if (updated.firstName != null) existing.firstName = updated.firstName;
        if (updated.lastName != null) existing.lastName = updated.lastName;
        if (updated.email != null) existing.email = updated.email;
        if (updated.phone != null) existing.phone = updated.phone;
        if (updated.department != null) existing.department = updated.department;
        if (updated.designation != null) existing.designation = updated.designation;
        if (updated.employeeType != null) existing.employeeType = updated.employeeType;
        if (updated.joiningDate != null) existing.joiningDate = updated.joiningDate;
        if (updated.status != null) existing.status = updated.status;

        Map<String, Object> response = new LinkedHashMap<>();
        response.put("success", true);
        response.put("message", "Employee updated successfully");
        response.put("data", existing);
        return Response.ok(response).build();
    }

    @DELETE
    @Path(ApiPaths.BY_ID)
    @Transactional
    public Response deleteEmployee(
            @HeaderParam("Authorization") String authHeader,
            @PathParam("id") Long id) {
        User user = AuthResource.getUserFromToken(authHeader);
        if (user == null) {
            return AuthResource.errorResponse(Response.Status.UNAUTHORIZED, "Login required");
        }
        if (!AuthResource.isActionUser(user)) {
            return AuthResource.errorResponse(Response.Status.FORBIDDEN, "You do not have permission to delete employees");
        }

        Employee existing = Employee.findById(id);
        if (existing == null) {
            return AuthResource.errorResponse(Response.Status.NOT_FOUND, "Employee not found");
        }

        List<EmployeeDocument> docs = EmployeeDocument.list("employeeId", id);
        for (EmployeeDocument doc : docs) {
            try {
                storageService.deleteFile(doc.objectKey);
            } catch (Exception ignored) {
            }
            doc.delete();
        }

        existing.delete();

        Map<String, Object> response = new LinkedHashMap<>();
        response.put("success", true);
        response.put("message", "Employee deleted successfully");
        return Response.ok(response).build();
    }

    // --- Employee Documents (Decrypts AES-256-GCM before MinIO Upload) ---

    @GET
    @Path(ApiPaths.DOCUMENTS)
    public Response getEmployeeDocuments(
            @HeaderParam("Authorization") String authHeader,
            @PathParam("id") Long id) {
        User user = AuthResource.getUserFromToken(authHeader);
        if (user == null) {
            return AuthResource.errorResponse(Response.Status.UNAUTHORIZED, "Login required");
        }

        List<EmployeeDocument> docs = EmployeeDocument.list("employeeId = ?1 order by uploadedAt desc", id);

        Map<String, Object> response = new LinkedHashMap<>();
        response.put("success", true);
        response.put("message", "Documents fetched successfully");
        response.put("data", docs);
        return Response.ok(response).build();
    }

    @POST
    @Path(ApiPaths.DOCUMENTS)
    @Consumes(MediaType.MULTIPART_FORM_DATA)
    @Transactional
    public Response uploadEmployeeDocument(
            @HeaderParam("Authorization") String authHeader,
            @PathParam("id") Long id,
            @RestForm("file") FileUpload file,
            @RestForm("documentType") String documentType,
            @RestForm("encrypted") String encrypted) {
        User user = AuthResource.getUserFromToken(authHeader);
        if (user == null) {
            return AuthResource.errorResponse(Response.Status.UNAUTHORIZED, "Login required");
        }
        if (!AuthResource.isActionUser(user)) {
            return AuthResource.errorResponse(Response.Status.FORBIDDEN, "You do not have permission to upload documents");
        }

        Employee emp = Employee.findById(id);
        if (emp == null) {
            return AuthResource.errorResponse(Response.Status.NOT_FOUND, "Employee not found");
        }
        if (file == null || file.uploadedFile() == null || file.size() == 0) {
            return AuthResource.errorResponse(Response.Status.BAD_REQUEST, "File is required");
        }

        String docType = (documentType != null && !documentType.isBlank())
                ? documentType.trim().toUpperCase(Locale.ROOT)
                : "DOCUMENT";
        String contentType = file.contentType() != null ? file.contentType() : "application/octet-stream";
        boolean isEncrypted = "true".equalsIgnoreCase(encrypted);

        try (InputStream is = Files.newInputStream(file.uploadedFile())) {
            String objectKey = storageService.uploadFile(
                    "employees/" + emp.employeeId,
                    file.fileName(),
                    is,
                    file.size(),
                    contentType,
                    isEncrypted
            );

            EmployeeDocument doc = new EmployeeDocument();
            doc.employeeId = id;
            doc.documentType = docType;
            doc.fileName = file.fileName();
            doc.objectKey = objectKey;
            doc.contentType = contentType;
            doc.fileSize = file.size();
            doc.uploadedBy = user.username;
            doc.uploadedAt = LocalDateTime.now();
            doc.persist();

            Map<String, Object> response = new LinkedHashMap<>();
            response.put("success", true);
            response.put("message", "Document uploaded successfully");
            response.put("data", doc);
            return Response.status(Response.Status.CREATED).entity(response).build();
        } catch (Exception e) {
            return AuthResource.errorResponse(Response.Status.INTERNAL_SERVER_ERROR, "Upload failed: " + e.getMessage());
        }
    }

    @GET
    @Path(ApiPaths.DOCUMENT_DOWNLOAD)
    public Response downloadEmployeeDocument(
            @HeaderParam("Authorization") String authHeader,
            @PathParam("docId") Long docId) {
        User user = AuthResource.getUserFromToken(authHeader);
        if (user == null) {
            return AuthResource.errorResponse(Response.Status.UNAUTHORIZED, "Login required");
        }

        EmployeeDocument doc = EmployeeDocument.findById(docId);
        if (doc == null) {
            return AuthResource.errorResponse(Response.Status.NOT_FOUND, "Document not found");
        }

        try {
            String url = storageService.getPresignedUrl(doc.objectKey);
            Map<String, Object> data = new LinkedHashMap<>();
            data.put("url", url);
            data.put("fileName", doc.fileName);
            data.put("documentType", doc.documentType);
            data.put("contentType", doc.contentType);

            Map<String, Object> response = new LinkedHashMap<>();
            response.put("success", true);
            response.put("message", "Download URL generated");
            response.put("data", data);
            return Response.ok(response).build();
        } catch (Exception e) {
            return AuthResource.errorResponse(Response.Status.INTERNAL_SERVER_ERROR, "Failed to generate URL: " + e.getMessage());
        }
    }

    @DELETE
    @Path(ApiPaths.DOCUMENT_DELETE)
    @Transactional
    public Response deleteEmployeeDocument(
            @HeaderParam("Authorization") String authHeader,
            @PathParam("docId") Long docId) {
        User user = AuthResource.getUserFromToken(authHeader);
        if (user == null) {
            return AuthResource.errorResponse(Response.Status.UNAUTHORIZED, "Login required");
        }
        if (!AuthResource.isActionUser(user)) {
            return AuthResource.errorResponse(Response.Status.FORBIDDEN, "You do not have permission to delete documents");
        }

        EmployeeDocument doc = EmployeeDocument.findById(docId);
        if (doc == null) {
            return AuthResource.errorResponse(Response.Status.NOT_FOUND, "Document not found");
        }

        try {
            storageService.deleteFile(doc.objectKey);
        } catch (Exception ignored) {
        }
        doc.delete();

        Map<String, Object> response = new LinkedHashMap<>();
        response.put("success", true);
        response.put("message", "Document deleted successfully");
        return Response.ok(response).build();
    }

    // --- Employees Table Export (PDF / Excel) ---

    @GET
    @Path(ApiPaths.EXPORT_EXCEL)
    @Produces("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")
    public Response exportEmployeesExcel(@HeaderParam("Authorization") String authHeader) {
        User user = AuthResource.getUserFromToken(authHeader);
        if (user == null) {
            return AuthResource.errorResponse(Response.Status.UNAUTHORIZED, "Login required");
        }
        try {
            byte[] bytes = exportService.generateExcel("Employees", employeeHeaders(), employeeRows());
            return Response.ok(bytes)
                    .header("Content-Disposition", "attachment; filename=\"employees.xlsx\"")
                    .build();
        } catch (Exception e) {
            return AuthResource.errorResponse(Response.Status.INTERNAL_SERVER_ERROR, "Excel export failed: " + e.getMessage());
        }
    }

    @GET
    @Path(ApiPaths.EXPORT_PDF)
    @Produces("application/pdf")
    public Response exportEmployeesPdf(@HeaderParam("Authorization") String authHeader) {
        User user = AuthResource.getUserFromToken(authHeader);
        if (user == null) {
            return AuthResource.errorResponse(Response.Status.UNAUTHORIZED, "Login required");
        }
        try {
            byte[] bytes = exportService.generatePdf("Employees Report", employeeHeaders(), employeeRows());
            return Response.ok(bytes)
                    .header("Content-Disposition", "attachment; filename=\"employees.pdf\"")
                    .build();
        } catch (Exception e) {
            return AuthResource.errorResponse(Response.Status.INTERNAL_SERVER_ERROR, "PDF export failed: " + e.getMessage());
        }
    }

    private List<String> employeeHeaders() {
        return List.of("Emp ID", "Name", "Email", "Phone", "Department", "Designation", "Type", "Joining Date", "Status");
    }

    private List<List<String>> employeeRows() {
        List<Employee> list = Employee.listAll(Sort.ascending("id"));
        List<List<String>> rows = new ArrayList<>();
        for (Employee e : list) {
            String fullName = ((e.firstName != null ? e.firstName : "") + " " + (e.lastName != null ? e.lastName : "")).trim();
            rows.add(List.of(
                    safe(e.employeeId),
                    fullName,
                    safe(e.email),
                    safe(e.phone),
                    safe(e.department),
                    safe(e.designation),
                    safe(e.employeeType),
                    e.joiningDate != null ? e.joiningDate.toString() : "",
                    safe(e.status)
            ));
        }
        return rows;
    }

    private String safe(String v) {
        return v != null ? v : "";
    }
}