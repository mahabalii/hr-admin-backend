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

import com.hrportal.entity.Attendance;
import com.hrportal.entity.Employee;
import com.hrportal.entity.User;

@Path("/attendance")
@Produces(MediaType.APPLICATION_JSON)
public class AttendanceResource {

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
    @Path("/{id}")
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
    @Path("/{id}")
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

        existing.delete();

        Map<String, Object> response = new LinkedHashMap<>();
        response.put("success", true);
        response.put("message", "Attendance deleted successfully");
        return Response.ok(response).build();
    }
}