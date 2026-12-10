package com.maniayya.wms.auth;

import com.maniayya.wms.auth.dto.LoginRequest;
import com.maniayya.wms.auth.dto.LoginResponse;
import com.maniayya.wms.common.CurrentUser;
import com.maniayya.wms.exception.NotFoundException;
import com.maniayya.wms.exception.UnauthorizedException;
import com.maniayya.wms.security.JwtService;
import com.maniayya.wms.user.UserMapper;
import com.maniayya.wms.user.UserRepository;
import com.maniayya.wms.user.dto.UserResponse;
import com.maniayya.wms.user.entity.User;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class AuthService {

    /** The same answer for "no such user", "wrong password" and "inactive": do not help attackers guess names. */
    private static final String BAD_LOGIN = "Invalid username or password";

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final UserMapper userMapper;

    public LoginResponse login(LoginRequest request) {
        User user = userRepository.findByUsername(request.username())
                .filter(User::isActive)
                .filter(found -> passwordEncoder.matches(request.password(), found.getPasswordHash()))
                .orElseThrow(() -> {
                    log.warn("Failed login for '{}'", request.username());
                    return new UnauthorizedException(BAD_LOGIN);
                });
        log.info("User {} logged in", user.getUsername());
        return new LoginResponse(jwtService.issue(user), "Bearer", jwtService.lifetime().toSeconds(),
                user.getUsername(), user.getRole());
    }

    /** The logged-in user, read from the database (so a role change shows up here at once). */
    public UserResponse me() {
        return userRepository.findByUsername(CurrentUser.name())
                .map(userMapper::toResponse)
                .orElseThrow(() -> new NotFoundException("User not found: " + CurrentUser.name()));
    }
}
