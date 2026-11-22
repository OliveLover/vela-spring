package com.olivelover.vela.domain.admin.repository;

import com.olivelover.vela.domain.admin.entity.Tutorial;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface TutorialRepository extends JpaRepository<Tutorial, UUID> {

    Optional<Tutorial> findByRoutePath(String routePath);
}
