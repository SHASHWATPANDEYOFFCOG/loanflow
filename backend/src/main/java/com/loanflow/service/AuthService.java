package com.loanflow.service;

import com.loanflow.dto.*;
import com.loanflow.entity.Role;
import com.loanflow.entity.User;
import com.loanflow.exception.BusinessRuleException;
import com.loanflow.exception.ResourceNotFoundException;
import com.loanflow.mapper.UserMapper;
import com.loanflow.repository.UserRepository;
import com.loanflow.security.JwtService;
import com.loanflow.security.UserPrincipal;
import lombok.RequiredArgsConstructor;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;

@Service
@RequiredArgsConstructor
public class AuthService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuthenticationManager authenticationManager;
    private final JwtService jwtService;
    private final UserMapper userMapper;

    /** Self-registration always creates an APPLICANT; staff accounts are created by an admin. */
    @Transactional
    public AuthResponse register(RegisterRequest request) {
        String email = request.email().trim().toLowerCase(Locale.ROOT);
        if (userRepository.existsByEmailIgnoreCase(email)) {
            throw new BusinessRuleException("EMAIL_TAKEN", "An account with this email already exists");
        }
        User user = userRepository.save(User.builder()
                .fullName(request.fullName().trim())
                .email(email)
                .password(passwordEncoder.encode(request.password()))
                .role(Role.APPLICANT)
                .monthlyIncome(request.monthlyIncome())
                .phone(request.phone() == null || request.phone().isBlank() ? null : request.phone())
                .enabled(true)
                .build());
        return issue(user);
    }

    @Transactional(readOnly = true)
    public AuthResponse login(LoginRequest request) {
        Authentication auth = authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(request.email().trim().toLowerCase(Locale.ROOT), request.password()));
        UserPrincipal principal = (UserPrincipal) auth.getPrincipal();
        return issue(userRepository.findById(principal.id()).orElseThrow());
    }

    @Transactional(readOnly = true)
    public UserDto me(UserPrincipal principal) {
        return userMapper.toDto(find(principal.id()));
    }

    @Transactional
    public UserDto updateProfile(UserPrincipal principal, UpdateProfileRequest request) {
        User user = find(principal.id());
        user.setFullName(request.fullName().trim());
        user.setPhone(request.phone() == null || request.phone().isBlank() ? null : request.phone());
        user.setMonthlyIncome(request.monthlyIncome());
        return userMapper.toDto(user);
    }

    private AuthResponse issue(User user) {
        JwtService.IssuedToken token = jwtService.issue(UserPrincipal.from(user));
        return new AuthResponse(token.token(), token.expiresAt(), userMapper.toDto(user));
    }

    private User find(Long id) {
        return userRepository.findById(id).orElseThrow(() -> new ResourceNotFoundException("User", id));
    }
}
