package com.learnhub.community.controller;

import com.learnhub.community.exception.NotFoundException;
import com.learnhub.community.messaging.CommunityEventProducer;
import com.learnhub.community.model.DiscussionThread;
import com.learnhub.community.repository.DiscussionThreadRepository;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/threads")
@Tag(name = "Fils de discussion", description = "Forum par cours avec notifications asynchrones RabbitMQ")
public class DiscussionThreadController extends BaseCrudController<DiscussionThread> {

    private final DiscussionThreadRepository repository;
    private final CommunityEventProducer eventProducer;

    public DiscussionThreadController(DiscussionThreadRepository repository,
                                      CommunityEventProducer eventProducer) {
        this.repository = repository;
        this.eventProducer = eventProducer;
    }

    @Override protected JpaRepository<DiscussionThread, String> repo() { return repository; }
    @Override protected void setId(DiscussionThread e, String id) { e.setId(id); }
    @Override protected String label() { return "Fil de discussion"; }

    @Override
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Créer un fil de discussion (publie dans RabbitMQ)")
    public DiscussionThread create(@Valid @RequestBody DiscussionThread body) {
        setId(body, null);
        DiscussionThread saved = repository.save(body);
        eventProducer.envoyerNotification("Nouveau fil de discussion : " + saved.getTitle()
                + " (cours " + saved.getCourseId() + ")");
        return saved;
    }

    @GetMapping("/course/{courseId}")
    @Operation(summary = "Lister les fils d'un cours")
    public List<DiscussionThread> byCourse(@PathVariable("courseId") String courseId) {
        return repository.findByCourseId(courseId);
    }

    /** POST /api/threads/{id}/replies : ajoute une réponse imbriquée. */
    @PostMapping("/{id}/replies")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Ajouter une réponse à un fil (publie dans RabbitMQ)")
    public DiscussionThread reply(@PathVariable("id") String id, @RequestBody DiscussionThread.Reply reply) {
        DiscussionThread t = repository.findById(id).orElseThrow(() -> new NotFoundException("Fil introuvable : " + id));
        t.getReplies().add(reply);
        DiscussionThread saved = repository.save(t);
        eventProducer.envoyerNotification("Nouvelle réponse de " + reply.getAuthorName()
                + " dans le fil : " + saved.getTitle());
        return saved;
    }
}
