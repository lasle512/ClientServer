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
        List<String[]> defaults = List.of(
                new String[]{"clothes", "read"},
                new String[]{"clothes", "write"},
                new String[]{"clothes", "delete"}
                // новый permission добавлять сюда, например:
                // new String[]{"users", "read"}
        );
        for (String[] p : defaults) {
            if (permissionRepository.findByPermissionAndOperation(p[0], p[1]).isEmpty()) {
                permissionRepository.save(Permission.builder()
                        .permission(p[0])
                        .operation(p[1])
                        .build());
            }
        }
    }

    private void createRolesIfNotExists() {
        Permission read = permissionRepository.findByPermissionAndOperation("clothes", "read").orElseThrow();
        Permission write = permissionRepository.findByPermissionAndOperation("clothes", "write").orElseThrow();
        Permission delete = permissionRepository.findByPermissionAndOperation("clothes", "delete").orElseThrow();

        ensureRole("USER", Set.of(read));
        ensureRole("MANAGER", Set.of(read, write));
        ensureRole("MODERATOR", Set.of());
        ensureRole("ADMIN", Set.of(read, write, delete));
    }

    private void ensureRole(String title, Set<Permission> permissions) {
        Role role = roleRepository.findByTitle(title)
                .orElseGet(() -> Role.builder().title(title).build());
        role.getPermissions().addAll(permissions);
        roleRepository.save(role);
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