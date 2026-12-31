package tn.esprit.learnhub.assessment.config;

import java.util.List;
import java.util.stream.Stream;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import tn.esprit.learnhub.assessment.domain.Choice;
import tn.esprit.learnhub.assessment.domain.Question;
import tn.esprit.learnhub.assessment.domain.Quiz;
import tn.esprit.learnhub.assessment.domain.QuizStatus;
import tn.esprit.learnhub.assessment.repository.QuizRepository;

/** Trois quiz pour la démonstration, créés uniquement si la base est vide. */
@Component
@ConditionalOnProperty(name = "learnhub.demo-data", havingValue = "true")
public class DemoData implements CommandLineRunner {

    private final QuizRepository quizzes;
    private final String owner;

    public DemoData(QuizRepository quizzes, @Value("${learnhub.demo-instructor-id}") String owner) {
        this.quizzes = quizzes;
        this.owner = owner;
    }

    @Override
    @Transactional
    public void run(String... args) {
        if (quizzes.count() > 0) {
            return;
        }
        quizzes.save(quiz(99L, "Quiz réservé aux inscrits du cours 99", "Sert à montrer le refus 403 : aucun étudiant n'est inscrit.",
                QuizStatus.PUBLISHED, List.of(question("Quel service gère les inscriptions ?", 1, "DDD", "+Journey", "Marketplace"))));
        quizzes.save(quiz(1L, "Brouillon : Docker Compose", "Visible par le formateur uniquement.",
                QuizStatus.DRAFT, List.of(question("Que fait depends_on ?", 1, "Docker", "+Il fixe l'ordre de démarrage", "Il ouvre un port"))));
        quizzes.save(quiz(1L, "Quiz final : architecture microservices", "Cinq questions. Certificat à partir de 80 %.",
                QuizStatus.PUBLISHED, List.of(
                question("À quoi sert Eureka ?", 2, "Service discovery", "À stocker les données", "+À enregistrer et retrouver les services par leur nom", "À signer les jetons JWT"),
                question("Comment notifier un autre service sans attendre sa réponse ?", 2, "RabbitMQ", "Avec un appel OpenFeign", "Avec une jointure SQL entre bases", "+Avec un événement publié sur RabbitMQ"),
                question("Quels sont les états d'un Circuit Breaker ? (plusieurs réponses)", 2, "Résilience", "+Fermé", "+Ouvert", "+Semi-ouvert", "Supprimé"),
                question("Quel code HTTP renvoyer si le jeton est absent ?", 2, "Sécurité", "+401", "403", "404"),
                question("Pourquoi une base par service ?", 2, "Données", "+Pour que chaque service évolue seul", "Pour faire des jointures plus facilement"))));
    }

    private Quiz quiz(Long courseId, String title, String description, QuizStatus status, List<Question> questions) {
        Quiz quiz = new Quiz(owner);
        quiz.describe(courseId, title, description, 80, 3, 10);
        quiz.replaceQuestions(questions);
        quiz.changeStatus(status);
        return quiz;
    }

    /** Un choix qui commence par + est une bonne réponse. */
    private static Question question(String text, int points, String topic, String... choices) {
        return new Question(text, points, topic, Stream.of(choices)
                .map(c -> c.startsWith("+") ? new Choice(c.substring(1), true) : new Choice(c, false)).toList());
    }
}
