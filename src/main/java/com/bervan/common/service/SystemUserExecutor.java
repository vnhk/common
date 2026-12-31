package com.bervan.common.service;

import com.bervan.common.user.User;
import com.bervan.common.user.UserRepository;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.concurrent.DelegatingSecurityContextRunnable;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

/** Synchronous scheduled work only. Business records must retain their own owners. */
@Component
public class SystemUserExecutor {
    private final UserRepository users;

    public SystemUserExecutor(UserRepository users) {
        this.users = users;
    }

    public void run(Runnable task) {
        User system = users.findByUsername("COMMON_USER")
                .filter(user -> "COMMON_USER".equals(user.getUsername()) && user.isLockedAccount()
                        && !Boolean.TRUE.equals(user.isDeleted()) && "ROLE_USER".equals(user.getRole()))
                .orElseThrow(() -> new IllegalStateException("Scheduled work requires the locked COMMON_USER account with ROLE_USER"));
        var context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(system, null, system.getAuthorities()));
        new DelegatingSecurityContextRunnable(task, context).run();
    }
}
