package com.hrportal.resource;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.hrportal.config.ApiPaths;
import com.hrportal.entity.ApprovalRequest;
import com.hrportal.entity.Attendance;
import com.hrportal.entity.Department;
import com.hrportal.entity.Designation;
import com.hrportal.entity.Employee;
import com.hrportal.entity.EmployeeDocument;
import com.hrportal.entity.EmployeeTypes;
import com.hrportal.entity.User;
import com.hrportal.service.ExportService;
import com.hrportal.service.ObjectStorageService;

import io.quarkus.hibernate.orm.panache.PanacheQuery;
import io.quarkus.panache.common.Page;
import io.quarkus.panache.common.Sort;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.HeaderParam;
import jakarta.ws.rs.PATCH;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.WebApplicationException;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import java.io.InputStream;
import java.nio.file.Files;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.jboss.resteasy.reactive.RestForm;
import org.jboss.resteasy.reactive.multipart.FileUpload;

@Path(ApiPaths.REQUESTS_BASE)
@Produces(MediaType.APPLICATION_JSON)
public class ApprovalRequestResource {

    @Inject
    ObjectMapper objectMapper;

    @Inject
    ObjectStorageService storageService;

    @Inject
    ExportService exportService;

    @GET
    public Response getAllRequests(
            @HeaderParam("Authorization") String authHeader,
            @QueryParam("status") String statusParam,
            @QueryParam("search") String search,
            @QueryParam("page") Integer page,
            @QueryParam("limit") Integer limit) {

        User user = AuthResource.getUserFromToken(authHeader);
        if (user == null) {
            return AuthResource.errorResponse(Response.Status.UNAUTHORIZED, "Login required");
        }
        if (!AuthResource.isActionUser(user)) {
            return AuthResource.errorResponse(
                    Response.Status.FORBIDDEN,
                    "You do not have access to the requests module"
            );
        }

        PanacheQuery<ApprovalRequest> panacheQuery = buildFilteredQuery(statusParam, search);
        long total = panacheQuery.count();

        List<ApprovalRequest> pageItems;
        if (page != null && limit != null && page > 0 && limit > 0) {
            pageItems = panacheQuery.page(Page.of(page - 1, limit)).list();
        } else {
            pageItems = panacheQuery.list();
        }

        List<Object> data = new ArrayList<>(pageItems.size());
        for (ApprovalRequest req : pageItems) {
            data.add(toResponseMap(req, false));
        }

        Map<String, Object> response = new LinkedHashMap<>();
        response.put("success", true);
        response.put("message", "Requests fetched successfully");
        response.put("data", data);
        response.put("total", total);
        return Response.ok(response).build();
    }

    private PanacheQuery<ApprovalRequest> buildFilteredQuery(String statusParam, String search) {
        List<String> conditions = new ArrayList<>();
        Map<String, Object> params = new HashMap<>();

        Set<String> allowedStatuses = parseStatusFilter(statusParam);
        if (!allowedStatuses.isEmpty()) {
            conditions.add("upper(status) in :statuses");
            params.put("statuses", allowedStatuses);
        }

        if (!isBlank(search)) {
            conditions.add("("
                    + "lower(coalesce(requestCode, '')) like :q or "
                    + "lower(coalesce(module, '')) like :q or "
                    + "lower(coalesce(action, '')) like :q or "
                    + "lower(coalesce(createdByUsername, '')) like :q or "
                    + "lower(coalesce(createdByName, '')) like :q or "
                    + "lower(coalesce(reviewedByUsername, '')) like :q or "
                    + "lower(coalesce(remarks, '')) like :q or "
                    + "lower(coalesce(status, '')) like :q or "
                    + "lower(coalesce(title, '')) like :q or "
                    + "lower(coalesce(description, '')) like :q"
                    + ")");
            params.put("q", "%" + search.trim().toLowerCase(Locale.ROOT) + "%");
        }

        String whereClause = String.join(" and ", conditions);
        return ApprovalRequest.find(whereClause, Sort.descending("id"), params);
    }

    @POST
    @Path(ApiPaths.REQUEST_UPLOAD_PROOF)
    @Consumes(MediaType.MULTIPART_FORM_DATA)
    public Response uploadRequestProof(
            @HeaderParam("Authorization") String authHeader,
            @RestForm("file") FileUpload file,
            @RestForm("module") String module,
            @RestForm("documentType") String documentType,
            @RestForm("encrypted") String encrypted) {
        User user = AuthResource.getUserFromToken(authHeader);
        if (user == null) {
            return AuthResource.errorResponse(Response.Status.UNAUTHORIZED, "Login required");
        }
        if (!AuthResource.isActionUser(user)) {
            return AuthResource.errorResponse(Response.Status.FORBIDDEN, "You do not have permission to upload proof");
        }
        if (file == null || file.uploadedFile() == null || file.size() == 0) {
            return AuthResource.errorResponse(Response.Status.BAD_REQUEST, "File is required");
        }

        String folder = !isBlank(module) ? module.trim().toLowerCase(Locale.ROOT) : "requests";
        String docType = !isBlank(documentType) ? documentType.trim().toUpperCase(Locale.ROOT) : "SUPPORTING_DOCUMENT";
        String contentType = file.contentType() != null ? file.contentType() : "application/octet-stream";

        try (InputStream is = Files.newInputStream(file.uploadedFile())) {
            String objectKey = storageService.uploadFile(folder, file.fileName(), is, file.size(), contentType, "true".equalsIgnoreCase(encrypted));

            Map<String, Object> data = new LinkedHashMap<>();
            data.put("attachmentType", docType);
            data.put("attachmentName", file.fileName());
            data.put("attachmentObjectKey", objectKey);
            data.put("attachmentContentType", contentType);
            data.put("attachmentSize", file.size());

            Map<String, Object> response = new LinkedHashMap<>();
            response.put("success", true);
            response.put("message", "Proof uploaded successfully");
            response.put("data", data);
            return Response.status(Response.Status.CREATED).entity(response).build();
        } catch (Exception e) {
            return AuthResource.errorResponse(Response.Status.INTERNAL_SERVER_ERROR, "Upload failed: " + e.getMessage());
        }
    }

    @GET
    @Path(ApiPaths.REQUEST_ATTACHMENT_DOWNLOAD)
    public Response downloadRequestAttachment(
            @HeaderParam("Authorization") String authHeader,
            @PathParam("id") String id) {
        User user = AuthResource.getUserFromToken(authHeader);
        if (user == null) {
            return AuthResource.errorResponse(Response.Status.UNAUTHORIZED, "Login required");
        }

        ApprovalRequest req = findRequest(id);
        if (req == null) {
            return AuthResource.errorResponse(Response.Status.NOT_FOUND, "Request not found");
        }

        AttachmentInfo info = resolveAttachment(req, true);
        if (info == null || isBlank(info.objectKey)) {
            return AuthResource.errorResponse(Response.Status.NOT_FOUND, "No attachment found for this request");
        }

        try {
            String url = storageService.getPresignedUrl(info.objectKey);
            Map<String, Object> data = new LinkedHashMap<>();
            data.put("url", url);
            data.put("fileName", info.fileName);
            data.put("documentType", info.documentType);
            data.put("contentType", info.contentType);

            Map<String, Object> response = new LinkedHashMap<>();
            response.put("success", true);
            response.put("message", "Download URL generated");
            response.put("data", data);
            return Response.ok(response).build();
        } catch (Exception e) {
            return AuthResource.errorResponse(Response.Status.INTERNAL_SERVER_ERROR, "Failed to generate URL: " + e.getMessage());
        }
    }

    @GET
    @Path(ApiPaths.EXPORT_EXCEL)
    @Produces("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")
    public Response exportRequestsExcel(
            @HeaderParam("Authorization") String authHeader,
            @QueryParam("status") String statusParam) {
        User user = AuthResource.getUserFromToken(authHeader);
        if (user == null) {
            return AuthResource.errorResponse(Response.Status.UNAUTHORIZED, "Login required");
        }

        try {
            boolean isAudit = "AUDIT".equalsIgnoreCase(statusParam);
            String title = isAudit ? "Audit Logs" : "Approval Requests";
            String fileName = isAudit ? "audit_logs.xlsx" : "approval_requests.xlsx";
            byte[] bytes = exportService.generateExcel(title, exportHeaders(), buildRequestRows(statusParam));
            return Response.ok(bytes)
                    .header("Content-Disposition", "attachment; filename=\"" + fileName + "\"")
                    .build();
        } catch (Exception e) {
            return AuthResource.errorResponse(Response.Status.INTERNAL_SERVER_ERROR, "Excel export failed: " + e.getMessage());
        }
    }

    @GET
    @Path(ApiPaths.EXPORT_PDF)
    @Produces("application/pdf")
    public Response exportRequestsPdf(
            @HeaderParam("Authorization") String authHeader,
            @QueryParam("status") String statusParam) {
        User user = AuthResource.getUserFromToken(authHeader);
        if (user == null) {
            return AuthResource.errorResponse(Response.Status.UNAUTHORIZED, "Login required");
        }

        try {
            boolean isAudit = "AUDIT".equalsIgnoreCase(statusParam);
            String title = isAudit ? "Audit Logs Report" : "Approval Requests Report";
            String fileName = isAudit ? "audit_logs.pdf" : "approval_requests.pdf";
            byte[] bytes = exportService.generatePdf(title, exportHeaders(), buildRequestRows(statusParam));
            return Response.ok(bytes)
                    .header("Content-Disposition", "attachment; filename=\"" + fileName + "\"")
                    .build();
        } catch (Exception e) {
            return AuthResource.errorResponse(Response.Status.INTERNAL_SERVER_ERROR, "PDF export failed: " + e.getMessage());
        }
    }

    private List<String> exportHeaders() {
        return List.of("Request Code", "Module", "Action", "Title", "Requested By", "Requested At", "Status", "Reviewed By", "Reviewed At", "Remarks", "Attachment");
    }

    private List<List<String>> buildRequestRows(String statusParam) {
        List<ApprovalRequest> filtered = buildFilteredQuery(statusParam, null).list();
        List<List<String>> rows = new ArrayList<>(filtered.size());
        for (ApprovalRequest req : filtered) {
            String st = req.status != null ? req.status.toUpperCase(Locale.ROOT) : "";
            AttachmentInfo att = resolveAttachment(req, false);
            rows.add(List.of(
                    req.requestCode != null ? req.requestCode : "",
                    req.module != null ? req.module : "",
                    req.action != null ? req.action : "",
                    req.title != null ? req.title : "",
                    !isBlank(req.createdByUsername) ? req.createdByUsername : (req.createdByName != null ? req.createdByName : ""),
                    req.createdAt != null ? req.createdAt.toString() : "",
                    st,
                    req.reviewedByUsername != null ? req.reviewedByUsername : "-",
                    req.reviewedAt != null ? req.reviewedAt.toString() : "-",
                    req.remarks != null ? req.remarks : "",
                    (att != null && !isBlank(att.fileName)) ? att.fileName : "-"
            ));
        }
        return rows;
    }

    @POST
    @Consumes(MediaType.APPLICATION_JSON)
    @Transactional
    public Response createRequest(
            @HeaderParam("Authorization") String authHeader,
            Map<String, Object> body) {

        User user = AuthResource.getUserFromToken(authHeader);
        if (user == null) {
            return AuthResource.errorResponse(Response.Status.UNAUTHORIZED, "Login required");
        }
        if (!AuthResource.isActionUser(user)) {
            return AuthResource.errorResponse(
                    Response.Status.FORBIDDEN,
                    "You do not have permission to create requests"
            );
        }
        if (body == null) {
            return AuthResource.errorResponse(Response.Status.BAD_REQUEST, "Request body is required");
        }

        ApprovalRequest req = new ApprovalRequest();
        String moduleVal = asText(body.get("module"));
        String actionVal = asText(body.get("action"));
        req.module = moduleVal != null ? moduleVal.toUpperCase(Locale.ROOT) : null;
        req.action = actionVal != null ? actionVal.toUpperCase(Locale.ROOT) : null;
        req.title = asText(body.get("title"));
        req.description = asText(body.get("description"));
        req.recordId = body.get("recordId") != null ? asText(body.get("recordId")) : null;

        Object oldObj = body.get("oldData");
        if (oldObj != null) {
            req.oldData = toJson(oldObj);
        } else if (("UPDATE".equals(req.action) || "DELETE".equals(req.action)) && req.recordId != null) {
            Object existing = findModuleEntity(req.module, parseLongId(req.recordId));
            if (existing != null) {
                req.oldData = toJson(existing);
            }
        }

        if (body.get("newData") != null) {
            req.newData = toJson(body.get("newData"));
        }

        Map<String, Object> newDataMap = parseJsonMap(req.newData);
        req.attachmentType = firstNonBlank(asText(body.get("attachmentType")), newDataMap != null ? asText(newDataMap.get("documentType")) : null);
        req.attachmentName = firstNonBlank(asText(body.get("attachmentName")), newDataMap != null ? asText(newDataMap.get("fileName")) : null);
        req.attachmentObjectKey = firstNonBlank(asText(body.get("attachmentObjectKey")), newDataMap != null ? asText(newDataMap.get("objectKey")) : null);
        req.attachmentContentType = firstNonBlank(asText(body.get("attachmentContentType")), newDataMap != null ? asText(newDataMap.get("contentType")) : null);
        Object sizeObj = body.get("attachmentSize") != null ? body.get("attachmentSize") : (newDataMap != null ? newDataMap.get("fileSize") : null);
        if (sizeObj != null) {
            try {
                req.attachmentSize = Long.parseLong(sizeObj.toString());
            } catch (NumberFormatException ignored) {
            }
        }

        req.payload = toJson(body.containsKey("payload") ? body.get("payload") : body);
        req.status = "PENDING";
        req.remarks = "";
        req.createdById = user.id;
        req.createdByUsername = user.username;
        req.createdByName = user.name;
        req.createdAt = LocalDateTime.now();

        Long maxId = ApprovalRequest.getEntityManager()
                .createQuery("select coalesce(max(r.id), 0L) from ApprovalRequest r", Long.class)
                .getSingleResult();
        req.requestCode = String.format("REQ%03d", maxId + 1);

        req.persist();

        Map<String, Object> response = new LinkedHashMap<>();
        response.put("success", true);
        response.put("message", "Request submitted successfully");
        response.put("data", toResponseMap(req, false));
        return Response.status(Response.Status.CREATED).entity(response).build();
    }

    @PATCH
    @Path(ApiPaths.REQUEST_APPROVE)
    @Consumes(MediaType.APPLICATION_JSON)
    @Transactional
    public Response approveRequest(
            @HeaderParam("Authorization") String authHeader,
            @PathParam("id") String id,
            Map<String, Object> body) {
        return reviewRequest(authHeader, id, body, "APPROVED", "");
    }

    @PATCH
    @Path(ApiPaths.REQUEST_REJECT)
    @Consumes(MediaType.APPLICATION_JSON)
    @Transactional
    public Response rejectRequest(
            @HeaderParam("Authorization") String authHeader,
            @PathParam("id") String id,
            Map<String, Object> body) {
        return reviewRequest(authHeader, id, body, "REJECTED", "Please correct the submitted details.");
    }

    private Response reviewRequest(
            String authHeader,
            String id,
            Map<String, Object> body,
            String targetStatus,
            String defaultRemarks) {

        User user = AuthResource.getUserFromToken(authHeader);
        if (user == null) {
            return AuthResource.errorResponse(Response.Status.UNAUTHORIZED, "Login required");
        }
        if (!AuthResource.isActionUser(user)) {
            return AuthResource.errorResponse(
                    Response.Status.FORBIDDEN,
                    "You do not have permission for this action"
            );
        }

        ApprovalRequest req = findRequest(id);
        if (req == null) {
            return AuthResource.errorResponse(Response.Status.NOT_FOUND, "Request not found");
        }
        if (!"PENDING".equalsIgnoreCase(req.status)) {
            return AuthResource.errorResponse(Response.Status.BAD_REQUEST, "Request is already " + req.status);
        }
        if (req.createdById != null && req.createdById.equals(user.id)) {
            return AuthResource.errorResponse(
                    Response.Status.FORBIDDEN,
                    "You cannot approve or reject your own request"
            );
        }

        if ("APPROVED".equals(targetStatus)) {
            applyApprovedAction(req);
        }

        String remarks = (body != null && body.get("remarks") != null) ? asText(body.get("remarks")) : null;
        req.status = targetStatus;
        req.remarks = (remarks != null && !remarks.isEmpty()) ? remarks : defaultRemarks;
        req.reviewedById = user.id;
        req.reviewedByUsername = user.username;
        req.reviewedAt = LocalDateTime.now();

        Map<String, Object> response = new LinkedHashMap<>();
        response.put("success", true);
        response.put("message", "APPROVED".equals(targetStatus)
                ? "Request approved successfully"
                : "Request rejected successfully");
        response.put("data", toResponseMap(req, false));
        return Response.ok(response).build();
    }

    private void applyApprovedAction(ApprovalRequest req) {
        String mod = normalizeModule(req.module);
        String action = req.action != null ? req.action.toUpperCase(Locale.ROOT) : "";

        if (mod.isEmpty() || action.isEmpty()) {
            return;
        }

        if ("CREATE".equals(action)) {
            Map<String, Object> data = parseJsonMap(req.newData);
            if (data == null || data.isEmpty()) {
                return;
            }
            applyCreate(req, mod, new LinkedHashMap<>(data));
            return;
        }

        Long targetId = parseLongId(req.recordId);
        if (targetId == null) {
            throw apiError(Response.Status.BAD_REQUEST, "Valid recordId is required for " + action);
        }

        if ("UPDATE".equals(action)) {
            Map<String, Object> data = parseJsonMap(req.newData);
            if (data == null || data.isEmpty()) {
                throw apiError(Response.Status.BAD_REQUEST, "Updated data is missing");
            }
            applyUpdate(req, mod, targetId, new LinkedHashMap<>(data));
            return;
        }

        if ("DELETE".equals(action)) {
            applyDelete(req, mod, targetId);
            return;
        }

        throw apiError(Response.Status.BAD_REQUEST, "Unsupported action: " + action);
    }

    private void saveEmployeeAttachment(ApprovalRequest req, Long employeeDbId) {
        if (isBlank(req.attachmentObjectKey)) return;
        EmployeeDocument doc = new EmployeeDocument();
        doc.employeeId = employeeDbId;
        doc.documentType = !isBlank(req.attachmentType) ? req.attachmentType : "DOCUMENT";
        doc.fileName = req.attachmentName;
        doc.objectKey = req.attachmentObjectKey;
        doc.contentType = req.attachmentContentType;
        doc.fileSize = req.attachmentSize;
        doc.uploadedBy = req.createdByUsername;
        doc.uploadedAt = LocalDateTime.now();
        doc.persist();
    }

    private void applyCreate(ApprovalRequest req, String mod, Map<String, Object> data) {
        data.remove("id");
        ObjectMapper mapper = safeMapper();

        try {
            switch (mod) {
                case "EMPLOYEES", "EMPLOYEE" -> {
                    if (isBlank(asText(data.get("employeeId")))) {
                        List<String> codes = Employee.getEntityManager()
                                .createQuery("select e.employeeId from Employee e", String.class)
                                .getResultList();
                        data.put("employeeId", generateNextCode("EMP", codes));
                    }
                    Employee entity = mapper.convertValue(data, Employee.class);
                    entity.id = null;
                    entity.persist();
                    saveEmployeeAttachment(req, entity.id);
                    req.recordId = String.valueOf(entity.id);
                    req.newData = toJson(entity);
                }
                case "EMPLOYEETYPES", "EMPLOYEETYPE" -> {
                    if (isBlank(asText(data.get("typeCode")))) {
                        List<String> codes = EmployeeTypes.getEntityManager()
                                .createQuery("select e.typeCode from EmployeeTypes e", String.class)
                                .getResultList();
                        data.put("typeCode", generateNextCode("ET", codes));
                    }
                    EmployeeTypes entity = mapper.convertValue(data, EmployeeTypes.class);
                    entity.id = null;
                    entity.persist();
                    req.recordId = String.valueOf(entity.id);
                    req.newData = toJson(entity);
                }
                case "DEPARTMENTS", "DEPARTMENT" -> {
                    if (isBlank(asText(data.get("departmentCode")))) {
                        List<String> codes = Department.getEntityManager()
                                .createQuery("select d.departmentCode from Department d", String.class)
                                .getResultList();
                        data.put("departmentCode", generateNextCode("D", codes));
                    }
                    Department entity = mapper.convertValue(data, Department.class);
                    entity.id = null;
                    entity.persist();
                    req.recordId = String.valueOf(entity.id);
                    req.newData = toJson(entity);
                }
                case "DESIGNATIONS", "DESIGNATION" -> {
                    if (isBlank(asText(data.get("designationCode")))) {
                        List<String> codes = Designation.getEntityManager()
                                .createQuery("select d.designationCode from Designation d", String.class)
                                .getResultList();
                        data.put("designationCode", generateNextCode("DS", codes));
                    }
                    Designation entity = mapper.convertValue(data, Designation.class);
                    entity.id = null;
                    entity.persist();
                    req.recordId = String.valueOf(entity.id);
                    req.newData = toJson(entity);
                }
                case "ATTENDANCE" -> {
                    Attendance entity = mapper.convertValue(data, Attendance.class);
                    entity.id = null;
                    if (!isBlank(req.attachmentObjectKey)) {
                        entity.documentType = req.attachmentType;
                        entity.fileName = req.attachmentName;
                        entity.objectKey = req.attachmentObjectKey;
                        entity.contentType = req.attachmentContentType;
                        entity.fileSize = req.attachmentSize;
                    }
                    if (isBlank(entity.employeeName) && !isBlank(entity.employeeId)) {
                        Employee emp = Employee.find("employeeId", entity.employeeId).firstResult();
                        entity.employeeName = (emp != null)
                                ? emp.firstName + " " + emp.lastName
                                : entity.employeeId;
                    }
                    entity.persist();
                    req.recordId = String.valueOf(entity.id);
                    req.newData = toJson(entity);
                }
                default -> throw apiError(Response.Status.BAD_REQUEST, "Unsupported module: " + req.module);
            }
        } catch (WebApplicationException e) {
            throw e;
        } catch (Exception e) {
            throw apiError(Response.Status.BAD_REQUEST, "Invalid data for " + req.module + ": " + e.getMessage());
        }
    }

    private void applyUpdate(ApprovalRequest req, String mod, Long targetId, Map<String, Object> data) {
        data.remove("id");
        ObjectMapper mapper = safeMapper();

        try {
            switch (mod) {
                case "EMPLOYEES", "EMPLOYEE" -> {
                    Employee existing = Employee.findById(targetId);
                    if (existing == null) throw apiError(Response.Status.NOT_FOUND, "Employee not found");
                    if (req.oldData == null) req.oldData = toJson(existing);
                    data.remove("employeeId");
                    mapper.readerForUpdating(existing).readValue(mapper.writeValueAsString(data));
                    saveEmployeeAttachment(req, existing.id);
                    req.newData = toJson(existing);
                }
                case "EMPLOYEETYPES", "EMPLOYEETYPE" -> {
                    EmployeeTypes existing = EmployeeTypes.findById(targetId);
                    if (existing == null) throw apiError(Response.Status.NOT_FOUND, "Employee type not found");
                    if (req.oldData == null) req.oldData = toJson(existing);
                    data.remove("typeCode");
                    mapper.readerForUpdating(existing).readValue(mapper.writeValueAsString(data));
                    req.newData = toJson(existing);
                }
                case "DEPARTMENTS", "DEPARTMENT" -> {
                    Department existing = Department.findById(targetId);
                    if (existing == null) throw apiError(Response.Status.NOT_FOUND, "Department not found");
                    if (req.oldData == null) req.oldData = toJson(existing);
                    data.remove("departmentCode");
                    mapper.readerForUpdating(existing).readValue(mapper.writeValueAsString(data));
                    req.newData = toJson(existing);
                }
                case "DESIGNATIONS", "DESIGNATION" -> {
                    Designation existing = Designation.findById(targetId);
                    if (existing == null) throw apiError(Response.Status.NOT_FOUND, "Designation not found");
                    if (req.oldData == null) req.oldData = toJson(existing);
                    data.remove("designationCode");
                    mapper.readerForUpdating(existing).readValue(mapper.writeValueAsString(data));
                    req.newData = toJson(existing);
                }
                case "ATTENDANCE" -> {
                    Attendance existing = Attendance.findById(targetId);
                    if (existing == null) throw apiError(Response.Status.NOT_FOUND, "Attendance record not found");
                    if (req.oldData == null) req.oldData = toJson(existing);
                    mapper.readerForUpdating(existing).readValue(mapper.writeValueAsString(data));
                    if (!isBlank(req.attachmentObjectKey)) {
                        existing.documentType = req.attachmentType;
                        existing.fileName = req.attachmentName;
                        existing.objectKey = req.attachmentObjectKey;
                        existing.contentType = req.attachmentContentType;
                        existing.fileSize = req.attachmentSize;
                    }
                    if (isBlank(existing.employeeName) && !isBlank(existing.employeeId)) {
                        Employee emp = Employee.find("employeeId", existing.employeeId).firstResult();
                        existing.employeeName = (emp != null)
                                ? emp.firstName + " " + emp.lastName
                                : existing.employeeId;
                    }
                    req.newData = toJson(existing);
                }
                default -> throw apiError(Response.Status.BAD_REQUEST, "Unsupported module: " + req.module);
            }
        } catch (WebApplicationException e) {
            throw e;
        } catch (Exception e) {
            throw apiError(Response.Status.BAD_REQUEST, "Failed to update " + req.module + ": " + e.getMessage());
        }
    }

    private void applyDelete(ApprovalRequest req, String mod, Long targetId) {
        switch (mod) {
            case "EMPLOYEES", "EMPLOYEE" -> {
                Employee existing = Employee.findById(targetId);
                if (existing == null) throw apiError(Response.Status.NOT_FOUND, "Employee not found");
                if (req.oldData == null) req.oldData = toJson(existing);
                if (!isBlank(existing.employeeId)) {
                    Attendance.delete("employeeId", existing.employeeId);
                }
                existing.delete();
            }
            case "EMPLOYEETYPES", "EMPLOYEETYPE" -> {
                EmployeeTypes existing = EmployeeTypes.findById(targetId);
                if (existing == null) throw apiError(Response.Status.NOT_FOUND, "Employee type not found");
                if (req.oldData == null) req.oldData = toJson(existing);
                existing.delete();
            }
            case "DEPARTMENTS", "DEPARTMENT" -> {
                Department existing = Department.findById(targetId);
                if (existing == null) throw apiError(Response.Status.NOT_FOUND, "Department not found");
                if (req.oldData == null) req.oldData = toJson(existing);
                existing.delete();
            }
            case "DESIGNATIONS", "DESIGNATION" -> {
                Designation existing = Designation.findById(targetId);
                if (existing == null) throw apiError(Response.Status.NOT_FOUND, "Designation not found");
                if (req.oldData == null) req.oldData = toJson(existing);
                existing.delete();
            }
            case "ATTENDANCE" -> {
                Attendance existing = Attendance.findById(targetId);
                if (existing == null) throw apiError(Response.Status.NOT_FOUND, "Attendance record not found");
                if (req.oldData == null) req.oldData = toJson(existing);
                existing.delete();
            }
            default -> throw apiError(Response.Status.BAD_REQUEST, "Unsupported module: " + req.module);
        }
    }

    private Object findModuleEntity(String module, Long id) {
        if (id == null) return null;
        return switch (normalizeModule(module)) {
            case "EMPLOYEES", "EMPLOYEE" -> Employee.findById(id);
            case "EMPLOYEETYPES", "EMPLOYEETYPE" -> EmployeeTypes.findById(id);
            case "DEPARTMENTS", "DEPARTMENT" -> Department.findById(id);
            case "DESIGNATIONS", "DESIGNATION" -> Designation.findById(id);
            case "ATTENDANCE" -> Attendance.findById(id);
            default -> null;
        };
    }

    private static class AttachmentInfo {
        String objectKey;
        String fileName;
        String documentType;
        String contentType;
    }

    private AttachmentInfo resolveAttachment(ApprovalRequest req, boolean allowEntityFallback) {
        AttachmentInfo info = new AttachmentInfo();
        if (!isBlank(req.attachmentObjectKey)) {
            info.objectKey = req.attachmentObjectKey;
            info.fileName = req.attachmentName;
            info.documentType = req.attachmentType;
            info.contentType = req.attachmentContentType;
            return info;
        }
        Map<String, Object> newMap = parseJsonMap(req.newData);
        if (newMap != null && !isBlank(asText(newMap.get("objectKey")))) {
            info.objectKey = asText(newMap.get("objectKey"));
            info.fileName = asText(newMap.get("fileName"));
            info.documentType = asText(newMap.get("documentType"));
            info.contentType = asText(newMap.get("contentType"));
            return info;
        }
        Map<String, Object> oldMap = parseJsonMap(req.oldData);
        if (oldMap != null && !isBlank(asText(oldMap.get("objectKey")))) {
            info.objectKey = asText(oldMap.get("objectKey"));
            info.fileName = asText(oldMap.get("fileName"));
            info.documentType = asText(oldMap.get("documentType"));
            info.contentType = asText(oldMap.get("contentType"));
            return info;
        }
        if (allowEntityFallback && "ATTENDANCE".equals(normalizeModule(req.module))) {
            Long recId = parseLongId(req.recordId);
            if (recId != null) {
                Attendance att = Attendance.findById(recId);
                if (att != null && !isBlank(att.objectKey)) {
                    info.objectKey = att.objectKey;
                    info.fileName = att.fileName;
                    info.documentType = att.documentType;
                    info.contentType = att.contentType;
                    return info;
                }
            }
        }
        return null;
    }

    private Map<String, Object> toResponseMap(ApprovalRequest req, boolean allowEntityFallback) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("id", String.valueOf(req.id));
        map.put("requestCode", req.requestCode);
        map.put("module", req.module);
        map.put("action", req.action);
        map.put("recordId", req.recordId);
        map.put("title", req.title);
        map.put("description", req.description);
        map.put("oldData", parseJsonMap(req.oldData));
        map.put("newData", parseJsonMap(req.newData));
        map.put("requestedBy", !isBlank(req.createdByUsername) ? req.createdByUsername : req.createdByName);
        map.put("requestedByName", req.createdByName);
        map.put("createdById", req.createdById != null ? String.valueOf(req.createdById) : null);
        map.put("requestedAt", req.createdAt != null ? req.createdAt.toString() : null);
        map.put("status", req.status);
        map.put("remarks", req.remarks != null ? req.remarks : "");
        map.put("reviewedBy", req.reviewedByUsername);
        map.put("reviewedById", req.reviewedById != null ? String.valueOf(req.reviewedById) : null);
        map.put("reviewedAt", req.reviewedAt != null ? req.reviewedAt.toString() : null);

        AttachmentInfo att = resolveAttachment(req, allowEntityFallback);
        map.put("hasAttachment", att != null && !isBlank(att.objectKey));
        map.put("attachmentName", att != null ? att.fileName : null);
        map.put("attachmentType", att != null ? att.documentType : null);
        return map;
    }

    private ApprovalRequest findRequest(String idOrCode) {
        if (isBlank(idOrCode)) return null;
        String trimmed = idOrCode.trim();
        if (trimmed.toUpperCase(Locale.ROOT).startsWith("REQ")) {
            return ApprovalRequest.find("requestCode", trimmed.toUpperCase(Locale.ROOT)).firstResult();
        }
        Long numericId = parseLongId(trimmed);
        return numericId != null ? ApprovalRequest.findById(numericId) : null;
    }

    private Set<String> parseStatusFilter(String statusParam) {
        if (isBlank(statusParam) || "ALL".equalsIgnoreCase(statusParam.trim())) {
            return Set.of();
        }
        String normalized = statusParam.trim().toUpperCase(Locale.ROOT);
        if ("AUDIT".equals(normalized)) {
            return Set.of("APPROVED", "REJECTED");
        }
        Set<String> result = new HashSet<>();
        for (String part : normalized.split(",")) {
            if (!part.trim().isEmpty()) {
                result.add(part.trim());
            }
        }
        return result;
    }

    private String generateNextCode(String prefix, List<String> existingCodes) {
        Pattern pattern = Pattern.compile("^" + Pattern.quote(prefix) + "(\\d+)$", Pattern.CASE_INSENSITIVE);
        int highest = 0;
        for (String code : existingCodes) {
            if (code == null) continue;
            Matcher matcher = pattern.matcher(code.trim());
            if (matcher.matches()) {
                try {
                    highest = Math.max(highest, Integer.parseInt(matcher.group(1)));
                } catch (NumberFormatException ignored) {
                }
            }
        }
        return String.format("%s%03d", prefix, highest + 1);
    }

    private String normalizeModule(String module) {
        return module == null ? "" : module.toUpperCase(Locale.ROOT).replaceAll("[^A-Z]", "");
    }

    private Long parseLongId(String val) {
        if (isBlank(val)) return null;
        try {
            return Long.parseLong(val.trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private ObjectMapper safeMapper() {
        return objectMapper.copy().configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);
    }

    private Map<String, Object> parseJsonMap(String json) {
        if (isBlank(json)) return null;
        try {
            ObjectMapper mapper = safeMapper();
            return mapper.readValue(
                    json,
                    mapper.getTypeFactory().constructMapType(LinkedHashMap.class, String.class, Object.class)
            );
        } catch (Exception e) {
            return null;
        }
    }

    private String toJson(Object val) {
        if (val == null) return null;
        try {
            return objectMapper.writeValueAsString(val);
        } catch (Exception e) {
            return val.toString();
        }
    }

    private String asText(Object val) {
        return val != null ? val.toString().trim() : null;
    }

    private String firstNonBlank(String a, String b) {
        return !isBlank(a) ? a : (!isBlank(b) ? b : null);
    }

    private boolean isBlank(String val) {
        return val == null || val.trim().isEmpty();
    }

    private WebApplicationException apiError(Response.Status status, String message) {
        return new WebApplicationException(AuthResource.errorResponse(status, message));
    }
}