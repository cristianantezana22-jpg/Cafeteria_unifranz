package com.cafeteria.cafeteria_unifranz.infrastructure.persistence;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

public interface UsuarioJpaRepository extends JpaRepository<UsuarioEntity, Integer> {

    Optional<UsuarioEntity> findByEmailIgnoreCaseAndEliminadoCuandoIsNull(String email);

    boolean existsByEmailIgnoreCase(String email);
}
