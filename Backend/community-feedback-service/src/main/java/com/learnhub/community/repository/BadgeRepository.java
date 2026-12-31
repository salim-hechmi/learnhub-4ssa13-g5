package com.learnhub.community.repository;

import com.learnhub.community.model.Badge;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface BadgeRepository extends JpaRepository<Badge, String> {
    Optional<Badge> findByCode(String code);
    List<Badge> findByTriggerEvent(String triggerEvent);
}
