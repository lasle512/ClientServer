package ru.university.clothes.config;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;
import ru.university.clothes.model.Permission;
import ru.university.clothes.model.Role;
import ru.university.clothes.model.User;
import ru.university.clothes.repository.PermissionRepository;
import ru.university.clothes.repository.RoleRepository;
import ru.university.clothes.repository.UserRepository;

@Component
@Profile("!test")
@RequiredArgsConstructor
public class DataInitializer implements ApplicationRunner {
    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final PermissionRepository permissionRepository;
    private final PasswordEncoder passwordEncoder;

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        createPermissionsIfNotExists();
        createRolesIfNotExists();
        createUsersIfNotExists();
    }

    private void createPermissionsIfNotExists() {
        if (permissionRepository.count() == 0) {
            permissionRepository.saveAll(List.of(
                    Permission.builder().permission("clothes").operation("read").build(),
                    Permission.builder().permission("clothes").operation("write").build(),
                    Permission.builder().permission("clothes").operation("delete").build()));
        }
    }

    private void createRolesIfNotExists() {
        if (roleRepository.count() == 0) {
            Permission read = permissionRepository.findByPermissionAndOperation("clothes", "read").orElseThrow();
            Permission write = permissionRepository.findByPermissionAndOperation("clothes", "write").orElseThrow();
            Permission delete = permissionRepository.findByPermissionAndOperation("clothes", "delete").orElseThrow();
            roleRepository.saveAll(List.of(
                    Role.builder().title("USER").permissions(new HashSet<>(Set.of(read))).build(),
                    Role.builder().title("MANAGER").permissions(new HashSet<>(Set.of(read, write))).build(),
                    Role.builder().title("MODERATOR").build(),
                    Role.builder().title("ADMIN").permissions(new HashSet<>(Set.of(read, write, delete))).build()));
        }
    }

    private void createUsersIfNotExists() {
        if (userRepository.count() == 0) {
            userRepository.saveAll(List.of(
                    createUser("admin", "ADMIN"),
                    createUser("user", "USER"),
                    createUser("manager", "MANAGER")));
        }
    }

    private User createUser(String username, String roleTitle) {
        Role role = roleRepository.findByTitle(roleTitle).orElseThrow();
        return User.builder()
                .username(username)
                .password(passwordEncoder.encode(username))
                .roles(Set.of(role))
                .build();
    }
}
