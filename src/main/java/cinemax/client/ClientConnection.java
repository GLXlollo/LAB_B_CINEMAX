/*
Costantini Marco , 762497 , VA
Colombo Davide , 760761 , VA
Bonza Lorenzo , 760667 , VA
*/
package cinemax.client;

import cinemax.model.Ruolo;
import java.io.BufferedReader;
import java.io.Closeable;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;

/**
 * Gestisce la connessione TCP verso {@code ServerCM} e incapsula il protocollo
 * testuale di richiesta/risposta per tutte le operazioni del client CineMax.
 *
 * @author Costantini Marco
 * @author Colombo Davide
 * @author Bonza Lorenzo
 */
public class ClientConnection implements Closeable {

    /** Indirizzo IP o hostname del server salvato in <code>host</code>. */
    private final String host;
    /** Porta TCP del server salvata in <code>port</code>. */
    private final int port;
    /** Socket TCP attivo salvato in <code>socket</code>. */
    private Socket socket;
    /** Stream di lettura testuale dal server salvato in <code>in</code>. */
    private BufferedReader in;
    /** Stream di scrittura testuale verso il server salvato in <code>out</code>. */
    private PrintWriter out;
    /** Flag <code>ultimaListaTroncata</code> vero se l'ultima risposta a elenco e stata limitata dal server. */
    private boolean ultimaListaTroncata;
    /** Flag <code>dataNascitaPresente</code> vero se l'account autenticato ha una data di nascita salvata. */
    private boolean dataNascitaPresente;
    /** Formattatore <code>SERVER_TIME_FMT</code> per i timestamp restituiti da {@code ORARIO_SERVER}. */
    private static final DateTimeFormatter SERVER_TIME_FMT =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    /** Differenza temporale <code>offsetOrologioServer</code> tra l'orologio locale e quello del server. */
    private volatile Duration offsetOrologioServer = Duration.ZERO;

    /**
     * Eccezione applicativa generata quando il server risponde con {@code ERR|...}.
     */
    public static class ServerException extends Exception {
        /**
         * Costruisce un'eccezione con il messaggio restituito dal server.
         *
         * @param message descrizione dell'errore
         */
        public ServerException(String message) {
            super(message);
        }
    }

    /**
     * Dati della sessione utente autenticata.
     *
     * @param username username dell'utente
     * @param ruolo ruolo assegnato
     * @param nome nome di battesimo
     * @param cognome cognome
     */
    public record SessioneUtente(String username, Ruolo ruolo, String nome, String cognome) {}

    /**
     * Dettagli di una proiezione restituiti dal server.
     *
     * @param idProiezione identificativo univoco della proiezione
     * @param titolo titolo del film
     * @param genere genere del film
     * @param regista regista del film
     * @param anno anno di uscita
     * @param durataMinuti durata in minuti
     * @param etaMinima eta minima consigliata
     * @param dataOra data e ora della proiezione
     * @param prezzoBiglietto costo di un biglietto
     * @param postiDisponibili numero di posti ancora liberi
     */
    public record ProiezioneInfo(
        int idProiezione,
        String titolo,
        String genere,
        String regista,
        int anno,
        int durataMinuti,
        int etaMinima,
        String dataOra,
        String prezzoBiglietto,
        int postiDisponibili
    ) {}

    /**
     * Dettagli di una prenotazione visualizzata dal cliente.
     *
     * @param codiceUnivoco codice univoco di 8 caratteri
     * @param titoloFilm titolo del film prenotato
     * @param dataOraProiezione data e ora della proiezione
     * @param numeroBiglietti numero di biglietti acquistati
     * @param costoUnitario prezzo singolo biglietto
     * @param costoTotale importo complessivo
     */
    public record PrenotazioneClienteInfo(
        String codiceUnivoco,
        String titoloFilm,
        String dataOraProiezione,
        int numeroBiglietti,
        String costoUnitario,
        String costoTotale
    ) {}

    /**
     * Dettagli completi di una prenotazione consultabili dal bigliettaio.
     *
     * @param codiceUnivoco codice univoco della prenotazione
     * @param usernameCliente username del cliente
     * @param nomeCompleto nome e cognome del cliente
     * @param titoloFilm titolo del film
     * @param dataOraProiezione data e ora della proiezione
     * @param numeroBiglietti numero di biglietti
     * @param costoUnitario prezzo unitario
     * @param costoTotale prezzo totale
     */
    public record PrenotazioneBigliettaioInfo(
        String codiceUnivoco,
        String usernameCliente,
        String nomeCompleto,
        String titoloFilm,
        String dataOraProiezione,
        int numeroBiglietti,
        String costoUnitario,
        String costoTotale
    ) {}

    /**
     * Statistiche di occupazione e incasso di una proiezione.
     *
     * @param titolo titolo del film
     * @param dataOra data e ora della proiezione
     * @param postiDisponibili posti ancora liberi
     * @param bigliettiVenduti totale biglietti venduti
     * @param incassoTotale incasso complessivo
     */
    public record StatisticheInfo(
        String titolo,
        String dataOra,
        int postiDisponibili,
        int bigliettiVenduti,
        String incassoTotale
    ) {}

    /**
     * Crea una nuova istanza configurata verso l'host e la porta indicati.
     *
     * @param host indirizzo IP o hostname del server
     * @param port porta TCP su cui e in ascolto ServerCM
     */
    public ClientConnection(String host, int port) {
        this.host = host;
        this.port = port;
    }

    /**
     * Apre la connessione socket verso il server.
     *
     * @throws IOException in caso di errore di rete
     */
    public void connect() throws IOException {
        socket = new Socket(host, port);
        in = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
        out = new PrintWriter(new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8), true);
    }

    /**
     * Esegue il login di un utente registrato.
     *
     * @param username username dell'account
     * @param password password in chiaro
     * @return oggetto {@link SessioneUtente} con ruolo e dati anagrafici
     * @throws IOException in caso di errore di comunicazione
     * @throws ServerException se le credenziali non sono valide
     */
    public SessioneUtente login(String username, String password) throws IOException, ServerException {
        String[] parti = sendSingle("LOGIN", username, password);
        if (parti.length < 4) {
            throw new IOException("Risposta LOGIN non valida dal server");
        }
        Ruolo ruolo;
        try {
            ruolo = Ruolo.valueOf(parti[1].trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            throw new IOException("Ruolo non riconosciuto dal server: " + parti[1], e);
        }
        dataNascitaPresente = parti.length > 4 && "1".equals(parti[4].trim());
        return new SessioneUtente(username.trim(), ruolo, parti[2], parti[3]);
    }

    /**
     * Indica se l'utente autenticato dispone già di una data di nascita salvata.
     *
     * @return {@code true} se la data di nascita è presente in database
     */
    public boolean isDataNascitaPresente() {
        return dataNascitaPresente;
    }

    /**
     * Imposta la data di nascita del cliente corrente se non ancora registrata.
     *
     * @param username username del cliente autenticato
     * @param dataNascita data nel formato {@code YYYY-MM-DD}
     * @return messaggio di conferma del server
     * @throws IOException in caso di errore di comunicazione
     * @throws ServerException se la data non è valida o è già presente
     */
    public String impostaDataNascita(String username, String dataNascita)
            throws IOException, ServerException {
        String[] parti = sendSingle("IMPOSTA_DATA_NASCITA", username, dataNascita);
        dataNascitaPresente = true;
        return parti.length > 1 ? parti[1] : "Data di nascita salvata";
    }

    /**
     * Termina la sessione utente corrente sul server mantenendo aperta la connessione.
     *
     * @throws IOException in caso di errore di comunicazione
     * @throws ServerException se il server segnala un errore
     */
    public void logout() throws IOException, ServerException {
        sendSingle("LOGOUT");
        dataNascitaPresente = false;
    }

    /**
     * Registra un nuovo account cliente sul server.
     *
     * @param username username univoco scelto dal cliente
     * @param nome nome del cliente
     * @param cognome cognome del cliente
     * @param password password in chiaro (cifrata lato server con SHA-256)
     * @param dataNascita data di nascita {@code YYYY-MM-DD} oppure stringa vuota
     * @param domicilio luogo di domicilio del cliente
     * @return messaggio di conferma restituito dal server
     * @throws IOException in caso di errore di comunicazione
     * @throws ServerException se i dati non sono validi o lo username esiste gia
     */
    public String registraCliente(String username, String nome, String cognome, String password,
                                  String dataNascita, String domicilio) throws IOException, ServerException {
        String[] parti = sendSingle("REGISTER", username, nome, cognome, password, dataNascita, domicilio);
        return parti.length > 1 ? parti[1] : "Registrazione completata";
    }

    /**
     * Cerca proiezioni per titolo, genere, intervallo di date, fascia di prezzo e filtro temporale.
     *
     * @param titolo filtro parziale sul titolo (vuoto per ignorare)
     * @param genere filtro parziale sul genere (vuoto per ignorare)
     * @param dataDa data minima {@code YYYY-MM-DD} (vuota per ignorare)
     * @param dataA data massima {@code YYYY-MM-DD} (vuota per ignorare)
     * @param prezzoMin prezzo minimo del biglietto (vuoto per ignorare)
     * @param prezzoMax prezzo massimo del biglietto (vuoto per ignorare)
     * @param tempoFiltro {@code "1"} solo future, {@code "2"} solo passate, {@code "0"} tutte
     * @return elenco delle proiezioni trovate
     * @throws IOException in caso di errore di comunicazione
     * @throws ServerException se il server segnala parametri non validi
     */
    public List<ProiezioneInfo> cercaProiezioni(String titolo, String genere, String dataDa, String dataA,
                                                String prezzoMin, String prezzoMax, String tempoFiltro)
            throws IOException, ServerException {
        List<String> righe = sendList("CERCA_PROIEZIONI", titolo, genere, dataDa, dataA,
                prezzoMin, prezzoMax, tempoFiltro);
        List<ProiezioneInfo> risultato = new ArrayList<>(righe.size());
        for (String riga : righe) {
            risultato.add(parseProiezione(riga));
        }
        return risultato;
    }

    /**
     * Recupera i dettagli aggiornati di una singola proiezione.
     *
     * @param idProiezione identificativo della proiezione
     * @return dettagli della proiezione
     * @throws IOException in caso di errore di comunicazione
     * @throws ServerException se la proiezione non esiste
     */
    public ProiezioneInfo visualizzaProiezione(int idProiezione) throws IOException, ServerException {
        String[] parti = sendSingle("VISUALIZZA_PROIEZIONE", String.valueOf(idProiezione));
        if (parti.length < 2) {
            throw new IOException("Risposta VISUALIZZA_PROIEZIONE non valida");
        }
        return parseProiezione(parti[1]);
    }

    /**
     * Crea una nuova prenotazione per il cliente indicato.
     *
     * @param username username del cliente
     * @param idProiezione identificativo della proiezione
     * @param numBiglietti numero di biglietti richiesti
     * @return array di 2 elementi: {@code [codiceUnivoco, costoTotale]}
     * @throws IOException in caso di errore di comunicazione
     * @throws ServerException se la prenotazione viene rifiutata
     */
    public String[] creaPrenotazione(String username, int idProiezione, int numBiglietti)
            throws IOException, ServerException {
        String[] parti = sendSingle("PRENOTA", username, String.valueOf(idProiezione), String.valueOf(numBiglietti));
        if (parti.length < 3) {
            throw new IOException("Risposta PRENOTA non valida");
        }
        return new String[]{parti[1], parti[2]};
    }

    /**
     * Restituisce tutte le prenotazioni del cliente specificato.
     *
     * @param username username del cliente
     * @return elenco delle prenotazioni trovate
     * @throws IOException in caso di errore di comunicazione
     * @throws ServerException in caso di errore restituito dal server
     */
    public List<PrenotazioneClienteInfo> miePrenotazioni(String username) throws IOException, ServerException {
        List<String> righe = sendList("MIE_PRENOTAZIONI", username);
        List<PrenotazioneClienteInfo> risultato = new ArrayList<>(righe.size());
        for (String riga : righe) {
            String[] c = riga.split(";", -1);
        if (c.length < 6) {
            throw new IOException("Formato dati prenotazione non valido dal server");
        }
        try {
            risultato.add(new PrenotazioneClienteInfo(
                c[0], c[1], c[2], Integer.parseInt(c[3]), c[4], c[5]
            ));
        } catch (NumberFormatException e) {
            throw new IOException("Numero biglietti non valido dal server", e);
        }
        }
        return risultato;
    }

    /**
     * Modifica la proiezione/data associata a una prenotazione esistente.
     *
     * @param username username del cliente proprietario
     * @param codiceUnivoco codice univoco della prenotazione
     * @param nuovoIdProiezione identificativo della nuova proiezione
     * @return array di 2 elementi: {@code [codiceUnivoco, nuovoCostoTotale]}
     * @throws IOException in caso di errore di comunicazione
     * @throws ServerException se la modifica non e consentita
     */
    public String[] modificaPrenotazione(String username, String codiceUnivoco, int nuovoIdProiezione)
            throws IOException, ServerException {
        String[] parti = sendSingle("MODIFICA_PRENOTAZIONE", username, codiceUnivoco, String.valueOf(nuovoIdProiezione));
        if (parti.length < 3) {
            throw new IOException("Risposta MODIFICA_PRENOTAZIONE non valida");
        }
        return new String[]{parti[1], parti[2]};
    }

    /**
     * Cancella una prenotazione del cliente ripristinando i posti in sala.
     *
     * @param username username del cliente
     * @param codiceUnivoco codice univoco della prenotazione
     * @return messaggio di conferma
     * @throws IOException in caso di errore di comunicazione
     * @throws ServerException se la prenotazione non viene trovata
     */
    public String cancellaPrenotazione(String username, String codiceUnivoco) throws IOException, ServerException {
        String[] parti = sendSingle("CANCELLA_PRENOTAZIONE", username, codiceUnivoco);
        return parti.length > 1 ? parti[1] : "Prenotazione cancellata";
    }

    /**
     * Aggiunge un film (se nuovo) e la relativa proiezione in palinsesto.
     *
     * @param titolo titolo del film
     * @param genere genere
     * @param regista regista
     * @param anno anno di uscita
     * @param durata durata in minuti
     * @param etaMinima eta minima richiesta
     * @param dataOra data e ora ({@code YYYY-MM-DD HH:MM:SS} o {@code YYYY-MM-DD HH:MM})
     * @param prezzo costo del biglietto
     * @return messaggio di conferma
     * @throws IOException in caso di errore di comunicazione
     * @throws ServerException se c'è sovrapposizione, conflitto metadati o errore nei dati
     */
    public String aggiungiProiezione(String titolo, String genere, String regista, int anno,
            int durata, int etaMinima, String dataOra, double prezzo)
            throws IOException, ServerException {
        return aggiungiProiezione(titolo, genere, regista, anno, durata, etaMinima, dataOra, prezzo, false);
    }

    /**
     * Aggiunge un film (se nuovo) e la relativa proiezione in palinsesto, specificando
     * se confermare il riutilizzo dei metadati già salvati in caso di titolo esistente.
     *
     * @param titolo titolo del film
     * @param genere genere
     * @param regista regista
     * @param anno anno di uscita
     * @param durata durata in minuti
     * @param etaMinima eta minima richiesta
     * @param dataOra data e ora ({@code YYYY-MM-DD HH:MM:SS} o {@code YYYY-MM-DD HH:MM})
     * @param prezzo costo del biglietto
     * @param confermaMetadatiEsistenti {@code true} per confermare l'uso dei metadati già in catalogo
     * @return messaggio di conferma
     * @throws IOException in caso di errore di comunicazione
     * @throws ServerException se c'è sovrapposizione, conflitto metadati o errore nei dati
     */
    public String aggiungiProiezione(String titolo, String genere, String regista, int anno,
            int durata, int etaMinima, String dataOra, double prezzo, boolean confermaMetadatiEsistenti)
            throws IOException, ServerException {
        String[] parti = sendSingle("AGGIUNGI_PROIEZIONE", titolo, genere, regista,
                String.valueOf(anno), String.valueOf(durata), String.valueOf(etaMinima),
                dataOra, String.valueOf(prezzo), confermaMetadatiEsistenti ? "1" : "0");
        return parti.length > 1 ? parti[1] : "Proiezione inserita";
    }

    /**
     * Modifica data/ora e opzionalmente prezzo di una proiezione senza prenotazioni.
     *
     * @param idProiezione identificativo della proiezione
     * @param nuovaDataOra nuova data e ora ({@code YYYY-MM-DD HH:MM:SS} o {@code YYYY-MM-DD HH:MM})
     * @param nuovoPrezzo nuovo prezzo oppure stringa vuota per mantenere l'attuale
     * @return messaggio di conferma
     * @throws IOException in caso di errore di comunicazione
     * @throws ServerException se ci sono prenotazioni o sovrapposizioni
     */
    public String modificaProiezione(int idProiezione, String nuovaDataOra, String nuovoPrezzo)
            throws IOException, ServerException {
        String[] parti = sendSingle("MODIFICA_PROIEZIONE", String.valueOf(idProiezione), nuovaDataOra, nuovoPrezzo);
        return parti.length > 1 ? parti[1] : "Proiezione modificata";
    }

    /**
     * Elimina una proiezione priva di prenotazioni.
     *
     * @param idProiezione identificativo della proiezione
     * @return messaggio di conferma
     * @throws IOException in caso di errore di comunicazione
     * @throws ServerException se la proiezione ha prenotazioni o non esiste
     */
    public String eliminaProiezione(int idProiezione) throws IOException, ServerException {
        String[] parti = sendSingle("ELIMINA_PROIEZIONE", String.valueOf(idProiezione));
        return parti.length > 1 ? parti[1] : "Proiezione eliminata";
    }

    /**
     * Recupera le statistiche di vendita per una proiezione.
     *
     * @param idProiezione identificativo della proiezione
     * @return statistiche della proiezione
     * @throws IOException in caso di errore di comunicazione
     * @throws ServerException se la proiezione non esiste
     */
    public StatisticheInfo statisticheProiezione(int idProiezione) throws IOException, ServerException {
      String[] parti = sendSingle("STATISTICHE_PROIEZIONE", String.valueOf(idProiezione));
      if (parti.length < 2) {
          throw new IOException("Risposta STATISTICHE_PROIEZIONE non valida dal server");
      }
      String[] c = parti[1].split(";", -1);
      if (c.length < 5) {
          throw new IOException("Formato statistiche non valido dal server");
      }
      try {
          return new StatisticheInfo(c[0], c[1], Integer.parseInt(c[2]), Integer.parseInt(c[3]), c[4]);
      } catch (NumberFormatException e) {
          throw new IOException("Valori statistiche non validi dal server", e);
      }
    }

    /**
     * Cerca prenotazioni secondo i criteri disponibili al bigliettaio.
     *
     * @param codice codice prenotazione (anche parziale, vuoto per ignorare)
     * @param nomeCognome nome e/o cognome cliente (vuoto per ignorare)
     * @param titoloFilm titolo del film (vuoto per ignorare)
     * @param dataDa data iniziale {@code YYYY-MM-DD} (vuota per ignorare)
     * @param dataA data finale {@code YYYY-MM-DD} (vuota per ignorare)
     * @return elenco delle prenotazioni corrispondenti
     * @throws IOException in caso di errore di comunicazione
     * @throws ServerException se i parametri non sono validi
     */
    public List<PrenotazioneBigliettaioInfo> cercaPrenotazioni(String codice, String nomeCognome,
                                                               String titoloFilm, String dataDa, String dataA)
            throws IOException, ServerException {
        List<String> righe = sendList("CERCA_PRENOTAZIONI", codice, nomeCognome, titoloFilm, dataDa, dataA);
        List<PrenotazioneBigliettaioInfo> risultato = new ArrayList<>(righe.size());
        for (String riga : righe) {
            String[] c = riga.split(";", -1);
        if (c.length < 8) {
            throw new IOException("Formato dati prenotazione non valido dal server");
        }
        try {
            risultato.add(new PrenotazioneBigliettaioInfo(
                c[0], c[1], c[2], c[3], c[4], Integer.parseInt(c[5]), c[6], c[7]
            ));
        } catch (NumberFormatException e) {
            throw new IOException("Numero biglietti non valido dal server", e);
        }
        }
        return risultato;
    }

    /**
     * Richiede data e ora correnti del server e aggiorna lo scostamento locale
     * {@code offsetOrologioServer}.
     *
     * @return istante corrente del server
     * @throws IOException in caso di errore di comunicazione o formato non valido
     * @throws ServerException se il server segnala un errore
     */
    public LocalDateTime orarioServer() throws IOException, ServerException {
        String[] parti = sendSingle("ORARIO_SERVER");
        if (parti.length < 2) {
            throw new IOException("Risposta ORARIO_SERVER non valida dal server");
        }
        try {
            LocalDateTime serverNow = LocalDateTime.parse(parti[1].trim(), SERVER_TIME_FMT);
            offsetOrologioServer = Duration.between(LocalDateTime.now(), serverNow);
            return serverNow;
        } catch (DateTimeParseException e) {
            throw new IOException("Formato data/ora server non valido: " + parti[1], e);
        }
    }

    /**
     * Restituisce la stima dell'istante corrente del server usando l'ultimo offset rilevato.
     *
     * @return data e ora correnti sincronizzate con il server
     */
    public LocalDateTime nowServer() {
        return LocalDateTime.now().plus(offsetOrologioServer);
    }

    /**
     * Restituisce la data odierna sincronizzata con l'orologio del server.
     *
     * @return data corrente del server
     */
    public LocalDate todayServer() {
        return nowServer().toLocalDate();
    }

    /**
     * Invia il comando di chiusura ordinata al server.
     */
    public void quit() {
        try {
            if (out != null && in != null) {
                out.println("QUIT");
                in.readLine();
            }
        } catch (IOException ignored) {
        }
    }

    @Override
    public void close() throws IOException {
        if (socket != null && !socket.isClosed()) {
            socket.close();
        }
    }

    private ProiezioneInfo parseProiezione(String riga) throws IOException {
      String[] c = riga.split(";", -1);
      if (c.length < 10) {
          throw new IOException("Formato dati proiezione non valido dal server");
      }
      try {
          return new ProiezioneInfo(
              Integer.parseInt(c[0]),
              c[1],
              c[2],
              c[3],
              Integer.parseInt(c[4]),
              Integer.parseInt(c[5]),
              Integer.parseInt(c[6]),
              c[7],
              c[8],
              Integer.parseInt(c[9])
          );
      } catch (NumberFormatException e) {
          throw new IOException("Valori numerici proiezione non validi dal server", e);
      }
  }

    private String[] sendSingle(String... args) throws IOException, ServerException {
        String line = sendRaw(args);
        String[] parti = line.split("\\|", -1);
        if ("ERR".equalsIgnoreCase(parti[0])) {
            throw new ServerException(parti.length > 1 ? parti[1] : "Errore sconosciuto dal server");
        }
        if (!"OK".equalsIgnoreCase(parti[0])) {
            throw new IOException("Risposta inattesa dal server: " + line);
        }
        return parti;
    }

    /**
     * Indica se l'ultima ricerca a elenco ha superato il limite massimo di risultati
     * restituiti dal server.
     *
     * @return {@code true} se esistono altri risultati oltre quelli restituiti
     */
    public boolean isUltimaListaTroncata() {
        return ultimaListaTroncata;
    }

    private List<String> sendList(String... args) throws IOException, ServerException {
        ultimaListaTroncata = false;
        String[] header = sendSingle(args);
        if (header.length < 2) {
            throw new IOException("Intestazione lista mancante dal server");
        }
        int count;
        try {
            count = Integer.parseInt(header[1].trim());
        } catch (NumberFormatException e) {
            throw new IOException("Numero righe non valido dal server", e);
        }
        if (count < 0) {
            throw new IOException("Numero righe negativo dal server");
        }
        ultimaListaTroncata = header.length > 2 && "TRONCATO".equalsIgnoreCase(header[2].trim());
        List<String> rows = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            String row = in.readLine();
            if (row == null) {
                throw new IOException("Connessione interrotta durante la ricezione dei dati");
            }
            rows.add(row);
        }
        return rows;
    }

    private String sendRaw(String... args) throws IOException, ServerException {
        if (in == null || out == null || socket == null || socket.isClosed()) {
            throw new IOException("Connessione non attiva verso il server");
        }
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < args.length; i++) {
            if (i > 0) sb.append('|');
            String val = args[i] == null ? "" : args[i];
            if (val.indexOf('|') >= 0 || val.indexOf(';') >= 0
                    || val.indexOf('\n') >= 0 || val.indexOf('\r') >= 0) {
                throw new ServerException(
                        "I dati inseriti non possono contenere i caratteri '|' o ';' né interruzioni di riga.");
            }
            sb.append(val);
        }
        out.println(sb.toString());
        String response = in.readLine();
        if (response == null) {
            throw new IOException("Connessione chiusa dal server");
        }
        return response;
    }
}
