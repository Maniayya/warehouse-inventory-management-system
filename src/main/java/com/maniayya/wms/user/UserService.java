package com.maniayya.wms.user;

import com.maniayya.wms.common.CurrentUser;
import com.maniayya.wms.common.Filters;
import com.maniayya.wms.common.PageResponse;
import com.maniayya.wms.exception.BusinessRuleException;
import com.maniayya.wms.exception.ConflictException;
import com.maniayya.wms.exception.NotFoundException;
import com.maniayya.wms.user.dto.CreateUserRequest;
import com.maniayya.wms.user.dto.UpdateUserRequest;
import com.maniayya.wms.user.dto.UserResponse;
import com.maniayya.wms.user.entity.Role;
import com.maniayya.wms.user.entity.User;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/** User management. Only ADMIN reaches this (see SecurityConfig). */
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class UserService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final UserMapper mapper;

    public PageResponse<UserResponse> search(String username, Role role, Boolean active, Pageable pageable) {
        Specification<User> filter = Specification.allOf(List.of(
                Filters.contains("username", username),
                Filters.equalTo("role", role),
                Filters.equalTo("active", active)));
        return PageResponse.from(userRepository.findAll(filter, pageable).map(mapper::toResponse));
    }

    public UserResponse get(Long id) {
        return mapper.toResponse(find(id));
    }

    @Transactional
    public UserResponse create(CreateUserRequest request) {
        if (userRepository.existsByUsername(request.username())) {
            throw new ConflictException("Username already taken: " + request.username());
        }
        if (userRepository.existsByEmail(request.email())) {
            throw new ConflictException("Email already registered: " + request.email());
        }
        User user = new User();
        user.setUsername(request.username());
        user.setEmail(request.email());
        user.setPasswordHash(passwordEncoder.encode(request.password()));
        user.setRole(request.role());
        userRepository.save(user);
        log.info("Created user {} with role {}", user.getUsername(), user.getRole());
        return mapper.toResponse(user);
    }

    @Transactional
    public UserResponse update(Long id, UpdateUserRequest request) {
        User user = find(id);
        boolean weakensOwnAccount = user.getUsername().equals(CurrentUser.name())
                && (!request.active() || request.role() != user.getRole());
        if (weakensOwnAccount) {
            // an admin who removes their own access could lock everyone out
            throw new BusinessRuleException("You cannot change your own role or deactivate yourself");
        }
        user.setRole(request.role());
        user.setActive(request.active());
        userRepository.flush();   // so the response shows the new updatedAt
        log.info("Updated user {}: role {}, active {}", user.getUsername(), user.getRole(), user.isActive());
        return mapper.toResponse(user);
    }

    private User find(Long id) {
        return userRepository.findById(id).orElseThrow(() -> new NotFoundException("User not found: " + id));
    }
}
