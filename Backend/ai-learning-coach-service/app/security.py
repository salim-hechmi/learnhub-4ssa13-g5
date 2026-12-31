"""Validation des jetons Keycloak : signature (clés publiques), émetteur (iss) et expiration."""
from dataclasses import dataclass, field

import jwt
from fastapi import Depends
from fastapi.security import HTTPAuthorizationCredentials, HTTPBearer

from app import config
from app.errors import ApiError

_bearer = HTTPBearer(auto_error=False, description="Jeton Keycloak (realm learnhub, client learnhub-front)")
_jwks = jwt.PyJWKClient(config.KEYCLOAK_JWKS, timeout=5)


@dataclass
class User:
    token: str
    student_id: int | None = None
    roles: list[str] = field(default_factory=list)

    @property
    def is_admin(self) -> bool:
        return "ADMIN" in self.roles

    def require_student(self, student_id: int) -> None:
        """Un étudiant n'agit que pour lui-même ; l'administrateur agit pour tous."""
        if not self.is_admin and self.student_id != student_id:
            raise ApiError(403, "Vous ne pouvez agir que sur votre propre parcours")


def decode(token: str) -> User:
    key = _jwks.get_signing_key_from_jwt(token)
    claims = jwt.decode(token, key.key, algorithms=["RS256"], issuer=config.KEYCLOAK_ISSUER,
                        options={"verify_aud": False, "require": ["exp", "iss"]})
    student = claims.get("student_id")
    return User(token=token, student_id=int(student) if student is not None else None,
                roles=(claims.get("realm_access") or {}).get("roles", []))


def current_user(credentials: HTTPAuthorizationCredentials | None = Depends(_bearer)) -> User:
    if credentials is None:
        raise ApiError(401, "Jeton Keycloak absent")
    try:
        return decode(credentials.credentials)
    except jwt.PyJWKClientConnectionError:
        raise ApiError(503, "Keycloak est injoignable : jeton non vérifiable")
    except jwt.PyJWTError:
        raise ApiError(401, "Jeton Keycloak expiré ou invalide")
