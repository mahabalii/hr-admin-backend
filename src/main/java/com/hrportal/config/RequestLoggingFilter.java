package com.hrportal.config;

import jakarta.ws.rs.container.ContainerRequestContext;
import jakarta.ws.rs.container.ContainerRequestFilter;
import jakarta.ws.rs.container.ContainerResponseContext;
import jakarta.ws.rs.container.ContainerResponseFilter;
import jakarta.ws.rs.ext.Provider;
import org.jboss.logging.Logger;

@Provider
public class RequestLoggingFilter implements ContainerRequestFilter, ContainerResponseFilter {

    private static final Logger LOG = Logger.getLogger("API");
    private static final String START_TIME = "req-start-time";

    @Override
    public void filter(ContainerRequestContext requestContext) {
        requestContext.setProperty(START_TIME, System.currentTimeMillis());
        String method = requestContext.getMethod();
        String path = requestContext.getUriInfo().getRequestUri().getRawPath();
        String query = requestContext.getUriInfo().getRequestUri().getRawQuery();
        String fullPath = (query != null && !query.isEmpty()) ? path + "?" + query : path;

        LOG.infof("---> %s %s", method, fullPath);
    }

    @Override
    public void filter(ContainerRequestContext requestContext, ContainerResponseContext responseContext) {
        Object startObj = requestContext.getProperty(START_TIME);
        long duration = (startObj instanceof Long start) ? (System.currentTimeMillis() - start) : 0L;

        String method = requestContext.getMethod();
        String path = requestContext.getUriInfo().getRequestUri().getRawPath();
        int status = responseContext.getStatus();

        LOG.infof("<--- %s %s | %d (%d ms)%n", method, path, status, duration);
    }
}