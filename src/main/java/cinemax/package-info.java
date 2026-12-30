/*
 * Costantini Marco, 762497, VA
 * Colombo Davide, 760761, VA
 * Bonza Lorenzo, 760667, VA
 */

/**
 * Package radice dell'applicazione <strong>CineMax</strong> per la gestione di
 * palinsesto, utenti e prenotazioni di un cinema monosala da 200 posti.
 * <p>
 * L'architettura client-server e organizzata nei seguenti sottopackage:
 * <ul>
 *   <li>{@link cinemax.model}: classi di dominio e ruoli utente;</li>
 *   <li>{@link cinemax.server}: server TCP concorrente e utilita di importazione CSV;</li>
 *   <li>{@link cinemax.client}: client grafico Swing, client testuale CLI e livello di connessione TCP.</li>
 * </ul>
 *
 * @see cinemax.server.ServerCM
 * @see cinemax.server.InizializzatoreDB
 * @see cinemax.server.ImportatoreCSV
 * @see cinemax.client.ClientGUI
 * @see cinemax.client.ClientCM
 * @see cinemax.client.ClientConnection
 * @see cinemax.model.Ruolo
 * @see cinemax.model.Utente
 * @see cinemax.model.Proiezione
 * @see cinemax.model.Prenotazione
 */
package cinemax;
