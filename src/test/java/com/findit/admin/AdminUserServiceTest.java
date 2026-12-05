package com.findit.admin;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.findit.TestData;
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
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class AdminUserServiceTest {

    @Mock
    private UserRepository userRepository;
    @Mock
    private RoleRepository roleRepository;
    @Mock
    private ItemRepository itemRepository;
    @Mock
    private ClaimRepository claimRepository;
    @Mock
    private NotificationRepository notificationRepository;

    @InjectMocks
    private AdminUserService service;

    private final User admin = TestData.user(1L, "Admin", RoleName.ROLE_ADMIN);
    private final User student = TestData.user(2L, "Student", RoleName.ROLE_STUDENT);

    @Test
    void updateRoles_replacesUserRoles() {
        when(userRepository.findById(2L)).thenReturn(Optional.of(student));
        when(roleRepository.findByName(RoleName.ROLE_SECURITY_STAFF))
                .thenReturn(Optional.of(new Role(RoleName.ROLE_SECURITY_STAFF)));
        when(userRepository.save(student)).thenReturn(student);

        UserResponse response = service.updateRoles(2L, Set.of(RoleName.ROLE_SECURITY_STAFF), admin);

        assertEquals(1, response.roles().size());
        assertTrue(response.roles().contains("ROLE_SECURITY_STAFF"));
    }

    @Test
    void updateRoles_removingOwnAdminRole_throwsConflict() {
        when(userRepository.findById(1L)).thenReturn(Optional.of(admin));

        assertThrows(ConflictException.class,
                () -> service.updateRoles(1L, Set.of(RoleName.ROLE_STUDENT), admin));

        verify(userRepository, never()).save(any(User.class));
    }

    @Test
    void setEnabled_disablesAnotherUser() {
        when(userRepository.findById(2L)).thenReturn(Optional.of(student));
        when(userRepository.save(student)).thenReturn(student);

        UserResponse response = service.setEnabled(2L, false, admin);

        assertFalse(response.enabled());
    }

    @Test
    void setEnabled_disablingSelf_throwsConflict() {
        when(userRepository.findById(1L)).thenReturn(Optional.of(admin));

        assertThrows(ConflictException.class, () -> service.setEnabled(1L, false, admin));
    }

    @Test
    void delete_userWithItems_throwsConflict() {
        when(userRepository.findById(2L)).thenReturn(Optional.of(student));
        when(itemRepository.existsByOwnerId(2L)).thenReturn(true);

        assertThrows(ConflictException.class, () -> service.delete(2L, admin));

        verify(userRepository, never()).delete(any(User.class));
    }

    @Test
    void delete_userWithoutData_removesNotificationsThenUser() {
        when(userRepository.findById(2L)).thenReturn(Optional.of(student));

        service.delete(2L, admin);

        InOrder order = inOrder(notificationRepository, userRepository);
        order.verify(notificationRepository).deleteByRecipientId(2L);
        order.verify(userRepository).delete(student);
    }

    @Test
    void get_unknownUser_throwsNotFound() {
        when(userRepository.findById(404L)).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class, () -> service.get(404L));
    }
}
