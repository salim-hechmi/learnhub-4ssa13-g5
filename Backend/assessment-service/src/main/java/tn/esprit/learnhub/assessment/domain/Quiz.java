package tn.esprit.learnhub.assessment.domain;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "quiz", indexes = @Index(name = "idx_quiz_course", columnList = "course_id"))
public class Quiz {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Identifiant du cours dans course-service : simple valeur, pas de clé étrangère entre bases. */
    @Column(name = "course_id", nullable = false)
    private Long courseId;

    @Column(nullable = false, length = 150)
    private String title;

    @Column(length = 1000)
    private String description;

    /** Pourcentage minimum pour réussir. */
    @Column(nullable = false)
    private int passScore;

    @Column(nullable = false)
    private int maxAttempts;

    /** Durée conseillée, affichée par le minuteur du front-end. */
    @Column(nullable = false)
    private int timeLimitMinutes;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private QuizStatus status = QuizStatus.DRAFT;

    /** Formateur propriétaire (claim sub du jeton Keycloak). */
    @Column(nullable = false, updatable = false)
    private String createdBy;

    @Column(nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    /** Verrou optimiste : deux modifications simultanées ne s'écrasent pas. */
    @Version
    private long version;

    @OneToMany(mappedBy = "quiz", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("id")
    private List<Question> questions = new ArrayList<>();

    protected Quiz() { }

    public Quiz(String createdBy) {
        this.createdBy = createdBy;
    }

    public void describe(Long courseId, String title, String description, int passScore, int maxAttempts, int timeLimitMinutes) {
        this.courseId = courseId;
        this.title = title;
        this.description = description;
        this.passScore = passScore;
        this.maxAttempts = maxAttempts;
        this.timeLimitMinutes = timeLimitMinutes;
    }

    public void replaceQuestions(List<Question> newQuestions) {
        questions.clear();
        newQuestions.forEach(q -> {
            q.attachTo(this);
            questions.add(q);
        });
    }

    public void changeStatus(QuizStatus newStatus) {
        this.status = newStatus;
    }

    public boolean isPublished() {
        return status == QuizStatus.PUBLISHED;
    }

    public Long getId() { return id; }
    public Long getCourseId() { return courseId; }
    public String getTitle() { return title; }
    public String getDescription() { return description; }
    public int getPassScore() { return passScore; }
    public int getMaxAttempts() { return maxAttempts; }
    public int getTimeLimitMinutes() { return timeLimitMinutes; }
    public QuizStatus getStatus() { return status; }
    public String getCreatedBy() { return createdBy; }
    public Instant getCreatedAt() { return createdAt; }
    public List<Question> getQuestions() { return questions; }
}
