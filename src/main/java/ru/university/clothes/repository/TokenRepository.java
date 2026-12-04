package ru.university.clothes.repository;

import java.time.LocalDateTime;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import ru.university.clothes.model.Token;
import ru.university.clothes.model.TokenType;

public interface TokenRepository extends JpaRepository<Token, Long> {
    boolean existsByValueAndTypeAndDisabledFalse(String value, TokenType type);

    @Modifying
    @Query("delete from Token t where t.user.id = :userId and t.expiryDate <= :now")
    void deleteExpired(Long userId, LocalDateTime now);

    @Modifying
    @Query("update Token t set t.disabled = true where t.user.id = :userId and t.disabled = false")
    void disableActive(Long userId);
}
