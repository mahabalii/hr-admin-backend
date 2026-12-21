package com.hrportal.resource;

import jakarta.transaction.Transactional;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

import com.hrportal.entity.User;

@Path("/auth")
@Produces(MediaType.APPLICATION_JSON)
public class AuthResource {

    @POST
    @Path("/login")
    @Consumes(MediaType.APPLICATION_JSON)
    @Transactional
    public Response login(Map<String, String> body) {
        String username = body != null ? body.get("username") : null;
        String password = body != null ? body.get("password") : null;

        if (username == null || password == null) {
            return errorResponse(Response.Status.UNAUTHORIZED, "Invalid username or password");
        }

        User user = User.find("username", username.trim()).firstResult();
        if (user == null || !user.password.equals(password)) {
            return errorResponse(Response.Status.UNAUTHORIZED, "Invalid username or password");
        }

        String token = UUID.randomUUID().toString();
        user.token = token;

        Map<String, Object> userMap = new LinkedHashMap<>();
        userMap.put("id", String.valueOf(user.id));
        userMap.put("name", user.name);
        userMap.put("username", user.username);
        userMap.put("role", user.role);

        Map<String, Object> response = new LinkedHashMap<>();
        response.put("success", true);
        response.put("message", "Login successful");
        response.put("user", userMap);
        response.put("token", token);
        return Response.ok(response).build();
    }

    public static User getUserFromToken(String authHeader) {
        if (authHeader == null || !authHeader.startsWith("Bearer ")) {
            return null;
        }
        String token = authHeader.substring(7).trim();
        if (token.isEmpty()) {
            return null;
        }
        return User.find("token", token).firstResult();
    }

    public static boolean isActionUser(User user) {
        return user != null
                && ("MAKER".equalsIgnoreCase(user.role) || "CHECKER".equalsIgnoreCase(user.role));
    }

    public static Response errorResponse(Response.Status status, String message) {
        Map<String, Object> response = new LinkedHashMap<>();
        response.put("success", false);
        response.put("message", message);
        return Response.status(status).entity(response).build();
    }
}