package ru.tpu.welcomtpu.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import ru.tpu.welcomtpu.model.AdminUser;

public interface AdminUserRepository extends JpaRepository<AdminUser, Long> {
}
