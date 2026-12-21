package com.hrportal.resource;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.hrportal.entity.ApprovalRequest;
import com.hrportal.entity.Attendance;
import com.hrportal.entity.Department;
import com.hrportal.entity.Designation;
import com.hrportal.entity.Employee;
import com.hrportal.entity.EmployeeTypes;
import com.hrportal.entity.User;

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
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Path("/requests")
@Produces(MediaType.APPLICATION_JSON)
public class ApprovalRequestResource {

    @Inject
    ObjectMapper objectMapper;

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

        List<ApprovalRequest> allRequests = ApprovalRequest.listAll(Sort.descending("id"));
        Set<String> allowedStatuses = parseStatusFilter(statusParam);
        String query = search != null ? search.trim().toLowerCase(Locale.ROOT) : "";

        List<ApprovalRequest> filtered = new ArrayList<>();
        for (ApprovalRequest req : allRequests) {
            String reqStatus = req.status != null ? req.status.toUpperCase(Locale.ROOT) : "";
            if (!allowedStatuses.isEmpty() && !allowedStatuses.contains(reqStatus)) {
                continue;
            }
            if (!query.isEmpty() && !matchesSearch(req, query)) {
                continue;
            }
            filtered.add(req);
        }

        int total = filtered.size();
        List<ApprovalRequest> pageItems;
        if (page != null && limit != null && page > 0 && limit > 0) {
            int from = Math.min((page - 1) * limit, total);
            int to = Math.min(from + limit, total);
            pageItems = filtered.subList(from, to);
        } else {
            pageItems = filtered;
        }

        List<Object> data = new ArrayList<>();
        for (ApprovalRequest req : pageItems) {
            data.add(toResponseMap(req));
        }

        Map<String, Object> response = new LinkedHashMap<>();
        response.put("success", true);
        response.put("message", "Requests fetched successfully");
        response.put("data", data);
        response.put("total", total);
        return Response.ok(response).build();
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

        req.payload = toJson(body.containsKey("payload") ? body.get("payload") : body);
        req.status = "PENDING";
        req.remarks = "";
        req.createdById = user.id;
        req.createdByUsername = user.username;
        req.createdByName = user.name;
        req.createdAt = LocalDateTime.now();

        req.persist();
        req.requestCode = String.format("REQ%03d", req.id);

        Map<String, Object> response = new LinkedHashMap<>();
        response.put("success", true);
        response.put("message", "Request submitted successfully");
        response.put("data", toResponseMap(req));
        return Response.status(Response.Status.CREATED).entity(response).build();
    }

    @PATCH
    @Path("/{id}/approve")
    @Consumes(MediaType.APPLICATION_JSON)
    @Transactional
    public Response approveRequest(
            @HeaderParam("Authorization") String authHeader,
            @PathParam("id") String id,
            Map<String, Object> body) {
        return reviewRequest(authHeader, id, body, "APPROVED", "");
    }

    @PATCH
    @Path("/{id}/reject")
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
        response.put("data", toResponseMap(req));
        return Response.ok(response).build();
    }

    private void applyApprovedAction(ApprovalRequest req) {
        String mod = normalizeModule(req.module);
        String action = req.action != null ? req.action.toUpperCase(Locale.ROOT) : "";

        // Skip module execution if request has no structured action data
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

    private void applyCreate(ApprovalRequest req, String mod, Map<String, Object> data) {
        data.remove("id");
        ObjectMapper mapper = safeMapper();

        try {
            switch (mod) {
                case "EMPLOYEES", "EMPLOYEE" -> {
                    if (isBlank(asText(data.get("employeeId")))) {
                        List<String> codes = new ArrayList<>();
                        List<Employee> list = Employee.listAll();
                        for (Employee e : list) codes.add(e.employeeId);
                        data.put("employeeId", generateNextCode("EMP", codes));
                    }
                    Employee entity = mapper.convertValue(data, Employee.class);
                    entity.id = null;
                    entity.persist();
                    req.recordId = String.valueOf(entity.id);
                    req.newData = toJson(entity);
                }
                case "EMPLOYEETYPES", "EMPLOYEETYPE" -> {
                    if (isBlank(asText(data.get("typeCode")))) {
                        List<String> codes = new ArrayList<>();
                        List<EmployeeTypes> list = EmployeeTypes.listAll();
                        for (EmployeeTypes e : list) codes.add(e.typeCode);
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
                        List<String> codes = new ArrayList<>();
                        List<Department> list = Department.listAll();
                        for (Department d : list) codes.add(d.departmentCode);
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
                        List<String> codes = new ArrayList<>();
                        List<Designation> list = Designation.listAll();
                        for (Designation d : list) codes.add(d.designationCode);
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

    private Map<String, Object> toResponseMap(ApprovalRequest req) {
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
        return map;
    }

    private ApprovalRequest findRequest(String idOrCode) {
        if (isBlank(idOrCode)) return null;
        ApprovalRequest req = ApprovalRequest.find("requestCode", idOrCode.trim().toUpperCase(Locale.ROOT)).firstResult();
        if (req != null) return req;
        Long numericId = parseLongId(idOrCode);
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

    private boolean matchesSearch(ApprovalRequest req, String query) {
        return contains(req.requestCode, query)
                || contains(req.module, query)
                || contains(req.action, query)
                || contains(req.createdByUsername, query)
                || contains(req.createdByName, query)
                || contains(req.reviewedByUsername, query)
                || contains(req.remarks, query)
                || contains(req.status, query)
                || contains(req.title, query)
                || contains(req.description, query);
    }

    private boolean contains(String value, String query) {
        return value != null && value.toLowerCase(Locale.ROOT).contains(query);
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

    private boolean isBlank(String val) {
        return val == null || val.trim().isEmpty();
    }

    private WebApplicationException apiError(Response.Status status, String message) {
        return new WebApplicationException(AuthResource.errorResponse(status, message));
    }
}