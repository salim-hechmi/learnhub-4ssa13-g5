package tn.esprit.learnhub.assessment.domain;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OneToOne;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/** Une tentative. La contrainte d'unicité bloque deux envois simultanés de la même tentative. */
@Entity
@Table(name = "attempt",
        uniqueConstraints = @UniqueConstraint(name = "uk_attempt_number", columnNames = {"quiz_id", "student_id", "attempt_number"}),
        indexes = @Index(name = "idx_attempt_student", columnList = "student_id"))
public class Attempt {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "quiz_id")
    private Quiz quiz;

    @Column(name = "student_id", nullable = false, length = 64)
    private String studentId;

    @Column(nullable = false)
    private String studentName;

    @Column(name = "attempt_number", nullable = false)
    private int attemptNumber;

    /** Score en pourcentage. */
    @Column(nullable = false)
    private int score;

    @Column(nullable = false)
    private boolean passed;

    @Column(nullable = false)
    private Instant submittedAt;

    @OneToMany(mappedBy = "attempt", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("id")
    private List<AttemptAnswer> answers = new ArrayList<>();

    @OneToOne(mappedBy = "attempt", cascade = CascadeType.ALL)
    private Certificate certificate;

    protected Attempt() { }

    public Attempt(Quiz quiz, String studentId, String studentName, int attemptNumber, int score, boolean passed, Instant submittedAt) {
        this.quiz = quiz;
        this.studentId = studentId;
        this.studentName = studentName;
        this.attemptNumber = attemptNumber;
        this.score = score;
        this.passed = passed;
        this.submittedAt = submittedAt;
    }

    public void addAnswer(Question question, boolean correct) {
        answers.add(new AttemptAnswer(this, question, correct));
    }

    public void award(Certificate certificate) {
        this.certificate = certificate;
    }

    public Long getId() { return id; }
    public Quiz getQuiz() { return quiz; }
    public String getStudentId() { return studentId; }
    public String getStudentName() { return studentName; }
    public int getAttemptNumber() { return attemptNumber; }
    public int getScore() { return score; }
    public boolean isPassed() { return passed; }
    public Instant getSubmittedAt() { return submittedAt; }
    public List<AttemptAnswer> getAnswers() { return answers; }
    public Certificate getCertificate() { return certificate; }
}
