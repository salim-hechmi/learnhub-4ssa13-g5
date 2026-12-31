"""Logique métier : croise course-service et learning-journey-service."""
import logging

from app import discovery, repository
from app.errors import ApiError
from app.planner import build_schedule, remaining_lessons
from app.recommender import recommend

log = logging.getLogger("coach")


def _enrollments(student_id: int, token: str) -> list[dict]:
    return discovery.get("learning-journey-service", "/api/enrollments/me", token, headers={"X-Student-Id": str(student_id)})


def _schedule(enrollment_id: int, course_id: int, hours: float, days: int, token: str) -> dict:
    progress = discovery.get("learning-journey-service", f"/api/enrollments/{enrollment_id}/progress", token)
    curriculum = discovery.get("course-service", f"/api/courses/{course_id}/curriculum", token)
    lessons = remaining_lessons(curriculum, set(progress.get("completedLessonIds") or []))
    if not lessons:
        raise ApiError(409, "Aucune leçon restante : le cours est terminé ou n'a pas encore de programme")
    sessions = build_schedule(lessons, hours, days)
    return {"courseTitle": curriculum["courseTitle"], "progressPercent": progress["progressPercent"],
            "hoursPerWeek": hours, "daysPerWeek": days, "remainingMinutes": sum(l["minutes"] for l in lessons),
            "weeks": sessions[-1]["week"], "sessions": sessions}


def create_plan(student_id: int, course_id: int, hours: float, days: int, token: str) -> dict:
    """SYNCHRONE n°1 : inscription et progression (learning-journey) + programme (course) -> planning."""
    enrollments = _enrollments(student_id, token)
    enrollment = next((e for e in enrollments if e["courseId"] == course_id), None)
    if enrollment is None:
        raise ApiError(409, "L'étudiant n'est pas inscrit à ce cours")
    if enrollment.get("suspensionReason"):
        raise ApiError(409, "Accès suspendu : la commande de ce cours a été remboursée")
    schedule = _schedule(enrollment["id"], course_id, hours, days, token)
    return repository.save_plan({"studentId": student_id, "courseId": course_id, "enrollmentId": enrollment["id"], **schedule})


def update_plan(plan: dict, hours: float, days: int, token: str) -> dict:
    """Recalcule le planning avec la nouvelle disponibilité et la progression du moment."""
    if plan["status"] != "ACTIVE":
        raise ApiError(409, f"Ce plan n'est plus actif ({plan['status']})")
    return repository.update_plan(plan["id"], _schedule(plan["enrollmentId"], plan["courseId"], hours, days, token))


def recommendations(student_id: int, token: str) -> dict:
    """SYNCHRONE n°2 : cours suivis (learning-journey) + catalogue (course) -> cours conseillés."""
    followed = {e["courseId"] for e in _enrollments(student_id, token)}
    return repository.save_recommendations(student_id, "ON_DEMAND", recommend(_catalog(token), followed))


def on_enrollment_completed(event: dict, token: str | None) -> None:
    """ASYNCHRONE n°1 (learning-journey) : clôt le plan et prépare la suite du parcours."""
    student_id, course_id = event["studentId"], event["courseId"]
    plans = repository.close_plans(student_id, course_id, "COMPLETED")
    followed = {course_id}
    if token:
        try:
            followed |= {e["courseId"] for e in _enrollments(student_id, token)}
        except ApiError as error:
            log.warning("Cours suivis inconnus : %s", error.message)
    repository.save_recommendations(student_id, "COURSE_COMPLETED", recommend(_catalog(token), followed),
                                    plans[0] if plans else None)
    log.info("Étudiant %s, cours %s terminé : %d plan(s) clos, suite proposée", student_id, course_id, len(plans))


def on_order_refunded(event: dict, token: str | None) -> None:
    """ASYNCHRONE n°2 (marketplace) : annule les plans des cours remboursés."""
    if not str(event["studentId"]).isdigit():
        log.warning("Message ignoré : identifiant étudiant non numérique (%s)", event["studentId"])
        return
    for course_id in event["courseIds"]:
        plans = repository.close_plans(int(event["studentId"]), course_id, "CANCELLED")
        log.info("Étudiant %s, cours %s remboursé : %d plan(s) annulé(s)", event["studentId"], course_id, len(plans))


def _catalog(token: str | None) -> list[dict]:
    return discovery.get("course-service", "/api/courses", token, {"size": 100})["content"]
