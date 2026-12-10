package com.company.employeemanagement.controller;

import com.company.employeemanagement.dto.AuthUserResponse;
import com.company.employeemanagement.dto.ChangePasswordRequest;
import com.company.employeemanagement.dto.ForgotPasswordRequest;
import com.company.employeemanagement.dto.ForgotPasswordResponse;
import com.company.employeemanagement.dto.LoginRequest;
import com.company.employeemanagement.dto.LoginResponse;
import com.company.employeemanagement.entity.AppUser;
import com.company.employeemanagement.repository.AppUserRepository;
import com.company.employeemanagement.security.CustomUserDetails;
import com.company.employeemanagement.security.JwtService;
import com.company.employeemanagement.security.SecurityUtils;
import com.company.employeemanagement.security.TokenBlacklistService;
import com.company.employeemanagement.service.PasswordRecoveryService;
import io.jsonwebtoken.JwtException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.time.Instant;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private static final String BEARER_PREFIX = "Bearer ";

    private final AuthenticationManager authenticationManager;
    private final AppUserRepository appUserRepository;
    private final JwtService jwtService;
    private final TokenBlacklistService tokenBlacklistService;
    private final PasswordRecoveryService passwordRecoveryService;

    public AuthController(
            AuthenticationManager authenticationManager,
            AppUserRepository appUserRepository,
            JwtService jwtService,
            TokenBlacklistService tokenBlacklistService,
            PasswordRecoveryService passwordRecoveryService) {
        this.authenticationManager = authenticationManager;
        this.appUserRepository = appUserRepository;
        this.jwtService = jwtService;
        this.tokenBlacklistService = tokenBlacklistService;
        this.passwordRecoveryService = passwordRecoveryService;
    }

    @PostMapping("/login")
    public LoginResponse login(@Valid @RequestBody LoginRequest request) {
        Authentication authentication = authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(
                        request.username().trim(),
                        request.password()));

        CustomUserDetails principal = (CustomUserDetails) authentication.getPrincipal();
        AppUser user = appUserRepository.findByUsernameIgnoreCase(principal.getUsername())
                .orElseThrow();

        String token = jwtService.generateToken(user);
        return new LoginResponse(
                token,
                "Bearer",
                jwtService.getExpirationMs(),
                toUserResponse(principal));
    }

    @PostMapping("/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void logout(HttpServletRequest request) {
        String authHeader = request.getHeader("Authorization");
        if (StringUtils.hasText(authHeader) && authHeader.startsWith(BEARER_PREFIX)) {
            String token = authHeader.substring(BEARER_PREFIX.length()).trim();
            if (StringUtils.hasText(token)) {
                try {
                    String jti = jwtService.extractJti(token);
                    Instant expiration = jwtService.extractExpiration(token);
                    tokenBlacklistService.blacklist(jti, expiration);
                } catch (JwtException | IllegalArgumentException ignored) {
                    // Ignore invalid or expired tokens on logout
                }
            }
        }
        SecurityContextHolder.clearContext();
    }

    @GetMapping("/me")
    public AuthUserResponse me() {
        return toUserResponse(SecurityUtils.getCurrentUser());
    }

    @PostMapping("/change-password")
    public LoginResponse changePassword(@Valid @RequestBody ChangePasswordRequest request) {
        return passwordRecoveryService.changePassword(request);
    }

    @PostMapping("/forgot-password")
    public ForgotPasswordResponse forgotPassword(
            @Valid @RequestBody ForgotPasswordRequest request,
            HttpServletRequest httpRequest) {
        return passwordRecoveryService.requestPasswordReset(request, httpRequest.getRemoteAddr());
    }

    private AuthUserResponse toUserResponse(CustomUserDetails principal) {
        return new AuthUserResponse(
                principal.getUserId(),
                principal.getUsername(),
                principal.getRole(),
                principal.getEmployeeId(),
                principal.getEmployeeCode(),
                principal.getFullName(),
                principal.getDepartmentId(),
                principal.getDepartmentName(),
                principal.getAvatar(),
                principal.isMustChangePassword());
    }
}
