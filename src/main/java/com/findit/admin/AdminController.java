package com.findit.admin;

import com.findit.auth.UserPrincipal;
import com.findit.user.UserResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/admin")
@PreAuthorize("hasRole('ADMIN')")
@Tag(name = "Admin")
public class AdminController {

    private final AdminUserService userService;
    private final StatisticsService statisticsService;

    public AdminController(AdminUserService userService, StatisticsService statisticsService) {
        this.userService = userService;
        this.statisticsService = statisticsService;
    }

    @GetMapping("/users")
    public List<UserResponse> listUsers() {
        return userService.list();
    }

    @GetMapping("/users/{id}")
    public UserResponse getUser(@PathVariable Long id) {
        return userService.get(id);
    }

    @PutMapping("/users/{id}/roles")
    public UserResponse updateRoles(@PathVariable Long id, @Valid @RequestBody UpdateRolesRequest request,
                                    @AuthenticationPrincipal UserPrincipal principal) {
        return userService.updateRoles(id, request.roles(), principal.getUser());
    }

    @PutMapping("/users/{id}/enabled")
    public UserResponse setEnabled(@PathVariable Long id, @Valid @RequestBody UpdateEnabledRequest request,
                                   @AuthenticationPrincipal UserPrincipal principal) {
        return userService.setEnabled(id, request.enabled(), principal.getUser());
    }

    @DeleteMapping("/users/{id}")
    public ResponseEntity<Void> deleteUser(@PathVariable Long id, @AuthenticationPrincipal UserPrincipal principal) {
        userService.delete(id, principal.getUser());
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/stats")
    public StatsResponse stats() {
        return statisticsService.getStats();
    }
}
