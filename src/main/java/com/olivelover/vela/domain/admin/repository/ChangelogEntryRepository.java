package com.olivelover.vela.domain.admin.repository;

import com.olivelover.vela.domain.admin.entity.ChangelogEntry;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

// 목록 정렬(유형 우선순위 + 날짜)은 데이터가 적어서 서비스 레이어에서 메모리 정렬로 처리함
// (ChangelogService.list() 참고)
public interface ChangelogEntryRepository extends JpaRepository<ChangelogEntry, UUID> {
}
