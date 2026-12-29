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
import com.hrportal.entity.Designation;
import com.hrportal.entity.User;

@Path(ApiPaths.DESIGNATIONS_BASE)
@Produces(MediaType.APPLICATION_JSON)
public class DesignationResource {

    @GET
    public Response getAllDesignations(@HeaderParam("Authorization") String authHeader) {
        User user = AuthResource.getUserFromToken(authHeader);
        if (user == null) {
            return AuthResource.errorResponse(Response.Status.UNAUTHORIZED, "Login required");
        }

        List<Designation> designations = Designation.listAll(Sort.ascending("id"));

        Map<String, Object> response = new LinkedHashMap<>();
        response.put("success", true);
        response.put("message", "Designations fetched successfully");
        response.put("data", designations);
        return Response.ok(response).build();
    }

    @POST
    @Consumes(MediaType.APPLICATION_JSON)
    @Transactional
    public Response createDesignation(
            @HeaderParam("Authorization") String authHeader,
            Designation designation) {
        User user = AuthResource.getUserFromToken(authHeader);
        if (user == null) {
            return AuthResource.errorResponse(Response.Status.UNAUTHORIZED, "Login required");
        }
        if (!AuthResource.isActionUser(user)) {
            return AuthResource.errorResponse(Response.Status.FORBIDDEN, "You do not have permission to create designations");
        }
        if (designation == null) {
            return AuthResource.errorResponse(Response.Status.BAD_REQUEST, "Request body is required");
        }

        designation.id = null;
        designation.persist();

        Map<String, Object> response = new LinkedHashMap<>();
        response.put("success", true);
        response.put("message", "Designation created successfully");
        response.put("data", designation);
        return Response.status(Response.Status.CREATED).entity(response).build();
    }

    @PUT
    @Path(ApiPaths.BY_ID)
    @Consumes(MediaType.APPLICATION_JSON)
    @Transactional
    public Response updateDesignation(
            @HeaderParam("Authorization") String authHeader,
            @PathParam("id") Long id,
            Designation updated) {
        User user = AuthResource.getUserFromToken(authHeader);
        if (user == null) {
            return AuthResource.errorResponse(Response.Status.UNAUTHORIZED, "Login required");
        }
        if (!AuthResource.isActionUser(user)) {
            return AuthResource.errorResponse(Response.Status.FORBIDDEN, "You do not have permission to update designations");
        }

        Designation existing = Designation.findById(id);
        if (existing == null) {
            return AuthResource.errorResponse(Response.Status.NOT_FOUND, "Designation not found");
        }
        if (updated == null) {
            return AuthResource.errorResponse(Response.Status.BAD_REQUEST, "Request body is required");
        }

        if (updated.designationCode != null) existing.designationCode = updated.designationCode;
        if (updated.designationName != null) existing.designationName = updated.designationName;
        if (updated.department != null) existing.department = updated.department;
        if (updated.status != null) existing.status = updated.status;

        Map<String, Object> response = new LinkedHashMap<>();
        response.put("success", true);
        response.put("message", "Designation updated successfully");
        response.put("data", existing);
        return Response.ok(response).build();
    }

    @DELETE
    @Path(ApiPaths.BY_ID)
    @Transactional
    public Response deleteDesignation(
            @HeaderParam("Authorization") String authHeader,
            @PathParam("id") Long id) {
        User user = AuthResource.getUserFromToken(authHeader);
        if (user == null) {
            return AuthResource.errorResponse(Response.Status.UNAUTHORIZED, "Login required");
        }
        if (!AuthResource.isActionUser(user)) {
            return AuthResource.errorResponse(Response.Status.FORBIDDEN, "You do not have permission to delete designations");
        }

        Designation existing = Designation.findById(id);
        if (existing == null) {
            return AuthResource.errorResponse(Response.Status.NOT_FOUND, "Designation not found");
        }

        existing.delete();

        Map<String, Object> response = new LinkedHashMap<>();
        response.put("success", true);
        response.put("message", "Designation deleted successfully");
        return Response.ok(response).build();
    }
}