package com.learnhub.community.controller;

import com.learnhub.community.model.Badge;
import com.learnhub.community.repository.BadgeRepository;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/badges")
@Tag(name = "Badges", description = "Catalogue des badges LearnHub (modification réservée au rôle ADMIN)")
public class BadgeController extends BaseCrudController<Badge> {

    private final BadgeRepository repository;

    public BadgeController(BadgeRepository repository) { this.repository = repository; }

    @Override protected JpaRepository<Badge, String> repo() { return repository; }
    @Override protected void setId(Badge e, String id) { e.setId(id); }
    @Override protected String label() { return "Badge"; }

    @Override
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Créer un badge (rôle ADMIN requis)")
    public Badge create(@Valid @RequestBody Badge body) {
        return super.create(body);
    }

    @Override
    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Modifier un badge (rôle ADMIN requis)")
    public Badge update(@PathVariable("id") String id, @Valid @RequestBody Badge body) {
        return super.update(id, body);
    }
}
