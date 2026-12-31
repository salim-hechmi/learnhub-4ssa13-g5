package tn.esprit.learnhub.assessment.domain;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

@Entity
@Table(name = "question")
public class Question {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 500)
    private String text;

    @Column(nullable = false)
    private int points;

    /** Thème de la question, utilisé pour conseiller les révisions. */
    @Column(length = 80)
    private String topic;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "quiz_id")
    private Quiz quiz;

    @OneToMany(mappedBy = "question", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("id")
    private List<Choice> choices = new ArrayList<>();

    protected Question() { }

    public Question(String text, int points, String topic, List<Choice> choices) {
        this.text = text;
        this.points = points;
        this.topic = topic;
        choices.forEach(c -> {
            c.attachTo(this);
            this.choices.add(c);
        });
    }

    void attachTo(Quiz quiz) {
        this.quiz = quiz;
    }

    public Set<Long> correctChoiceIds() {
        return choices.stream().filter(Choice::isCorrect).map(Choice::getId).collect(Collectors.toSet());
    }

    public Set<Long> choiceIds() {
        return choices.stream().map(Choice::getId).collect(Collectors.toSet());
    }

    public Long getId() { return id; }
    public String getText() { return text; }
    public int getPoints() { return points; }
    public String getTopic() { return topic; }
    public List<Choice> getChoices() { return choices; }
}
