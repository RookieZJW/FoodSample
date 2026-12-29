package com.campus.sample.controller;

import com.campus.sample.common.Result;
import com.campus.sample.common.SecurityUtils;
import com.campus.sample.config.JwtTokenUtil;
import com.campus.sample.domain.dto.LoginRequest;
import com.campus.sample.security.LoginUser;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import java.util.LinkedHashMap;
import java.util.Map;

@RestController
@RequiredArgsConstructor
public class AuthController {
    private final AuthenticationManager authenticationManager;
    private final JwtTokenUtil jwtTokenUtil;

    @PostMapping("/api/auth/login")
    public Result<Map<String, Object>> login(@Valid @RequestBody LoginRequest req) {
        Authentication auth = authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(req.getUsername(), req.getPassword()));
        LoginUser loginUser = (LoginUser) auth.getPrincipal();
        var u = loginUser.getUser();
        String token = jwtTokenUtil.generate(u.getUsername(), u.getRoleCode(), u.getId(), u.getRealName(), u.getCanteenId());
        Map<String, Object> user = new LinkedHashMap<>();
        user.put("id", u.getId());
        user.put("username", u.getUsername());
        user.put("realName", u.getRealName());
        user.put("roleCode", u.getRoleCode());
        user.put("canteenId", u.getCanteenId());
        return Result.ok(Map.of("token", token, "user", user));
    }

    @GetMapping("/api/auth/me")
    public Result<Map<String, Object>> me() {
        var u = SecurityUtils.currentUser().getUser();
        Map<String, Object> user = new LinkedHashMap<>();
        user.put("id", u.getId());
        user.put("username", u.getUsername());
        user.put("realName", u.getRealName());
        user.put("roleCode", u.getRoleCode());
        user.put("canteenId", u.getCanteenId());
        return Result.ok(user);
    }

    @GetMapping("/api/health")
    public Result<String> health() {
        return Result.ok("UP");
    }
}
