package com.goodspace.api.auth;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import com.goodspace.api.user.AccountStatus;
import com.goodspace.api.user.UserRepository;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

public class JwtAuthenticationFilter extends OncePerRequestFilter {
    private final JwtService jwtService;
    private final UserRepository users;
    private final SessionCookie sessionCookie;

    public JwtAuthenticationFilter(JwtService jwtService, UserRepository users, SessionCookie sessionCookie) {
        this.jwtService = jwtService;
        this.users = users;
        this.sessionCookie = sessionCookie;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        String token = sessionCookie.read(request).orElse(null);
        if (token != null) {
            try {
                Claims claims = jwtService.parseToken(token);
                String email = claims.getSubject();
                var user = users.findByEmail(email).orElse(null);
                if (user == null || user.getAccountStatus() == AccountStatus.REJECTED
                        || user.getSessionVersion() != JwtService.sessionVersion(claims)) {
                    SecurityContextHolder.clearContext();
                    filterChain.doFilter(request, response);
                    return;
                }
                String role = user.getAccountStatus() == AccountStatus.PENDING
                        ? "ROLE_PENDING"
                        : "ROLE_" + user.getRole().name();
                var authentication = new UsernamePasswordAuthenticationToken(
                        email, null, java.util.List.of(new SimpleGrantedAuthority(role)));
                SecurityContextHolder.getContext().setAuthentication(authentication);
            } catch (JwtException | IllegalArgumentException exception) {
                SecurityContextHolder.clearContext();
            }
        }
        filterChain.doFilter(request, response);
    }
}
