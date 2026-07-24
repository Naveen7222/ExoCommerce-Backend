package com.exocommerce.auth_service.service;

import com.exocommerce.auth_service.dto.RegisterRequest;
import com.exocommerce.auth_service.dto.TokenResponse;
import com.exocommerce.auth_service.exception.DuplicateException;
import com.exocommerce.auth_service.exception.ResourceNotFoundException;
import com.exocommerce.auth_service.exception.UnauthorizedException;
import com.exocommerce.auth_service.exception.ValidationException;
import com.exocommerce.auth_service.model.RefreshToken;
import com.exocommerce.auth_service.model.Role;
import com.exocommerce.auth_service.model.User;
import com.exocommerce.auth_service.repository.UserRepository;
import com.exocommerce.auth_service.security.JwtUtil;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class AuthServiceImpl implements AuthService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtUtil jwtUtil;
    private final RefreshTokenService refreshTokenService;

    // ========================
    // REGISTER (AUTH ONLY)
    // ========================
    @Override
    public Long register(RegisterRequest request) {

        if (userRepository.existsByEmail(request.getEmail())) {
            throw new DuplicateException("Email already registered");
        }

        User authUser = new User();
        authUser.setEmail(request.getEmail());
        authUser.setPassword(passwordEncoder.encode(request.getPassword()));
        authUser.setRole(Role.USER);

        User saved = userRepository.save(authUser);
        return saved.getId(); // Long
    }

    // ========================
    // LOGIN (Legacy - returns only access token for backward compatibility)
    // ========================
    @Override
    public String login(String email, String password) {

        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new UnauthorizedException("Invalid credentials"));

        if (!passwordEncoder.matches(password, user.getPassword())) {
            throw new UnauthorizedException("Invalid credentials");
        }

        return jwtUtil.generateToken(user.getId(),user.getEmail(), user.getRole().name());
    }

    // ========================
    // LOGIN WITH REFRESH TOKEN (New method)
    // ========================
    @Override
    public TokenResponse loginWithRefreshToken(String email, String password) {

        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new UnauthorizedException("Invalid credentials"));

        if (!passwordEncoder.matches(password, user.getPassword())) {
            throw new UnauthorizedException("Invalid credentials");
        }

        // Generate access token
        String accessToken = jwtUtil.generateToken(user.getId(), user.getEmail(), user.getRole().name());

        // Generate refresh token
        RefreshToken refreshToken = refreshTokenService.createRefreshToken(user.getId());

        return new TokenResponse(accessToken, refreshToken.getToken());
    }

    // ========================
    // REFRESH ACCESS TOKEN
    // ========================
    @Override
    public TokenResponse refreshAccessToken(String refreshTokenStr) {

        // Find and verify refresh token
        RefreshToken refreshToken = refreshTokenService.findByToken(refreshTokenStr);
        refreshTokenService.verifyExpiration(refreshToken);

        // Get user details
        User user = userRepository.findById(refreshToken.getUserId())
                .orElseThrow(() -> new UnauthorizedException("User not found"));

        // Generate new access token
        String newAccessToken = jwtUtil.generateToken(user.getId(), user.getEmail(), user.getRole().name());

        // Return same refresh token (or generate new one if you want rotation)
        return new TokenResponse(newAccessToken, refreshToken.getToken());
    }

    // ========================
    // LOGOUT
    // ========================
    @Override
    public void logout(Long userId) {
        refreshTokenService.deleteByUserId(userId);
    }

    // ========================
    // ADMIN PROMOTION  and Demote
    // ========================
    @Override
    public void promoteUserToAdmin(String email) {

        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));

        user.setRole(Role.ADMIN);
        userRepository.save(user);
    }
    @Override
    public void demoteAdminToUser(String email) {
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));

        if (user.getRole() != Role.ADMIN) {
            throw new ValidationException("User is not an ADMIN");
        }

        user.setRole(Role.USER);
        userRepository.save(user);
    }

}
