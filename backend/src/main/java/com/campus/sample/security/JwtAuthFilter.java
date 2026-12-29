package com.campus.sample.security;

import com.campus.sample.config.JwtTokenUtil;
import io.jsonwebtoken.Claims;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import java.io.IOException;
import java.util.List;

@Component
@RequiredArgsConstructor
public class JwtAuthFilter extends OncePerRequestFilter {
    private final JwtTokenUtil jwtTokenUtil;

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String header = request.getHeader("Authorization");
        if (header != null && header.startsWith("Bearer ")) {
            try {
                Claims claims = jwtTokenUtil.parse(header.substring(7));
                String role = claims.get("role", String.class);
                Long userId = claims.get("userId", Number.class).longValue();
                String realName = claims.get("realName", String.class);
                Long canteenId = claims.get("canteenId", Number.class) == null ? null
                        : claims.get("canteenId", Number.class).longValue();
                LoginUser principal = new LoginUser(new com.campus.sample.domain.entity.SysUser());
                principal.getUser().setId(userId);
                principal.getUser().setUsername(claims.getSubject());
                principal.getUser().setRealName(realName);
                principal.getUser().setRoleCode(role);
                principal.getUser().setCanteenId(canteenId);
                UsernamePasswordAuthenticationToken auth = new UsernamePasswordAuthenticationToken(
                        principal, null, List.of(new SimpleGrantedAuthority("ROLE_" + role)));
                SecurityContextHolder.getContext().setAuthentication(auth);
            } catch (Exception ignored) {
                SecurityContextHolder.clearContext();
            }
        }
        chain.doFilter(request, response);
    }
}
