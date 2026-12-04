package tris.client;

/** Utente loggato: serve per le richieste successive e per autenticarsi nei pacchetti UDP. */
public record Session(ServerApi api, String username, String token) {}
