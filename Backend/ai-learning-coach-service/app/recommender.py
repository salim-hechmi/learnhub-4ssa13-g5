"""
Recommandation par contenu (TF-IDF + similarité cosinus), calculée ici sans service d'IA externe.

Chaque cours est représenté par les mots de son titre, de sa description et de sa catégorie. Un mot rare
dans le catalogue compte plus qu'un mot fréquent. Le profil de l'étudiant est la somme des cours suivis.
"""
import math
import re
import unicodedata
from collections import Counter

STOP_WORDS = set("a au aux avec ce ces dans de des du en et la le les leur l d un une pour par sur the of and to in cours".split())
LEVELS = {"BEGINNER": 0, "INTERMEDIATE": 1, "ADVANCED": 2}


def tokens(course: dict) -> list[str]:
    text = " ".join(str(course.get(k) or "") for k in ("title", "description", "categoryName"))
    text = unicodedata.normalize("NFD", text.lower()).encode("ascii", "ignore").decode()
    return [w for w in re.findall(r"[a-z0-9]+", text) if w not in STOP_WORDS]


def recommend(catalog: list[dict], followed_ids: set[int], limit: int = 3) -> list[dict]:
    documents = {c["id"]: Counter(tokens(c)) for c in catalog}
    frequency = Counter(word for doc in documents.values() for word in doc)
    idf = {w: math.log((1 + len(documents)) / (1 + n)) + 1 for w, n in frequency.items()}
    vectors = {i: {w: n * idf[w] for w, n in doc.items()} for i, doc in documents.items()}

    followed = [c for c in catalog if c["id"] in followed_ids]
    profile: Counter = Counter()
    for course in followed:
        profile.update(vectors[course["id"]])
    reached = max((LEVELS.get(c.get("level"), 0) for c in followed), default=0)

    results = []
    for course in catalog:
        if course["id"] in followed_ids:
            continue
        vector = vectors[course["id"]]
        similarity = _cosine(profile, vector)
        # Bonus si le niveau est adapté : le même que le plus haut niveau suivi, ou juste au-dessus
        level_fits = 0 <= LEVELS.get(course.get("level"), 0) - reached <= 1
        score = round(0.8 * similarity + (0.2 if level_fits else 0), 3)
        common = sorted((w for w in vector if w in profile), key=lambda w: -profile[w] * vector[w])[:3]
        reason = ("Proche de vos cours : " + ", ".join(common)) if common else "Pour découvrir un nouveau sujet"
        results.append({"courseId": course["id"], "title": course["title"], "level": course.get("level"),
                        "score": score, "reason": reason + (", niveau adapté" if level_fits else "")})
    return sorted(results, key=lambda r: (-r["score"], r["courseId"]))[:limit]


def _cosine(a: dict, b: dict) -> float:
    dot = sum(v * b[k] for k, v in a.items() if k in b)
    norm = math.sqrt(sum(v * v for v in a.values())) * math.sqrt(sum(v * v for v in b.values()))
    return dot / norm if norm else 0.0
