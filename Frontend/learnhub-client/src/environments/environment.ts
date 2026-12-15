export const environment = {
  production: false,
  /**
   * Point d'entrée UNIQUE du front : l'API Gateway.
   * Chaîne vide = même origine : en Docker, nginx relaie /api vers la Gateway (conteneur api-gateway:8080) ;
   * avec « ng serve », proxy.conf.json relaie /api vers http://localhost:8080.
   */
  apiGatewayUrl: '',
  /** Non utilisé ici : l'identité de démonstration vient du sélecteur de profil (core/identity.ts). */
  devIdentity: null as null | { userId: string; roles: string; email: string }
};
