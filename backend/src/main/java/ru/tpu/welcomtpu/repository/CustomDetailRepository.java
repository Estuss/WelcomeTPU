package ru.tpu.welcomtpu.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import ru.tpu.welcomtpu.model.CustomDetail;

import java.util.UUID;

public interface CustomDetailRepository extends JpaRepository<CustomDetail, UUID> {
}
