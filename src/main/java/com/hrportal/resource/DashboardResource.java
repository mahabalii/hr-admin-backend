package com.hrportal.resource;

import jakarta.ws.rs.GET;
import jakarta.ws.rs.HeaderParam;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import java.util.LinkedHashMap;
import java.util.Map;

import com.hrportal.entity.ApprovalRequest;
import com.hrportal.entity.Department;
import com.hrportal.entity.Employee;
import com.hrportal.entity.EmployeeTypes;
import com.hrportal.entity.User;

@Path("/dashboard")
@Produces(MediaType.APPLICATION_JSON)
public class DashboardResource {

    @GET
    @Path("/summary")
    public Response getSummary(@HeaderParam("Authorization") String authHeader) {
        User user = AuthResource.getUserFromToken(authHeader);
        if (user == null) {
            return AuthResource.errorResponse(Response.Status.UNAUTHORIZED, "Login required");
        }

        boolean isActionUser = AuthResource.isActionUser(user);

        long totalEmployees = Employee.count();
        long employeeTypes = EmployeeTypes.count();
        long departments = Department.count();
        long pendingRequests = isActionUser
                ? ApprovalRequest.count("upper(status) = ?1", "PENDING")
                : 0L;
        long myPendingRequests = isActionUser
                ? ApprovalRequest.count("upper(status) = ?1 and createdById = ?2", "PENDING", user.id)
                : 0L;

        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("totalEmployees", totalEmployees);
        summary.put("employeeTypes", employeeTypes);
        summary.put("departments", departments);
        summary.put("myPendingRequests", myPendingRequests);
        summary.put("pendingRequests", pendingRequests);
        return Response.ok(summary).build();
    }
}