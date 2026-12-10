package com.maniayya.wms.auth;

import com.maniayya.wms.auth.dto.LoginRequest;
import com.maniayya.wms.auth.dto.LoginResponse;
import com.maniayya.wms.exception.UnauthorizedException;
import com.maniayya.wms.security.JwtService;
import com.maniayya.wms.user.UserMapper;
import com.maniayya.wms.user.UserRepository;
import com.maniayya.wms.user.entity.Role;
import com.maniayya.wms.user.entity.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Duration;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    @Mock UserRepository userRepository;
    @Mock JwtService jwtService;

    private final PasswordEncoder encoder = new BCryptPasswordEncoder();
    private AuthService service;
    private User maya;

    @BeforeEach
    void setUp() {
        service = new AuthService(userRepository, encoder, jwtService, new UserMapper());
        maya = new User();
        maya.setUsername("maya");
        maya.setRole(Role.MANAGER);
        maya.setPasswordHash(encoder.encode("correct-horse"));
    }

    @Test
    void correctPasswordReturnsTokenAndRole() {
        when(userRepository.findByUsername("maya")).thenReturn(Optional.of(maya));
        when(jwtService.issue(maya)).thenReturn("the.jwt.token");
        when(jwtService.lifetime()).thenReturn(Duration.ofMinutes(60));

        LoginResponse response = service.login(new LoginRequest("Maya ", "correct-horse"));

        assertThat(response.accessToken()).isEqualTo("the.jwt.token");
        assertThat(response.tokenType()).isEqualTo("Bearer");
        assertThat(response.expiresInSeconds()).isEqualTo(3600);
        assertThat(response.role()).isEqualTo(Role.MANAGER);
    }

    @Test
    void wrongPasswordIsRejected() {
        when(userRepository.findByUsername("maya")).thenReturn(Optional.of(maya));

        assertThatThrownBy(() -> service.login(new LoginRequest("maya", "wrong")))
                .isInstanceOf(UnauthorizedException.class)
                .hasMessage("Invalid username or password");
        verify(jwtService, never()).issue(maya);
    }

    @Test
    void unknownUserGetsTheSameMessage() {
        when(userRepository.findByUsername("ghost")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.login(new LoginRequest("ghost", "x")))
                .isInstanceOf(UnauthorizedException.class)
                .hasMessage("Invalid username or password");
    }

    @Test
    void inactiveUserCannotLogInEvenWithTheRightPassword() {
        maya.setActive(false);
        when(userRepository.findByUsername("maya")).thenReturn(Optional.of(maya));

        assertThatThrownBy(() -> service.login(new LoginRequest("maya", "correct-horse")))
                .isInstanceOf(UnauthorizedException.class);
        verify(jwtService, never()).issue(maya);
    }
}
