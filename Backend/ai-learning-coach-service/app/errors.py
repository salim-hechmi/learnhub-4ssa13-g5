class ApiError(Exception):
    """Erreur métier renvoyée au client avec son code HTTP."""

    def __init__(self, status: int, message: str):
        super().__init__(message)
        self.status = status
        self.message = message
