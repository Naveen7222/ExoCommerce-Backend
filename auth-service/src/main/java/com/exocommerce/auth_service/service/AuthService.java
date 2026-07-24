package com.exocommerce.auth_service.service;

import com.exocommerce.auth_service.dto.RegisterRequest;
import com.exocommerce.auth_service.dto.TokenResponse;
import com.exocommerce.auth_service.model.User;

import java.util.Map;

public interface AuthService {
    Long register(RegisterRequest request);
    String login(String email, String password);
    TokenResponse loginWithRefreshToken(String email, String password);
    TokenResponse refreshAccessToken(String refreshToken);
    void logout(Long userId);
    void promoteUserToAdmin(String email);
    void demoteAdminToUser(String email);

}
