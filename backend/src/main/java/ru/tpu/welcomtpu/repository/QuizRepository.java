package ru.tpu.welcomtpu.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import ru.tpu.welcomtpu.model.Quiz;

public interface QuizRepository extends JpaRepository<Quiz, Long> {
}
