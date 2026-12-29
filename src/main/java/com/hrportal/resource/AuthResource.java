package com.hrportal.resource;

import jakarta.transaction.Transactional;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import com.hrportal.config.ApiPaths;
import com.hrportal.entity.User;

@Path(ApiPaths.AUTH_BASE)
@Produces(MediaType.APPLICATION_JSON)
public class AuthResource {

    private static final String SECRET = "hr-portal-secret-key-2026";

    @POST
    @Path(ApiPaths.AUTH_LOGIN)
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

        String raw = user.id + "|" + user.username + "|" + user.role + "|" + user.name;
        String payload = Base64.getUrlEncoder().withoutPadding().encodeToString(raw.getBytes(StandardCharsets.UTF_8));
        String token = payload + "." + hmac(payload);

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
        if (authHeader == null || !authHeader.startsWith("Bearer ")) return null;
        String[] parts = authHeader.substring(7).trim().split("\\.");
        if (parts.length != 2) return null;
        if (!MessageDigest.isEqual(parts[1].getBytes(StandardCharsets.UTF_8), hmac(parts[0]).getBytes(StandardCharsets.UTF_8))) {
            return null;
        }
        String[] data = new String(Base64.getUrlDecoder().decode(parts[0]), StandardCharsets.UTF_8).split("\\|", 4);
        if (data.length < 4) return null;

        User user = new User();
        user.id = Long.parseLong(data[0]);
        user.username = data[1];
        user.role = data[2];
        user.name = data[3];
        return user;
    }

    private static String hmac(String data) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(SECRET.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return Base64.getUrlEncoder().withoutPadding().encodeToString(mac.doFinal(data.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    public static boolean isActionUser(User user) {
        return user != null && ("MAKER".equalsIgnoreCase(user.role) || "CHECKER".equalsIgnoreCase(user.role));
    }

    public static Response errorResponse(Response.Status status, String message) {
        Map<String, Object> response = new LinkedHashMap<>();
        response.put("success", false);
        response.put("message", message);
        return Response.status(status).entity(response).build();
    }
}