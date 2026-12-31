package tn.esprit.learnhub.livesession;

import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;
import tn.esprit.learnhub.livesession.entity.LiveSession;
import tn.esprit.learnhub.livesession.entity.Mentorat;
import tn.esprit.learnhub.livesession.repository.LiveSessionRepository;
import tn.esprit.learnhub.livesession.repository.MentoratRepository;

import java.time.LocalDateTime;

/** Données d'exemple au premier démarrage (base vide). */
@Component
public class DataInitializer implements CommandLineRunner {

    private final LiveSessionRepository sessions;
    private final MentoratRepository mentorats;

    public DataInitializer(LiveSessionRepository sessions, MentoratRepository mentorats) {
        this.sessions = sessions;
        this.mentorats = mentorats;
    }

    @Override
    public void run(String... args) {
        if (sessions.count() == 0) {
            LocalDateTime demain = LocalDateTime.now().plusDays(1).withHour(10).withMinute(0).withSecond(0).withNano(0);
            sessions.save(new LiveSession("Introduction à Spring Boot", "Créer une API REST pas à pas",
                    "Mme Ben Ali", demain, 90, "https://meet.jit.si/esprit-spring", 30));
            sessions.save(new LiveSession("Docker pour les débutants", "Images, conteneurs et docker compose",
                    "M. Gharbi", demain.plusDays(2), 60, "https://meet.jit.si/esprit-docker", 25));
            sessions.save(new LiveSession("Préparer sa soutenance", "Conseils de présentation orale",
                    "Mme Trabelsi", demain.plusDays(5), 45, "https://meet.jit.si/esprit-soutenance", 50));
        }
        if (mentorats.count() == 0) {
            LocalDateTime rdv = LocalDateTime.now().plusDays(3).withHour(14).withMinute(0).withSecond(0).withNano(0);
            mentorats.save(new Mentorat("M. Gharbi", 1L, 1L, "Amira Ben Salah",
                    "Aide sur l'architecture microservices", rdv, 30));
        }
    }
}
