package com.maniayya.wms.user;

import com.maniayya.wms.exception.BusinessRuleException;
import com.maniayya.wms.exception.ConflictException;
import com.maniayya.wms.exception.NotFoundException;
import com.maniayya.wms.user.dto.CreateUserRequest;
import com.maniayya.wms.user.dto.UpdateUserRequest;
import com.maniayya.wms.user.dto.UserResponse;
import com.maniayya.wms.user.entity.Role;
import com.maniayya.wms.user.entity.User;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UserServiceTest {

    @Mock UserRepository userRepository;

    private final PasswordEncoder encoder = new BCryptPasswordEncoder();
    private UserService service;

    @BeforeEach
    void setUp() {
        service = new UserService(userRepository, encoder, new UserMapper());
    }

    @AfterEach
    void clearLogin() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void createStoresAHashNotThePassword() {
        UserResponse response = service.create(new CreateUserRequest("Ravi", "Ravi@Example.com", "s3cret-pass", Role.OPERATOR));

        ArgumentCaptor<User> saved = ArgumentCaptor.forClass(User.class);
        verify(userRepository).save(saved.capture());
        assertThat(saved.getValue().getPasswordHash()).isNotEqualTo("s3cret-pass");
        assertThat(encoder.matches("s3cret-pass", saved.getValue().getPasswordHash())).isTrue();
        assertThat(saved.getValue().getUsername()).isEqualTo("ravi");          // normalised
        assertThat(saved.getValue().getEmail()).isEqualTo("ravi@example.com");
        assertThat(response.role()).isEqualTo(Role.OPERATOR);
    }

    @Test
    void duplicateUsernameIsAConflict() {
        when(userRepository.existsByUsername("ravi")).thenReturn(true);

        assertThatThrownBy(() -> service.create(new CreateUserRequest("ravi", "r@x.com", "s3cret-pass", Role.OPERATOR)))
                .isInstanceOf(ConflictException.class);
        verify(userRepository, never()).save(any());
    }

    @Test
    void duplicateEmailIsAConflict() {
        when(userRepository.existsByEmail("r@x.com")).thenReturn(true);

        assertThatThrownBy(() -> service.create(new CreateUserRequest("ravi", "r@x.com", "s3cret-pass", Role.OPERATOR)))
                .isInstanceOf(ConflictException.class);
    }

    @Test
    void adminCanChangeAnotherUsersRoleAndActiveFlag() {
        User ravi = user("ravi", Role.OPERATOR);
        when(userRepository.findById(2L)).thenReturn(Optional.of(ravi));
        loggedInAs("admin");

        UserResponse response = service.update(2L, new UpdateUserRequest(Role.MANAGER, false));

        assertThat(response.role()).isEqualTo(Role.MANAGER);
        assertThat(response.active()).isFalse();
    }

    @Test
    void adminCannotDeactivateOrDemoteThemselves() {
        User admin = user("admin", Role.ADMIN);
        when(userRepository.findById(1L)).thenReturn(Optional.of(admin));
        loggedInAs("admin");

        assertThatThrownBy(() -> service.update(1L, new UpdateUserRequest(Role.ADMIN, false)))
                .isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(() -> service.update(1L, new UpdateUserRequest(Role.OPERATOR, true)))
                .isInstanceOf(BusinessRuleException.class);
        assertThat(admin.isActive()).isTrue();
        assertThat(admin.getRole()).isEqualTo(Role.ADMIN);
    }

    @Test
    void unknownUserIsNotFound() {
        when(userRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.get(99L)).isInstanceOf(NotFoundException.class);
    }

    private User user(String name, Role role) {
        User user = new User();
        user.setUsername(name);
        user.setEmail(name + "@x.com");
        user.setRole(role);
        return user;
    }

    private void loggedInAs(String name) {
        SecurityContextHolder.getContext().setAuthentication(new TestingAuthenticationToken(name, "n/a", "ROLE_ADMIN"));
    }
}
