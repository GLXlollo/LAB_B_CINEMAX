/*
Costantini Marco , 762497 , VA
Colombo Davide , 760761 , VA
Bonza Lorenzo , 760667 , VA
*/

package cinemax.model;
import java.io.Serializable;
import java.util.UUID;

/**
 * Rappresenta una prenotazione di biglietti per una proiezione.
 * Contiene i dati del cliente, del film, della data e dei costi associati.
 *
 * @author Costantini Marco
 * @author Colombo Davide
 * @author Bonza Lorenzo
 */
public class Prenotazione implements Serializable {
    /** Versione per la serializzazione salvata in <code>serialVersionUID</code>. */
    private static final long serialVersionUID = 1L;

    /** Codice identificativo univoco di 8 caratteri memorizzato in <code>codiceUnivoco</code>. */
    private String codiceUnivoco;
    /** Username del cliente intestatario memorizzato in <code>usernameCliente</code>. */
    private String usernameCliente;
    /** Titolo del film prenotato memorizzato in <code>titoloFilm</code>. */
    private String titoloFilm;
    /** Data e ora della proiezione memorizzata in <code>dataOraProiezione</code>. */
    private String dataOraProiezione;
    /** Numero di biglietti acquistati memorizzato in <code>numeroBiglietti</code>. */
    private int numeroBiglietti;
    /** Prezzo di un singolo biglietto memorizzato in <code>costoUnitario</code>. */
    private double costoUnitario;
    /** Importo complessivo della prenotazione memorizzato in <code>costoTotale</code>. */
    private double costoTotale;
    
    /**
     * Costruttore per creare una nuova prenotazione.
     * Genera automaticamente un codice univoco di 8 caratteri basato su UUID.
     * Calcola il costo totale moltiplicando il numero di biglietti per il costo unitario.
     * @param usernameCliente lo username del cliente che prenota
     * @param titoloFilm il titolo del film
     * @param dataOraProiezione la data e l'ora della proiezione (formato: yyyy-MM-dd HH:mm:ss)
     * @param numeroBiglietti il numero di biglietti prenotati
     * @param costoUnitario il prezzo di un singolo biglietto
     */
    public Prenotazione(String usernameCliente, String titoloFilm, String dataOraProiezione, 
                        int numeroBiglietti, double costoUnitario) {
        // Le specifiche richiedono la generazione di un codice univoco
        this.codiceUnivoco = UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        this.usernameCliente = usernameCliente;
        this.titoloFilm = titoloFilm;
        this.dataOraProiezione = dataOraProiezione;
        this.numeroBiglietti = numeroBiglietti;
        this.costoUnitario = costoUnitario;
        this.costoTotale = Math.round(numeroBiglietti * costoUnitario * 100.0) / 100.0;
    }

    /**
     * Costruttore per ricostruire una prenotazione già esistente (ad esempio letta dal database).
     * Utilizza i dati completi già salvati, senza generare un nuovo codice univoco.
     * @param codiceUnivoco il codice univoco della prenotazione
     * @param usernameCliente lo username del cliente
     * @param titoloFilm il titolo del film
     * @param dataOraProiezione la data e l'ora della proiezione
     * @param numeroBiglietti il numero di biglietti
     * @param costoUnitario il prezzo unitario del biglietto
     * @param costoTotale il costo totale della prenotazione
     */
    public Prenotazione(String codiceUnivoco, String usernameCliente, String titoloFilm, 
                        String dataOraProiezione, int numeroBiglietti, double costoUnitario, double costoTotale) {
        this.codiceUnivoco = codiceUnivoco;
        this.usernameCliente = usernameCliente;
        this.titoloFilm = titoloFilm;
        this.dataOraProiezione = dataOraProiezione;
        this.numeroBiglietti = numeroBiglietti;
        this.costoUnitario = costoUnitario;
        this.costoTotale = costoTotale;
    }

    /**
     * Restituisce il codice univoco della prenotazione.
     * @return il codice univoco
     */
    public String getCodiceUnivoco() { return codiceUnivoco; }
    
    /**
     * Restituisce lo username del cliente che ha effettuato la prenotazione.
     * @return lo username del cliente
     */
    public String getUsernameCliente() { return usernameCliente; }
    
    /**
     * Restituisce il titolo del film prenotato.
     * @return il titolo del film
     */
    public String getTitoloFilm() { return titoloFilm; }
    
    /**
     * Restituisce la data e l'ora della proiezione.
     * @return la data e l'ora nel formato yyyy-MM-dd HH:mm:ss
     */
    public String getDataOraProiezione() { return dataOraProiezione == null ? null : dataOraProiezione.trim(); }
    
    /**
     * Restituisce il numero di biglietti prenotati.
     * @return il numero di biglietti
     */
    public int getNumeroBiglietti() { return numeroBiglietti; }
    
    /**
     * Restituisce il costo unitario del biglietto.
     * @return il costo di un singolo biglietto
     */
    public double getCostoUnitario() { return costoUnitario; }
    
    /**
     * Restituisce il costo totale della prenotazione.
     * @return il costo totale (numero biglietti * costo unitario)
     */
    public double getCostoTotale() { return costoTotale; }

    /**
     * Modifica la data e l'ora della proiezione in caso di cambio della prenotazione.
     * @param nuovaDataOra la nuova data e ora nel formato yyyy-MM-dd HH:mm:ss
     */
    public void setDataOraProiezione(String nuovaDataOra) { 
        this.dataOraProiezione = nuovaDataOra; 
    }

    @Override
    public String toString() {
        return "Codice: " + codiceUnivoco + " | Film: " + titoloFilm + " (" + dataOraProiezione + 
               ") | Biglietti: " + numeroBiglietti + " | Totale: Euro " + costoTotale;
    }
}
