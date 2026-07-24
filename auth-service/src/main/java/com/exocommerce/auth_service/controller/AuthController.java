package com.exocommerce.auth_service.controller;

import com.exocommerce.auth_service.dto.LoginRequest;
import com.exocommerce.auth_service.dto.RefreshTokenRequest;
import com.exocommerce.auth_service.dto.RegisterRequest;
import com.exocommerce.auth_service.dto.TokenResponse;
import com.exocommerce.auth_service.security.JwtUtil;
import com.exocommerce.auth_service.service.AuthService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AuthService authService;
    private final JwtUtil jwtUtil;

    // ========================
    // REGISTER
    // ========================
    @PostMapping("/register")
    public ResponseEntity<Map<String, Long>> register(
            @RequestBody RegisterRequest request
    ) {
        Long authUserId = authService.register(request);
        return ResponseEntity.ok(
                Map.of("authUserId", authUserId)
        );
    }

    // ========================
    // LOGIN (Legacy endpoint - backward compatible)
    // ========================
    @PostMapping("/login")
    public ResponseEntity<Map<String, String>> login(
            @RequestBody LoginRequest request
    ) {
        try {
            String token = authService.login(
                    request.getEmail(),
                    request.getPassword()
            );

            return ResponseEntity.ok(
                    Map.of("token", token)
            );
        } catch (Exception e) {
            e.printStackTrace();
            throw e;
        }
    }

    // ========================
    // LOGIN V2 (With Refresh Token)
    // ========================
    @PostMapping("/login/v2")
    public ResponseEntity<TokenResponse> loginV2(
            @RequestBody LoginRequest request
    ) {
        try {
            TokenResponse tokenResponse = authService.loginWithRefreshToken(
                    request.getEmail(),
                    request.getPassword()
            );

            return ResponseEntity.ok(tokenResponse);
        } catch (Exception e) {
            e.printStackTrace();
            throw e;
        }
    }

    // ========================
    // REFRESH TOKEN
    // ========================
    @PostMapping("/refresh")
    public ResponseEntity<TokenResponse> refreshToken(
            @RequestBody RefreshTokenRequest request
    ) {
        try {
            TokenResponse tokenResponse = authService.refreshAccessToken(
                    request.getRefreshToken()
            );

            return ResponseEntity.ok(tokenResponse);
        } catch (Exception e) {
            e.printStackTrace();
            throw e;
        }
    }

    // ========================
    // LOGOUT
    // ========================
    @PostMapping("/logout")
    public ResponseEntity<Map<String, String>> logout(
            @RequestHeader("Authorization") String authHeader
    ) {
        try {
            // Extract token and get userId
            String token = authHeader.substring(7); // Remove "Bearer "
            String email = jwtUtil.extractEmail(token);
            Long userId = jwtUtil.extractUserId(token);

            // Delete refresh token
            authService.logout(userId);

            return ResponseEntity.ok(
                    Map.of("message", "Logged out successfully")
            );
        } catch (Exception e) {
            e.printStackTrace();
            throw e;
        }
    }

    @GetMapping("/ping")
    public String ping() {
        return "AUTH WORKING";
    }

    @GetMapping("/health")
    public ResponseEntity<String> health() {
        return ResponseEntity.ok("Auth Service Running");
    }
}
