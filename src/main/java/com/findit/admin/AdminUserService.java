package com.findit.admin;

import com.findit.claim.ClaimRepository;
import com.findit.common.ConflictException;
import com.findit.common.ResourceNotFoundException;
import com.findit.item.ItemRepository;
import com.findit.notification.NotificationRepository;
import com.findit.user.Role;
import com.findit.user.RoleName;
import com.findit.user.RoleRepository;
import com.findit.user.User;
import com.findit.user.UserRepository;
import com.findit.user.UserResponse;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Admin operations on users: list, view, change roles, enable or disable, delete. */
@Service
@Transactional
public class AdminUserService {

    private static final Logger log = LoggerFactory.getLogger(AdminUserService.class);

    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final ItemRepository itemRepository;
    private final ClaimRepository claimRepository;
    private final NotificationRepository notificationRepository;

    public AdminUserService(UserRepository userRepository, RoleRepository roleRepository,
                            ItemRepository itemRepository, ClaimRepository claimRepository,
                            NotificationRepository notificationRepository) {
        this.userRepository = userRepository;
        this.roleRepository = roleRepository;
        this.itemRepository = itemRepository;
        this.claimRepository = claimRepository;
        this.notificationRepository = notificationRepository;
    }

    @Transactional(readOnly = true)
    public List<UserResponse> list() {
        return userRepository.findAll().stream().map(UserResponse::from).toList();
    }

    @Transactional(readOnly = true)
    public UserResponse get(Long id) {
        return UserResponse.from(find(id));
    }

    public UserResponse updateRoles(Long id, Set<RoleName> roleNames, User actor) {
        User user = find(id);
        if (user.getId().equals(actor.getId()) && !roleNames.contains(RoleName.ROLE_ADMIN)) {
            throw new ConflictException("You cannot remove your own admin role");
        }
        Set<Role> roles = new HashSet<>();
        for (RoleName name : roleNames) {
            roles.add(roleRepository.findByName(name)
                    .orElseThrow(() -> new ResourceNotFoundException("Role not found: " + name)));
        }
        user.setRoles(roles);
        log.info("Admin {} set roles of user {} to {}", actor.getId(), id, roleNames);
        return UserResponse.from(userRepository.save(user));
    }

    public UserResponse setEnabled(Long id, boolean enabled, User actor) {
        User user = find(id);
        if (user.getId().equals(actor.getId()) && !enabled) {
            throw new ConflictException("You cannot disable your own account");
        }
        user.setEnabled(enabled);
        log.info("Admin {} set enabled={} for user {}", actor.getId(), enabled, id);
        return UserResponse.from(userRepository.save(user));
    }

    public void delete(Long id, User actor) {
        User user = find(id);
        if (user.getId().equals(actor.getId())) {
            throw new ConflictException("You cannot delete your own account");
        }
        if (itemRepository.existsByOwnerId(id) || claimRepository.existsByClaimantId(id)) {
            throw new ConflictException("User still owns items or claims; disable the account instead");
        }
        notificationRepository.deleteByRecipientId(id);
        userRepository.delete(user);
        log.info("Admin {} deleted user {}", actor.getId(), id);
    }

    private User find(Long id) {
        return userRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("User not found: " + id));
    }
}
