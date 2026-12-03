package com.matthung.ecospeak.auth;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

/** Runs after session loading and before CSRF, so anonymous mutations also return 401. */
public class LearningAccountFilter extends OncePerRequestFilter {
    private final CurrentAccount accounts;

    public LearningAccountFilter(CurrentAccount accounts) {
        this.accounts = accounts;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = request.getRequestURI().substring(request.getContextPath().length());
        return !path.startsWith("/api/dialogs");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
            FilterChain chain) throws ServletException, IOException {
        String owner;
        try {
            owner = accounts.resolve(SecurityContextHolder.getContext().getAuthentication());
        } catch (RuntimeException failure) {
            reject(response, 503, "account_unavailable");
            return;
        }
        if (owner == null) {
            reject(response, 401, "authentication_required");
            return;
        }
        request.setAttribute(CurrentAccount.REQUEST_ATTRIBUTE, owner);
        response.setHeader("Cache-Control", "no-store");
        response.setHeader("X-EcoSpeak-Account", owner);
        chain.doFilter(request, response);
    }

    private void reject(HttpServletResponse response, int status, String code) throws IOException {
        response.setStatus(status);
        response.setHeader("Cache-Control", "no-store");
        response.setContentType("application/json");
        response.getWriter().write("{\"code\":\"" + code + "\"}");
    }
}
