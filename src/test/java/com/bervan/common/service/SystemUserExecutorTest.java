package com.bervan.common.service;

import com.bervan.common.user.User;
import com.bervan.common.user.UserRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.aop.framework.ProxyFactory;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.authorization.method.AuthorizationManagerBeforeMethodInterceptor;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class SystemUserExecutorTest {
    private final UserRepository users = mock(UserRepository.class);
    private final SystemUserExecutor executor = new SystemUserExecutor(users);

    static class ProtectedWrite {
        @PreAuthorize("hasRole('USER')")
        public void save() {
            assertEquals("COMMON_USER", AuthService.getLoggedUser().orElseThrow().getUsername());
        }
    }

    private User account() {
        var user = new User();
        user.setUsername("COMMON_USER");
        user.setRole("ROLE_USER");
        user.setLockedAccount(true);
        when(users.findByUsername("COMMON_USER")).thenReturn(Optional.of(user));
        return user;
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void methodSecurityAllowsOnlyTheScopedCall() {
        account();
        var factory = new ProxyFactory(new ProtectedWrite());
        factory.addAdvisor(AuthorizationManagerBeforeMethodInterceptor.preAuthorize());
        var write = (ProtectedWrite) factory.getProxy();
        assertThrows(AuthenticationCredentialsNotFoundException.class, write::save);
        executor.run(write::save);
        assertThrows(AuthenticationCredentialsNotFoundException.class, write::save);
    }

    @Test
    void nestedFailureRestoresCallerWithoutChangingItsContext() {
        User system = account();
        var original = SecurityContextHolder.getContext();
        var caller = new UsernamePasswordAuthenticationToken("caller", null);
        original.setAuthentication(caller);
        assertThrows(IllegalStateException.class, () -> executor.run(() -> {
            assertSame(caller, original.getAuthentication());
            executor.run(() -> assertSame(system, AuthService.getLoggedUser().orElseThrow()));
            assertSame(system, AuthService.getLoggedUser().orElseThrow());
            throw new IllegalStateException("job failed");
        }));
        assertSame(original, SecurityContextHolder.getContext());
        assertSame(caller, original.getAuthentication());
    }

    @Test
    void refusesMissingUnlockedDeletedOrWrongRoleWithoutFallback() {
        Runnable task = mock(Runnable.class);
        assertThrows(IllegalStateException.class, () -> executor.run(task));
        User system = account();
        system.setLockedAccount(false);
        assertThrows(IllegalStateException.class, () -> executor.run(task));
        system.setLockedAccount(true);
        system.setDeleted(true);
        assertThrows(IllegalStateException.class, () -> executor.run(task));
        system.setDeleted(false);
        system.setRole("ROLE_GUEST");
        assertThrows(IllegalStateException.class, () -> executor.run(task));
        verifyNoInteractions(task);
        verify(users, never()).findAll();
    }
}
