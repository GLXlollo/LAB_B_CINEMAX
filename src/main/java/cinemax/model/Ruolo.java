/*
Costantini Marco , 762497 , VA
Colombo Davide , 760761 , VA
Bonza Lorenzo , 760667 , VA
*/

package cinemax.model;

/**
 * Rappresenta i ruoli disponibili nel sistema CineMax.
 * Definisce le tipologie di account e i relativi permessi di accesso 
 * ai menu e alle funzionalità dell'applicazione.
 *
 * @author Costantini Marco
 * @author Colombo Davide
 * @author Bonza Lorenzo
 */
public enum Ruolo {
    /** Utente registrato che consulta il palinsesto e gestisce le proprie prenotazioni. */
    CLIENTE,
    /** Operatore che gestisce le proiezioni e visualizza le statistiche. */
    PROIEZIONISTA,
    /** Operatore di cassa che consulta e verifica le prenotazioni dei clienti. */
    BIGLIETTAIO
}