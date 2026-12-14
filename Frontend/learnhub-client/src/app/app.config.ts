import { ApplicationConfig, LOCALE_ID, provideZoneChangeDetection } from '@angular/core';
import { provideHttpClient, withInterceptors } from '@angular/common/http';
import { provideRouter, withComponentInputBinding } from '@angular/router';
import { registerLocaleData } from '@angular/common';
import localeFr from '@angular/common/locales/fr';
import { routes } from './app.routes';
import { identityInterceptor } from './core/identity';
import { apiTraceInterceptor } from './features/marketplace/services/api-trace';

registerLocaleData(localeFr);

export const appConfig: ApplicationConfig = {
  providers: [
    provideZoneChangeDetection({ eventCoalescing: true }),
    provideRouter(routes, withComponentInputBinding()),
    // Ordre : l'identité est ajoutée, puis l'appel est tracé (méthode, chemin, statut, instance X-Served-By)
    provideHttpClient(withInterceptors([identityInterceptor, apiTraceInterceptor])),
    { provide: LOCALE_ID, useValue: 'fr-FR' }
  ]
};
