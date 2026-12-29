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
import com.hrportal.entity.EmployeeTypes;
import com.hrportal.entity.User;

@Path(ApiPaths.EMPLOYEE_TYPES_BASE)
@Produces(MediaType.APPLICATION_JSON)
public class EmployeeTypesResource {

    @GET
    public Response getAllEmployeeTypes(@HeaderParam("Authorization") String authHeader) {
        User user = AuthResource.getUserFromToken(authHeader);
        if (user == null) {
            return AuthResource.errorResponse(Response.Status.UNAUTHORIZED, "Login required");
        }

        List<EmployeeTypes> employeeTypes = EmployeeTypes.listAll(Sort.ascending("id"));

        Map<String, Object> response = new LinkedHashMap<>();
        response.put("success", true);
        response.put("message", "Employee types fetched successfully");
        response.put("data", employeeTypes);
        return Response.ok(response).build();
    }

    @POST
    @Consumes(MediaType.APPLICATION_JSON)
    @Transactional
    public Response createEmployeeType(
            @HeaderParam("Authorization") String authHeader,
            EmployeeTypes employeeType) {
        User user = AuthResource.getUserFromToken(authHeader);
        if (user == null) {
            return AuthResource.errorResponse(Response.Status.UNAUTHORIZED, "Login required");
        }
        if (!AuthResource.isActionUser(user)) {
            return AuthResource.errorResponse(Response.Status.FORBIDDEN, "You do not have permission to create employee types");
        }
        if (employeeType == null) {
            return AuthResource.errorResponse(Response.Status.BAD_REQUEST, "Request body is required");
        }

        employeeType.id = null;
        employeeType.persist();

        Map<String, Object> response = new LinkedHashMap<>();
        response.put("success", true);
        response.put("message", "Employee type created successfully");
        response.put("data", employeeType);
        return Response.status(Response.Status.CREATED).entity(response).build();
    }

    @PUT
    @Path(ApiPaths.BY_ID)
    @Consumes(MediaType.APPLICATION_JSON)
    @Transactional
    public Response updateEmployeeType(
            @HeaderParam("Authorization") String authHeader,
            @PathParam("id") Long id,
            EmployeeTypes updated) {
        User user = AuthResource.getUserFromToken(authHeader);
        if (user == null) {
            return AuthResource.errorResponse(Response.Status.UNAUTHORIZED, "Login required");
        }
        if (!AuthResource.isActionUser(user)) {
            return AuthResource.errorResponse(Response.Status.FORBIDDEN, "You do not have permission to update employee types");
        }

        EmployeeTypes existing = EmployeeTypes.findById(id);
        if (existing == null) {
            return AuthResource.errorResponse(Response.Status.NOT_FOUND, "Employee type not found");
        }
        if (updated == null) {
            return AuthResource.errorResponse(Response.Status.BAD_REQUEST, "Request body is required");
        }

        if (updated.typeCode != null) existing.typeCode = updated.typeCode;
        if (updated.typeName != null) existing.typeName = updated.typeName;
        if (updated.description != null) existing.description = updated.description;
        if (updated.status != null) existing.status = updated.status;

        Map<String, Object> response = new LinkedHashMap<>();
        response.put("success", true);
        response.put("message", "Employee type updated successfully");
        response.put("data", existing);
        return Response.ok(response).build();
    }

    @DELETE
    @Path(ApiPaths.BY_ID)
    @Transactional
    public Response deleteEmployeeType(
            @HeaderParam("Authorization") String authHeader,
            @PathParam("id") Long id) {
        User user = AuthResource.getUserFromToken(authHeader);
        if (user == null) {
            return AuthResource.errorResponse(Response.Status.UNAUTHORIZED, "Login required");
        }
        if (!AuthResource.isActionUser(user)) {
            return AuthResource.errorResponse(Response.Status.FORBIDDEN, "You do not have permission to delete employee types");
        }

        EmployeeTypes existing = EmployeeTypes.findById(id);
        if (existing == null) {
            return AuthResource.errorResponse(Response.Status.NOT_FOUND, "Employee type not found");
        }

        existing.delete();

        Map<String, Object> response = new LinkedHashMap<>();
        response.put("success", true);
        response.put("message", "Employee type deleted successfully");
        return Response.ok(response).build();
    }
}