package ru.university.clothes.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.MockedStatic;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import ru.university.clothes.dto.UserDto;
import ru.university.clothes.exception.ResourceNotFoundException;
import ru.university.clothes.mapper.UserMapper;
import ru.university.clothes.model.Role;
import ru.university.clothes.model.User;
import ru.university.clothes.repository.RoleRepository;
import ru.university.clothes.repository.UserRepository;

/** UserMapper замокан статически: тесты проверяют только логику сервиса, а не маппинг. */
@ExtendWith(MockitoExtension.class)
class UserServiceTest {
    @Mock
    private UserRepository userRepository;

    @Mock
    private RoleRepository roleRepository;

    @Mock
    private PasswordEncoder passwordEncoder;

    @InjectMocks
    private UserService service;

    private MockedStatic<UserMapper> mapper;

    @BeforeEach
    void mockMapper() {
        mapper = mockStatic(UserMapper.class);
    }

    @AfterEach
    void closeMapper() {
        mapper.close();
    }

    private static UserDto dto(String username, String password, Set<String> roles) {
        return new UserDto(null, username, password, roles, null);
    }

    private static Role role() {
        return mock(Role.class);
    }

    // ---- getUsers ----

    @Test
    void getUsersMapsEveryUser() {
        User first = mock(User.class);
        User second = mock(User.class);
        UserDto firstDto = dto("john", null, Set.of("ADMIN"));
        UserDto secondDto = dto("jane", null, Set.of());
        when(userRepository.findAll()).thenReturn(List.of(first, second));
        mapper.when(() -> UserMapper.userToUserDto(first)).thenReturn(firstDto);
        mapper.when(() -> UserMapper.userToUserDto(second)).thenReturn(secondDto);

        assertThat(service.getUsers()).containsExactly(firstDto, secondDto);
    }

    // ---- create ----

    @Test
    void createResolvesRolesEncodesPasswordAndSavesUser() {
        UserDto request = dto("john", "raw", Set.of("ADMIN", "MANAGER"));
        UserDto response = dto("john", null, Set.of("ADMIN", "MANAGER"));
        User user = mock(User.class);
        Role admin = role();
        Role manager = role();
        mapper.when(() -> UserMapper.userDtoToUser(request)).thenReturn(user);
        when(roleRepository.findByTitle("ADMIN")).thenReturn(Optional.of(admin));
        when(roleRepository.findByTitle("MANAGER")).thenReturn(Optional.of(manager));
        when(passwordEncoder.encode("raw")).thenReturn("hash");
        when(userRepository.save(user)).thenReturn(user);
        mapper.when(() -> UserMapper.userToUserDto(user)).thenReturn(response);

        UserDto created = service.create(request);

        assertThat(created).isSameAs(response);
        verify(user).setRoles(Set.of(admin, manager));
        verify(user).setPassword("hash");
        verify(userRepository).save(user);
    }

    @Test
    void createWithoutRolesAssignsEmptyRoleSet() {
        UserDto request = dto("john", "raw", null);
        User user = mock(User.class);
        mapper.when(() -> UserMapper.userDtoToUser(request)).thenReturn(user);
        when(passwordEncoder.encode("raw")).thenReturn("hash");
        when(userRepository.save(user)).thenReturn(user);

        service.create(request);

        verify(user).setRoles(Set.of());
        verifyNoInteractions(roleRepository);
    }

    @Test
    void createFailsForUnknownRoleAndSavesNothing() {
        UserDto request = dto("john", "raw", Set.of("GHOST"));
        mapper.when(() -> UserMapper.userDtoToUser(request)).thenReturn(mock(User.class));
        when(roleRepository.findByTitle("GHOST")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.create(request))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining("Role not found: GHOST");

        verify(userRepository, never()).save(any(User.class));
        verifyNoInteractions(passwordEncoder);
    }

    // ---- getUser ----

    @Test
    void getUserByIdReturnsMappedUser() {
        User user = mock(User.class);
        UserDto response = dto("john", null, Set.of());
        when(userRepository.findById(1L)).thenReturn(Optional.of(user));
        mapper.when(() -> UserMapper.userToUserDto(user)).thenReturn(response);

        assertThat(service.getUser(1L)).isSameAs(response);
    }

    @Test
    void getUserByIdFailsForUnknownUser() {
        when(userRepository.findById(1L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.getUser(1L))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining("User not found");
    }

    @Test
    void getUserByUsernameReturnsMappedUser() {
        User user = mock(User.class);
        UserDto response = dto("john", null, Set.of());
        when(userRepository.findByUsername("john")).thenReturn(Optional.of(user));
        mapper.when(() -> UserMapper.userToUserDto(user)).thenReturn(response);

        assertThat(service.getUser("john")).isSameAs(response);
    }

    @Test
    void getUserByUsernameFailsForUnknownUser() {
        when(userRepository.findByUsername("ghost")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.getUser("ghost"))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining("User not found");
    }

    // ---- updateUser ----

    @Test
    void updateUserReplacesUsernamePasswordAndRoles() {
        User user = mock(User.class);
        Role manager = role();
        UserDto request = dto("new-name", "raw", Set.of("MANAGER"));
        UserDto response = dto("new-name", null, Set.of("MANAGER"));
        when(userRepository.findById(1L)).thenReturn(Optional.of(user));
        when(roleRepository.findByTitle("MANAGER")).thenReturn(Optional.of(manager));
        when(passwordEncoder.encode("raw")).thenReturn("hash");
        when(userRepository.save(user)).thenReturn(user);
        mapper.when(() -> UserMapper.userToUserDto(user)).thenReturn(response);

        UserDto updated = service.updateUser(1L, request);

        assertThat(updated).isSameAs(response);
        verify(user).setUsername("new-name");
        verify(user).setPassword("hash");
        verify(user).setRoles(Set.of(manager));
    }

    @Test
    void updateUserFailsForUnknownUser() {
        when(userRepository.findById(1L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.updateUser(1L, dto("x", "raw", Set.of("ADMIN"))))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining("User not found");

        verifyNoInteractions(roleRepository, passwordEncoder);
    }

    @Test
    void updateUserFailsForUnknownRoleWithoutChangingUser() {
        User user = mock(User.class);
        when(userRepository.findById(1L)).thenReturn(Optional.of(user));
        when(roleRepository.findByTitle("GHOST")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.updateUser(1L, dto("x", "raw", Set.of("GHOST"))))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining("Role not found: GHOST");

        verify(user, never()).setUsername(any());
        verify(userRepository, never()).save(any(User.class));
    }

    // ---- deleteUser ----

    @Test
    void deleteUserRemovesUserAndReportsIt() {
        User user = mock(User.class);
        when(userRepository.findById(5L)).thenReturn(Optional.of(user));

        String message = service.deleteUser(5L);

        assertThat(message).isEqualTo("User with 5 deleted successfully");
        verify(userRepository).delete(user);
    }

    @Test
    void deleteUserFailsForUnknownUser() {
        when(userRepository.findById(5L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.deleteUser(5L))
                .isInstanceOf(RuntimeException.class)
                .hasMessage("User not found");

        verify(userRepository, never()).delete(any(User.class));
    }
}
