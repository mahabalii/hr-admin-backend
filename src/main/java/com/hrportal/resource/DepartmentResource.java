package com.hrportal.resource;

import io.quarkus.panache.common.Sort;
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
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.hrportal.config.ApiPaths;
import com.hrportal.entity.Department;
import com.hrportal.entity.User;

@Path(ApiPaths.DEPARTMENTS_BASE)
@Produces(MediaType.APPLICATION_JSON)
public class DepartmentResource {

    @GET
    public Response getAllDepartments(@HeaderParam("Authorization") String authHeader) {
        User user = AuthResource.getUserFromToken(authHeader);
        if (user == null) {
            return AuthResource.errorResponse(Response.Status.UNAUTHORIZED, "Login required");
        }

        List<Department> departments = Department.listAll(Sort.ascending("id"));

        Map<String, Object> response = new LinkedHashMap<>();
        response.put("success", true);
        response.put("message", "Departments fetched successfully");
        response.put("data", departments);
        return Response.ok(response).build();
    }

    @POST
    @Consumes(MediaType.APPLICATION_JSON)
    @Transactional
    public Response createDepartment(
            @HeaderParam("Authorization") String authHeader,
            Department department) {
        User user = AuthResource.getUserFromToken(authHeader);
        if (user == null) {
            return AuthResource.errorResponse(Response.Status.UNAUTHORIZED, "Login required");
        }
        if (!AuthResource.isActionUser(user)) {
            return AuthResource.errorResponse(Response.Status.FORBIDDEN, "You do not have permission to create departments");
        }
        if (department == null) {
            return AuthResource.errorResponse(Response.Status.BAD_REQUEST, "Request body is required");
        }

        department.id = null;
        department.persist();

        Map<String, Object> response = new LinkedHashMap<>();
        response.put("success", true);
        response.put("message", "Department created successfully");
        response.put("data", department);
        return Response.status(Response.Status.CREATED).entity(response).build();
    }

    @PUT
    @Path(ApiPaths.BY_ID)
    @Consumes(MediaType.APPLICATION_JSON)
    @Transactional
    public Response updateDepartment(
            @HeaderParam("Authorization") String authHeader,
            @PathParam("id") Long id,
            Department updated) {
        User user = AuthResource.getUserFromToken(authHeader);
        if (user == null) {
            return AuthResource.errorResponse(Response.Status.UNAUTHORIZED, "Login required");
        }
        if (!AuthResource.isActionUser(user)) {
            return AuthResource.errorResponse(Response.Status.FORBIDDEN, "You do not have permission to update departments");
        }

        Department existing = Department.findById(id);
        if (existing == null) {
            return AuthResource.errorResponse(Response.Status.NOT_FOUND, "Department not found");
        }
        if (updated == null) {
            return AuthResource.errorResponse(Response.Status.BAD_REQUEST, "Request body is required");
        }

        if (updated.departmentCode != null) existing.departmentCode = updated.departmentCode;
        if (updated.departmentName != null) existing.departmentName = updated.departmentName;
        if (updated.description != null) existing.description = updated.description;
        if (updated.status != null) existing.status = updated.status;

        Map<String, Object> response = new LinkedHashMap<>();
        response.put("success", true);
        response.put("message", "Department updated successfully");
        response.put("data", existing);
        return Response.ok(response).build();
    }

    @DELETE
    @Path(ApiPaths.BY_ID)
    @Transactional
    public Response deleteDepartment(
            @HeaderParam("Authorization") String authHeader,
            @PathParam("id") Long id) {
        User user = AuthResource.getUserFromToken(authHeader);
        if (user == null) {
            return AuthResource.errorResponse(Response.Status.UNAUTHORIZED, "Login required");
        }
        if (!AuthResource.isActionUser(user)) {
            return AuthResource.errorResponse(Response.Status.FORBIDDEN, "You do not have permission to delete departments");
        }

        Department existing = Department.findById(id);
        if (existing == null) {
            return AuthResource.errorResponse(Response.Status.NOT_FOUND, "Department not found");
        }

        existing.delete();

        Map<String, Object> response = new LinkedHashMap<>();
        response.put("success", true);
        response.put("message", "Department deleted successfully");
        return Response.ok(response).build();
    }
}