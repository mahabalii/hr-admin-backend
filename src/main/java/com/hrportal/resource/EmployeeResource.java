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

import com.hrportal.entity.Employee;
import com.hrportal.entity.User;

@Path("/employees")
@Produces(MediaType.APPLICATION_JSON)
public class EmployeeResource {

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
    @Path("/{id}")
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
    @Path("/{id}")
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

        existing.delete();

        Map<String, Object> response = new LinkedHashMap<>();
        response.put("success", true);
        response.put("message", "Employee deleted successfully");
        return Response.ok(response).build();
    }
}