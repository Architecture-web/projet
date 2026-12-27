package com.skillquest.auth.controller;

import com.skillquest.auth.dto.AdminUserPage;
import com.skillquest.auth.dto.AdminUserResponse;
import com.skillquest.auth.dto.BlockUserRequest;
import com.skillquest.auth.model.AccountStatus;
import com.skillquest.auth.model.AuthProvider;
import com.skillquest.auth.service.UserAdminService;
import jakarta.validation.Valid;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/** Comptes des utilisateurs, réservé à ROLE_ADMIN (voir SecurityConfig). */
@RestController
@RequestMapping("/api/auth/admin/users")
public class UserAdminController {

    private final UserAdminService userAdminService;

    public UserAdminController(UserAdminService userAdminService) {
        this.userAdminService = userAdminService;
    }

    @GetMapping
    public AdminUserPage search(@RequestParam(required = false) String search,
                                @RequestParam(required = false) AuthProvider provider,
                                @RequestParam(required = false) AccountStatus status,
                                @RequestParam(defaultValue = "0") int page,
                                @RequestParam(defaultValue = "20") int size) {
        return userAdminService.search(search, provider, status, page, size);
    }

    @PostMapping("/{id}/block")
    public AdminUserResponse block(@PathVariable UUID id, @Valid @RequestBody(required = false) BlockUserRequest request,
                                   Authentication admin) {
        return userAdminService.block(id, request == null ? null : request.reason(), admin.getName());
    }

    @PostMapping("/{id}/unblock")
    public AdminUserResponse unblock(@PathVariable UUID id, Authentication admin) {
        return userAdminService.unblock(id, admin.getName());
    }
}
