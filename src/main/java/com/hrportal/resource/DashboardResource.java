package com.hrportal.resource;

import jakarta.ws.rs.GET;
import jakarta.ws.rs.HeaderParam;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import java.util.LinkedHashMap;
import java.util.Map;

import com.hrportal.config.ApiPaths;
import com.hrportal.entity.ApprovalRequest;
import com.hrportal.entity.User;

@Path(ApiPaths.DASHBOARD_BASE)
@Produces(MediaType.APPLICATION_JSON)
public class DashboardResource {

    @GET
    @Path(ApiPaths.DASHBOARD_SUMMARY)
    public Response getSummary(@HeaderParam("Authorization") String authHeader) {
        User user = AuthResource.getUserFromToken(authHeader);
        if (user == null) {
            return AuthResource.errorResponse(Response.Status.UNAUTHORIZED, "Login required");
        }

        boolean isActionUser = AuthResource.isActionUser(user);

        Object[] row = (Object[]) ApprovalRequest.getEntityManager()
                .createQuery(
                        "select " +
                        "(select count(e) from Employee e), " +
                        "(select count(et) from EmployeeTypes et), " +
                        "(select count(d) from Department d), " +
                        "count(r), " +
                        "coalesce(sum(case when r.createdById = :uid then 1L else 0L end), 0L) " +
                        "from ApprovalRequest r where upper(r.status) = 'PENDING'"
                )
                .setParameter("uid", user.id)
                .getSingleResult();

        long totalEmployees = ((Number) row[0]).longValue();
        long employeeTypes = ((Number) row[1]).longValue();
        long departments = ((Number) row[2]).longValue();
        long pendingRequests = isActionUser ? ((Number) row[3]).longValue() : 0L;
        long myPendingRequests = isActionUser ? ((Number) row[4]).longValue() : 0L;

        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("totalEmployees", totalEmployees);
        summary.put("employeeTypes", employeeTypes);
        summary.put("departments", departments);
        summary.put("myPendingRequests", myPendingRequests);
        summary.put("pendingRequests", pendingRequests);
        return Response.ok(summary).build();
    }
}