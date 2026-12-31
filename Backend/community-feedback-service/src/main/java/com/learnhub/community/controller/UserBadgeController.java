package com.learnhub.community.controller;

import com.learnhub.community.exception.NotFoundException;
import com.learnhub.community.messaging.CommunityEventProducer;
import com.learnhub.community.model.Badge;
import com.learnhub.community.model.UserBadge;
import com.learnhub.community.repository.BadgeRepository;
import com.learnhub.community.repository.UserBadgeRepository;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/** Table d'association utilisateur <-> badge (attribution manuelle ADMIN ou automatique RabbitMQ). */
@RestController
@RequestMapping("/api/user-badges")
@Tag(name = "Badges utilisateurs", description = "Attribution de badges (manuelle par ADMIN ou automatique via RabbitMQ)")
public class UserBadgeController extends BaseCrudController<UserBadge> {

    private final UserBadgeRepository repository;
    private final BadgeRepository badgeRepository;
    private final CommunityEventProducer eventProducer;

    public UserBadgeController(UserBadgeRepository repository,
                               BadgeRepository badgeRepository,
                               CommunityEventProducer eventProducer) {
        this.repository = repository;
        this.badgeRepository = badgeRepository;
        this.eventProducer = eventProducer;
    }

    @Override protected JpaRepository<UserBadge, String> repo() { return repository; }
    @Override protected void setId(UserBadge e, String id) { e.setId(id); }
    @Override protected String label() { return "Attribution de badge"; }

    @Override
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Attribuer manuellement un badge à un utilisateur (rôle ADMIN requis, publie dans RabbitMQ)")
    public UserBadge create(@Valid @RequestBody UserBadge body) {
        Badge badge = badgeRepository.findById(body.getBadgeId())
                .orElseThrow(() -> new NotFoundException("Badge introuvable : " + body.getBadgeId()));
        setId(body, null);
        if (body.getSource() == null || body.getSource().isBlank()) {
            body.setSource("MANUAL");
        }
        UserBadge saved = repository.save(body);
        eventProducer.envoyerNotification("Badge " + badge.getName() + " (" + badge.getCode()
                + ") attribué (" + saved.getSource() + ") à l'utilisateur : " + saved.getUserId());
        return saved;
    }

    @Override
    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Modifier une attribution de badge (rôle ADMIN requis)")
    public UserBadge update(@PathVariable("id") String id, @Valid @RequestBody UserBadge body) {
        if (!badgeRepository.existsById(body.getBadgeId())) {
            throw new NotFoundException("Badge introuvable : " + body.getBadgeId());
        }
        return super.update(id, body);
    }

    @GetMapping("/user/{userId}")
    @Operation(summary = "Lister les badges d'un utilisateur")
    public List<UserBadge> byUser(@PathVariable("userId") String userId) { return repository.findByUserId(userId); }
}
