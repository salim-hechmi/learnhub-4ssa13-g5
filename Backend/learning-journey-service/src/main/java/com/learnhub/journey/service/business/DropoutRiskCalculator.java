package com.learnhub.journey.service.business;

/**
 * Risque d'abandon d'un cours, de 0 à 100 :
 * <ul>
 *   <li>inactivité : 4 points par jour sans accès, plafonnés à 60 ;</li>
 *   <li>démarrage raté : +25 si l'étudiant est inscrit depuis plus de 14 jours avec moins de 20 % ;</li>
 *   <li>remboursement encore possible et cours à peine commencé (20 % ou moins) : +15.</li>
 * </ul>
 */
public final class DropoutRiskCalculator {

    private DropoutRiskCalculator() {
    }

    public enum Level { FAIBLE, MOYEN, ELEVE }

    public record Risk(int score, Level level) {
    }

    public static Risk evaluate(long daysInactive, long daysEnrolled, int progressPercent, boolean refundStillPossible) {
        int score = (int) Math.min(60, Math.max(0, daysInactive) * 4);
        if (daysEnrolled > 14 && progressPercent < 20) {
            score += 25;
        }
        if (refundStillPossible && progressPercent <= 20) {
            score += 15;
        }
        Level level = score >= 60 ? Level.ELEVE : score >= 30 ? Level.MOYEN : Level.FAIBLE;
        return new Risk(score, level);
    }

    /** Minutes à travailler par jour pour finir en {@code targetDays} jours (arrondi au-dessus). */
    public static int dailyMinutes(int remainingMinutes, int targetDays) {
        return (int) Math.ceil((double) remainingMinutes / Math.max(1, targetDays));
    }
}
