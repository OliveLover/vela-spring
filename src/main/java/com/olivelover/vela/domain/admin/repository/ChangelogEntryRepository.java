package com.olivelover.vela.domain.admin.repository;

import com.olivelover.vela.domain.admin.entity.ChangelogEntry;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface ChangelogEntryRepository extends JpaRepository<ChangelogEntry, UUID> {

    List<ChangelogEntry> findAllByOrderByReleasedAtDesc();
}
