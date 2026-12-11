package ru.university.clothes.service;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import ru.university.clothes.dto.UserDto;
import ru.university.clothes.exception.ResourceNotFoundException;
import ru.university.clothes.mapper.UserMapper;
import ru.university.clothes.model.Role;
import ru.university.clothes.model.User;
import ru.university.clothes.repository.RoleRepository;
import ru.university.clothes.repository.UserRepository;

@Service
@RequiredArgsConstructor
@Slf4j
public class UserService {
    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final PasswordEncoder passwordEncoder;

    public List<UserDto> getUsers() {
        log.debug("Fetching all users");
        return userRepository.findAll().stream()
                .map(UserMapper::userToUserDto).toList();
    }

    public UserDto create(UserDto userDto) {
        log.info("Creating user: username={}, roles={}", userDto.username(), userDto.role());
        User user = UserMapper.userDtoToUser(userDto);

        // Находим все роли, перечисленные в UserDto
        Set<Role> roles = new HashSet<>();
        if (userDto.role() != null) {
            for (String roleTitle : userDto.role()) {
                Role role = roleRepository.findByTitle(roleTitle).orElseThrow(
                        () -> {
                            log.warn("Role not found: {}", roleTitle);
                            return new ResourceNotFoundException("Role not found: " + roleTitle);
                        });
                roles.add(role);
            }
        }

        user.setRoles(roles);
        user.setPassword(passwordEncoder.encode(userDto.password()));

        User saved = userRepository.save(user);
        log.info("User created: id={}, username={}", saved.getId(), saved.getUsername());
        return UserMapper.userToUserDto(saved);
    }

    public UserDto getUser(Long userId) {
        log.debug("Fetching user: id={}", userId);
        User user = userRepository.findById(userId).orElseThrow(
                () -> {
                    log.warn("User not found: id={}", userId);
                    return new ResourceNotFoundException("User not found");
                });
        return UserMapper.userToUserDto(user);
    }

    public UserDto getUser(String username) {
        log.debug("Fetching user: username={}", username);
        User user = userRepository.findByUsername(username).orElseThrow(
                () -> {
                    log.warn("User not found: username={}", username);
                    return new ResourceNotFoundException("User not found");
                });
        return UserMapper.userToUserDto(user);
    }

    public UserDto updateUser(Long userId, UserDto userDto) {
        log.info("Updating user: id={}, newUsername={}, roles={}", userId, userDto.username(), userDto.role());
        User user = userRepository.findById(userId).orElseThrow(
                () -> {
                    log.warn("User not found: id={}", userId);
                    return new ResourceNotFoundException("User not found");
                });

        // Находим обновленный список ролей
        Set<Role> roles = new HashSet<>();
        if (userDto.role() != null) {
            for (String roleTitle : userDto.role()) {
                Role role = roleRepository.findByTitle(roleTitle).orElseThrow(
                        () -> {
                            log.warn("Role not found: {}", roleTitle);
                            return new ResourceNotFoundException("Role not found: " + roleTitle);
                        });
                roles.add(role);
            }
        }

        user.setUsername(userDto.username());
        user.setPassword(passwordEncoder.encode(userDto.password()));
        user.setRoles(roles);

        User saved = userRepository.save(user);
        log.info("User updated: id={}, username={}", saved.getId(), saved.getUsername());
        return UserMapper.userToUserDto(saved);
    }

    public String deleteUser(Long userId) {
        // get user from db
        log.info("Deleting user: id={}", userId);
        User user = userRepository.findById(userId).orElseThrow(
                () -> {
                    log.warn("User not found: id={}", userId);
                    return new RuntimeException("User not found");
                });

        userRepository.delete(user);
        log.info("User deleted: id={}, username={}", userId, user.getUsername());

        return String.format("User with %d deleted successfully", userId);
    }

}