"""Répartit les leçons restantes dans la semaine selon le temps disponible."""

DEFAULT_MINUTES = 10


def remaining_lessons(curriculum: dict, completed_ids: set[int]) -> list[dict]:
    chapters = sorted(curriculum.get("chapters") or [], key=lambda c: c.get("position") or 0)
    lessons = [l for c in chapters for l in sorted(c.get("lessons") or [], key=lambda l: l.get("position") or 0)]
    return [{"lessonId": l["id"], "title": l["title"], "minutes": l.get("durationMin") or DEFAULT_MINUTES}
            for l in lessons if l["id"] not in completed_ids]


def build_schedule(lessons: list[dict], hours_per_week: float, days_per_week: int) -> list[dict]:
    """
    Une séance par jour d'étude, dans l'ordre pédagogique. Une leçon plus longue que le temps restant
    d'une séance est continuée à la séance suivante.
    """
    capacity = max(1, int(hours_per_week * 60 / days_per_week))
    sessions: list[dict] = []
    free = 0
    for lesson in lessons:
        todo = lesson["minutes"]
        while todo > 0:
            if free == 0:
                n = len(sessions)
                sessions.append({"week": n // days_per_week + 1, "day": n % days_per_week + 1, "minutes": 0, "lessons": []})
                free = capacity
            part = min(todo, free)
            sessions[-1]["lessons"].append({"lessonId": lesson["lessonId"], "title": lesson["title"], "minutes": part})
            sessions[-1]["minutes"] += part
            todo -= part
            free -= part
    return sessions
