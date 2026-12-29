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
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.jboss.resteasy.reactive.RestForm;
import org.jboss.resteasy.reactive.multipart.FileUpload;

import com.hrportal.config.ApiPaths;
import com.hrportal.entity.Attendance;
import com.hrportal.entity.Employee;
import com.hrportal.entity.User;
import com.hrportal.service.ExportService;
import com.hrportal.service.ObjectStorageService;

@Path(ApiPaths.ATTENDANCE_BASE)
@Produces(MediaType.APPLICATION_JSON)
public class AttendanceResource {

    @Inject
    ObjectStorageService storageService;

    @Inject
    ExportService exportService;

    @GET
    public Response getAllAttendance(@HeaderParam("Authorization") String authHeader) {
        User user = AuthResource.getUserFromToken(authHeader);
        if (user == null) {
            return AuthResource.errorResponse(Response.Status.UNAUTHORIZED, "Login required");
        }

        List<Attendance> records = Attendance.listAll(Sort.ascending("id"));

        Map<String, Object> response = new LinkedHashMap<>();
        response.put("success", true);
        response.put("message", "Attendance fetched successfully");
        response.put("data", records);
        return Response.ok(response).build();
    }

    @POST
    @Consumes(MediaType.APPLICATION_JSON)
    @Transactional
    public Response addAttendance(
            @HeaderParam("Authorization") String authHeader,
            Attendance attendance) {
        User user = AuthResource.getUserFromToken(authHeader);
        if (user == null) {
            return AuthResource.errorResponse(Response.Status.UNAUTHORIZED, "Login required");
        }
        if (!AuthResource.isActionUser(user)) {
            return AuthResource.errorResponse(Response.Status.FORBIDDEN, "You do not have permission to create attendance");
        }
        if (attendance == null) {
            return AuthResource.errorResponse(Response.Status.BAD_REQUEST, "Request body is required");
        }

        attendance.id = null;

        if (attendance.employeeName == null || attendance.employeeName.isBlank()) {
            Employee emp = Employee.find("employeeId", attendance.employeeId).firstResult();
            attendance.employeeName = (emp != null)
                    ? emp.firstName + " " + emp.lastName
                    : attendance.employeeId;
        }

        attendance.persist();

        Map<String, Object> response = new LinkedHashMap<>();
        response.put("success", true);
        response.put("message", "Attendance added successfully");
        response.put("data", attendance);
        return Response.status(Response.Status.CREATED).entity(response).build();
    }

    @PUT
    @Path(ApiPaths.BY_ID)
    @Consumes(MediaType.APPLICATION_JSON)
    @Transactional
    public Response updateAttendance(
            @HeaderParam("Authorization") String authHeader,
            @PathParam("id") Long id,
            Attendance updated) {
        User user = AuthResource.getUserFromToken(authHeader);
        if (user == null) {
            return AuthResource.errorResponse(Response.Status.UNAUTHORIZED, "Login required");
        }
        if (!AuthResource.isActionUser(user)) {
            return AuthResource.errorResponse(Response.Status.FORBIDDEN, "You do not have permission to update attendance");
        }

        Attendance existing = Attendance.findById(id);
        if (existing == null) {
            return AuthResource.errorResponse(Response.Status.NOT_FOUND, "Attendance record not found");
        }
        if (updated == null) {
            return AuthResource.errorResponse(Response.Status.BAD_REQUEST, "Request body is required");
        }

        if (updated.employeeId != null) existing.employeeId = updated.employeeId;
        if (updated.employeeName != null && !updated.employeeName.isBlank()) {
            existing.employeeName = updated.employeeName;
        } else if (updated.employeeId != null) {
            Employee emp = Employee.find("employeeId", existing.employeeId).firstResult();
            existing.employeeName = (emp != null) ? emp.firstName + " " + emp.lastName : existing.employeeId;
        }
        if (updated.date != null) existing.date = updated.date;
        if (updated.checkIn != null) existing.checkIn = updated.checkIn;
        if (updated.checkOut != null) existing.checkOut = updated.checkOut;
        if (updated.status != null) existing.status = updated.status;

        Map<String, Object> response = new LinkedHashMap<>();
        response.put("success", true);
        response.put("message", "Attendance updated successfully");
        response.put("data", existing);
        return Response.ok(response).build();
    }

    @DELETE
    @Path(ApiPaths.BY_ID)
    @Transactional
    public Response deleteAttendance(
            @HeaderParam("Authorization") String authHeader,
            @PathParam("id") Long id) {
        User user = AuthResource.getUserFromToken(authHeader);
        if (user == null) {
            return AuthResource.errorResponse(Response.Status.UNAUTHORIZED, "Login required");
        }
        if (!AuthResource.isActionUser(user)) {
            return AuthResource.errorResponse(Response.Status.FORBIDDEN, "You do not have permission to delete attendance");
        }

        Attendance existing = Attendance.findById(id);
        if (existing == null) {
            return AuthResource.errorResponse(Response.Status.NOT_FOUND, "Attendance record not found");
        }

        if (existing.objectKey != null && !existing.objectKey.isBlank()) {
            try {
                storageService.deleteFile(existing.objectKey);
            } catch (Exception ignored) {
            }
        }

        existing.delete();

        Map<String, Object> response = new LinkedHashMap<>();
        response.put("success", true);
        response.put("message", "Attendance deleted successfully");
        return Response.ok(response).build();
    }

    // --- Attendance Documents ---

    @GET
    @Path(ApiPaths.DOCUMENTS)
    public Response getAttendanceDocuments(
            @HeaderParam("Authorization") String authHeader,
            @PathParam("id") Long id) {
        User user = AuthResource.getUserFromToken(authHeader);
        if (user == null) {
            return AuthResource.errorResponse(Response.Status.UNAUTHORIZED, "Login required");
        }

        Attendance existing = Attendance.findById(id);
        if (existing == null) {
            return AuthResource.errorResponse(Response.Status.NOT_FOUND, "Attendance record not found");
        }

        var docs = new ArrayList<>();
        if (existing.objectKey != null && !existing.objectKey.isBlank()) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("id", existing.id);
            item.put("attendanceId", existing.id);
            item.put("documentType", existing.documentType != null ? existing.documentType : "SUPPORTING_DOCUMENT");
            item.put("fileName", existing.fileName);
            item.put("objectKey", existing.objectKey);
            item.put("contentType", existing.contentType);
            item.put("fileSize", existing.fileSize);
            docs.add(item);
        }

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
    public Response uploadAttendanceDocument(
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

        Attendance existing = Attendance.findById(id);
        if (existing == null) {
            return AuthResource.errorResponse(Response.Status.NOT_FOUND, "Attendance record not found");
        }
        if (file == null || file.uploadedFile() == null || file.size() == 0) {
            return AuthResource.errorResponse(Response.Status.BAD_REQUEST, "File is required");
        }

        String docType = (documentType != null && !documentType.isBlank())
                ? documentType.trim().toUpperCase(Locale.ROOT)
                : "SUPPORTING_DOCUMENT";
        String contentType = file.contentType() != null ? file.contentType() : "application/octet-stream";

        try (InputStream is = Files.newInputStream(file.uploadedFile())) {
            if (existing.objectKey != null && !existing.objectKey.isBlank()) {
                try {
                    storageService.deleteFile(existing.objectKey);
                } catch (Exception ignored) {
                }
            }

            String objectKey = storageService.uploadFile(
                    "attendance/" + existing.employeeId,
                    file.fileName(),
                    is,
                    file.size(),
                    contentType,
                    "true".equalsIgnoreCase(encrypted)
            );

            existing.documentType = docType;
            existing.fileName = file.fileName();
            existing.objectKey = objectKey;
            existing.contentType = contentType;
            existing.fileSize = file.size();

            Map<String, Object> response = new LinkedHashMap<>();
            response.put("success", true);
            response.put("message", "Document uploaded successfully");
            response.put("data", existing);
            return Response.status(Response.Status.CREATED).entity(response).build();
        } catch (Exception e) {
            return AuthResource.errorResponse(Response.Status.INTERNAL_SERVER_ERROR, "Upload failed: " + e.getMessage());
        }
    }

    @GET
    @Path(ApiPaths.ATTENDANCE_DOC_DOWNLOAD)
    public Response downloadAttendanceDocument(
            @HeaderParam("Authorization") String authHeader,
            @PathParam("id") Long id) {
        User user = AuthResource.getUserFromToken(authHeader);
        if (user == null) {
            return AuthResource.errorResponse(Response.Status.UNAUTHORIZED, "Login required");
        }

        Attendance existing = Attendance.findById(id);
        if (existing == null) {
            return AuthResource.errorResponse(Response.Status.NOT_FOUND, "Attendance record not found");
        }
        if (existing.objectKey == null || existing.objectKey.isBlank()) {
            return AuthResource.errorResponse(Response.Status.NOT_FOUND, "No document attached to this record");
        }

        try {
            String url = storageService.getPresignedUrl(existing.objectKey);
            Map<String, Object> data = new LinkedHashMap<>();
            data.put("url", url);
            data.put("fileName", existing.fileName);
            data.put("documentType", existing.documentType);
            data.put("contentType", existing.contentType);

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
    @Path(ApiPaths.ATTENDANCE_DOC_DELETE)
    @Transactional
    public Response deleteAttendanceDocument(
            @HeaderParam("Authorization") String authHeader,
            @PathParam("id") Long id) {
        User user = AuthResource.getUserFromToken(authHeader);
        if (user == null) {
            return AuthResource.errorResponse(Response.Status.UNAUTHORIZED, "Login required");
        }
        if (!AuthResource.isActionUser(user)) {
            return AuthResource.errorResponse(Response.Status.FORBIDDEN, "You do not have permission to delete documents");
        }

        Attendance existing = Attendance.findById(id);
        if (existing == null) {
            return AuthResource.errorResponse(Response.Status.NOT_FOUND, "Attendance record not found");
        }
        if (existing.objectKey != null && !existing.objectKey.isBlank()) {
            try {
                storageService.deleteFile(existing.objectKey);
            } catch (Exception ignored) {
            }
        }

        existing.documentType = null;
        existing.fileName = null;
        existing.objectKey = null;
        existing.contentType = null;
        existing.fileSize = null;

        Map<String, Object> response = new LinkedHashMap<>();
        response.put("success", true);
        response.put("message", "Document deleted successfully");
        return Response.ok(response).build();
    }

    // --- Attendance Table Export (PDF / Excel) ---

    @GET
    @Path(ApiPaths.EXPORT_EXCEL)
    @Produces("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")
    public Response exportAttendanceExcel(@HeaderParam("Authorization") String authHeader) {
        User user = AuthResource.getUserFromToken(authHeader);
        if (user == null) {
            return AuthResource.errorResponse(Response.Status.UNAUTHORIZED, "Login required");
        }
        try {
            byte[] bytes = exportService.generateExcel("Attendance", attendanceHeaders(), attendanceRows());
            return Response.ok(bytes)
                    .header("Content-Disposition", "attachment; filename=\"attendance.xlsx\"")
                    .build();
        } catch (Exception e) {
            return AuthResource.errorResponse(Response.Status.INTERNAL_SERVER_ERROR, "Excel export failed: " + e.getMessage());
        }
    }

    @GET
    @Path(ApiPaths.EXPORT_PDF)
    @Produces("application/pdf")
    public Response exportAttendancePdf(@HeaderParam("Authorization") String authHeader) {
        User user = AuthResource.getUserFromToken(authHeader);
        if (user == null) {
            return AuthResource.errorResponse(Response.Status.UNAUTHORIZED, "Login required");
        }
        try {
            byte[] bytes = exportService.generatePdf("Attendance Report", attendanceHeaders(), attendanceRows());
            return Response.ok(bytes)
                    .header("Content-Disposition", "attachment; filename=\"attendance.pdf\"")
                    .build();
        } catch (Exception e) {
            return AuthResource.errorResponse(Response.Status.INTERNAL_SERVER_ERROR, "PDF export failed: " + e.getMessage());
        }
    }

    private List<String> attendanceHeaders() {
        return List.of("Emp ID", "Employee Name", "Date", "Check In", "Check Out", "Status", "Attached Document");
    }

    private List<List<String>> attendanceRows() {
        List<Attendance> list = Attendance.listAll(Sort.ascending("id"));
        List<List<String>> rows = new ArrayList<>();
        for (Attendance a : list) {
            rows.add(List.of(
                    safe(a.employeeId),
                    safe(a.employeeName),
                    a.date != null ? a.date.toString() : "",
                    safe(a.checkIn),
                    safe(a.checkOut),
                    safe(a.status),
                    safe(a.fileName)
            ));
        }
        return rows;
    }

    private String safe(String v) {
        return v != null ? v : "";
    }
}