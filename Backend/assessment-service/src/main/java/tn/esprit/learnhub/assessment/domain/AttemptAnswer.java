package tn.esprit.learnhub.assessment.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/** Résultat d'une question dans une tentative : sert à la correction et aux statistiques. */
@Entity
@Table(name = "attempt_answer")
public class AttemptAnswer {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "attempt_id")
    private Attempt attempt;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "question_id")
    private Question question;

    @Column(nullable = false)
    private boolean correct;

    protected AttemptAnswer() { }

    AttemptAnswer(Attempt attempt, Question question, boolean correct) {
        this.attempt = attempt;
        this.question = question;
        this.correct = correct;
    }

    public Question getQuestion() { return question; }
    public boolean isCorrect() { return correct; }
}
