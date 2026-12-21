/*
Costantini Marco , 762497 , VA
Colombo Davide , 760761 , VA
Bonza Lorenzo , 760667 , VA
*/

package cinemax.client;

import cinemax.client.ClientConnection.PrenotazioneBigliettaioInfo;
import cinemax.client.ClientConnection.PrenotazioneClienteInfo;
import cinemax.client.ClientConnection.ProiezioneInfo;
import cinemax.client.ClientConnection.ServerException;
import cinemax.client.ClientConnection.SessioneUtente;
import cinemax.client.ClientConnection.StatisticheInfo;
import cinemax.model.Ruolo;
import java.io.IOException;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Scanner;

/**
 * Client testuale (CLI) dell'applicazione CineMax.
 * Permette di collegarsi a {@code ServerCM} e utilizzare tutte le funzionalita
 * per utenti guest, clienti registrati, proiezionisti e bigliettai.
 */
public class ClientCM {

    private static final String DEFAULT_HOST = "localhost";
    private static final int DEFAULT_PORT = 12345;

    private final Scanner scanner;
    private final ClientConnection conn;

    /**
     * Inizializza il client con lo scanner di input e la connessione al server.
     *
     * @param scanner scanner collegato a {@code System.in}
     * @param conn gestore della connessione TCP
     */
    public ClientCM(Scanner scanner, ClientConnection conn) {
        this.scanner = scanner;
        this.conn = conn;
    }

    /**
     * Punto di ingresso del client CineMax.
     * Richiede host e porta di {@code ServerCM} e avvia il menu interattivo.
     *
     * @param args argomenti da riga di comando (non utilizzati)
     */
    public static void main(String[] args) {
        try (Scanner scanner = new Scanner(System.in)) {
            System.out.println("=== CLIENT CINEMAX (CLI) ===");
            System.out.print("Host ServerCM (invio per " + DEFAULT_HOST + "): ");
            String host = scanner.nextLine().trim();
            if (host.isEmpty()) {
                host = DEFAULT_HOST;
            }

            System.out.print("Porta TCP ServerCM (invio per " + DEFAULT_PORT + "): ");
            String portStr = scanner.nextLine().trim();
            int port = DEFAULT_PORT;
            if (!portStr.isEmpty()) {
                try {
                    int candidata = Integer.parseInt(portStr);
                if (candidata >= 1 && candidata <= 65535) {
                    port = candidata;
                } else {
                    System.out.println("Porta fuori intervallo (1-65535), uso default " + DEFAULT_PORT);
                }
                } catch (NumberFormatException e) {
                    System.out.println("Porta non valida, uso default " + DEFAULT_PORT);
                }
            }

            try (ClientConnection conn = new ClientConnection(host, port)) {
                conn.connect();
                System.out.println("Connesso a ServerCM su " + host + ":" + port);
                new ClientCM(scanner, conn).avvia();
            } catch (IOException e) {
                System.err.println("Impossibile connettersi a ServerCM: " + e.getMessage());
            }
        }
    }

    /**
     * Esegue il ciclo principale del menu iniziale fino all'uscita dell'utente.
     */
    public void avvia() {
        boolean running = true;
        while (running) {
            System.out.println("\n--- MENU INIZIALE CINEMAX ---");
            System.out.println("1. Login");
            System.out.println("2. Registrati come nuovo cliente");
            System.out.println("3. Prosegui come Guest");
            System.out.println("4. Cerca proiezioni (senza login)");
            System.out.println("0. Esci");
            System.out.print("Scelta: ");
            String scelta = scanner.nextLine().trim();

            switch (scelta) {
                case "1" -> gestisciLogin();
                case "2" -> gestisciRegistrazione();
                case "3" -> gestisciGuest();
                case "4" -> eseguiRicercaProiezioni(null);
                case "0" -> {
                    conn.quit();
                    System.out.println("Chiusura client CineMax.");
                    running = false;
                }
                default -> System.out.println("Scelta non valida.");
            }
        }
    }

    private void gestisciLogin() {
        System.out.println("\n--- LOGIN ---");
        System.out.print("Username: ");
        String username = scanner.nextLine().trim();
        System.out.print("Password: ");
        String password = scanner.nextLine();

        try {
            SessioneUtente sessione = conn.login(username, password);
            System.out.println("Accesso effettuato: " + sessione.nome() + " " + sessione.cognome()
                    + " [" + sessione.ruolo() + "]");
            switch (sessione.ruolo()) {
                case CLIENTE -> menuCliente(sessione);
                case PROIEZIONISTA -> menuProiezionista(sessione);
                case BIGLIETTAIO -> menuBigliettaio(sessione);
            }
        } catch (ServerException e) {
            System.out.println("Login fallito: " + e.getMessage());
        } catch (IOException e) {
            System.err.println("Errore di rete: " + e.getMessage());
        }
    }

    private void gestisciRegistrazione() {
        System.out.println("\n--- REGISTRAZIONE NUOVO CLIENTE ---");
        System.out.print("Username*: ");
        String username = scanner.nextLine().trim();
        System.out.print("Nome*: ");
        String nome = scanner.nextLine().trim();
        System.out.print("Cognome*: ");
        String cognome = scanner.nextLine().trim();
        System.out.print("Password*: ");
        String password = scanner.nextLine();
        System.out.print("Data di nascita (YYYY-MM-DD, invio per omettere): ");
        String dataNascita = scanner.nextLine().trim();
        System.out.print("Luogo di domicilio*: ");
        String domicilio = scanner.nextLine().trim();

        try {
            String msg = conn.registraCliente(username, nome, cognome, password, dataNascita, domicilio);
            System.out.println("OK: " + msg);
        } catch (ServerException e) {
            System.out.println("Errore registrazione: " + e.getMessage());
        } catch (IOException e) {
            System.err.println("Errore di rete: " + e.getMessage());
        }
    }

    private void gestisciGuest() {
        System.out.println("\n--- MODALITA GUEST ---");
        System.out.print("Inserisci il titolo (anche parziale) del film da cercare: ");
        String titolo = scanner.nextLine().trim();

        try {
            List<ProiezioneInfo> proiezioni = conn.cercaProiezioni(titolo, "", "", "", "", "", "1");
            LocalDateTime now = LocalDateTime.now();
          LocalDateTime limiteTreMesi = now.plusMonths(3);
          List<ProiezioneInfo> neiTreMesi = new ArrayList<>();
          for (ProiezioneInfo p : proiezioni) {
              LocalDateTime dataOra = parseTimestampSafe(p.dataOra());
              if (dataOra.isAfter(now) && !dataOra.isAfter(limiteTreMesi)) {
                  neiTreMesi.add(p);
              }
            }
            System.out.println("\nProiezioni nei prossimi 3 mesi:");
            stampaListaProiezioni(neiTreMesi);
            if (!neiTreMesi.isEmpty()) {
                selezionaEDettaglioProiezione(null);
            }
        } catch (ServerException e) {
            System.out.println("Errore ricerca: " + e.getMessage());
        } catch (IOException e) {
            System.err.println("Errore di rete: " + e.getMessage());
        }
    }

    private void menuCliente(SessioneUtente sessione) {
        boolean logged = true;
        while (logged) {
            System.out.println("\n--- MENU CLIENTE (" + sessione.username() + ") ---");
            System.out.println("1. Cerca proiezioni, visualizza dettagli e prenota");
            System.out.println("2. Visualizza tutte le mie prenotazioni");
            System.out.println("3. Gestisci prenotazioni attive (modifica data / cancella)");
            System.out.println("0. Logout");
            System.out.print("Scelta: ");
            String scelta = scanner.nextLine().trim();

            switch (scelta) {
                case "1" -> eseguiRicercaProiezioni(sessione);
                case "2" -> mostraTuttePrenotazioniCliente(sessione);
                case "3" -> gestisciPrenotazioniAttiveCliente(sessione);
                case "0" -> {
                    eseguiLogout();
                    logged = false;
                }
                default -> System.out.println("Scelta non valida.");
            }
        }
    }

    private void menuProiezionista(SessioneUtente sessione) {
        boolean logged = true;
        while (logged) {
            System.out.println("\n--- MENU PROIEZIONISTA (" + sessione.username() + ") ---");
            System.out.println("1. Inserisci nuova proiezione");
            System.out.println("2. Visualizza e gestisci proiezioni pianificate (future)");
            System.out.println("3. Visualizza proiezioni storiche (passate)");
            System.out.println("0. Logout");
            System.out.print("Scelta: ");
            String scelta = scanner.nextLine().trim();

            switch (scelta) {
                case "1" -> inserisciNuovaProiezione();
                case "2" -> gestisciProiezioniPianificate();
                case "3" -> visualizzaProiezioniStoriche();
                case "0" -> {
                    eseguiLogout();
                    logged = false;
                }
                default -> System.out.println("Scelta non valida.");
            }
        }
    }

    private void menuBigliettaio(SessioneUtente sessione) {
        boolean logged = true;
        while (logged) {
            System.out.println("\n--- MENU BIGLIETTAIO (" + sessione.username() + ") ---");
            System.out.println("1. Visualizza prenotazioni in data odierna");
            System.out.println("2. Cerca prenotazioni (codice, cliente, film, date)");
            System.out.println("0. Logout");
            System.out.print("Scelta: ");
            String scelta = scanner.nextLine().trim();

            switch (scelta) {
                case "1" -> visualizzaPrenotazioniOdierne();
                case "2" -> cercaPrenotazioniBigliettaio();
                case "0" -> {
                    eseguiLogout();
                    logged = false;
                }
                default -> System.out.println("Scelta non valida.");
            }
        }
    }

    private void eseguiLogout() {
      try {
          conn.logout();
          System.out.println("Logout effettuato.");
      } catch (ServerException e) {
          System.out.println("Avviso logout: " + e.getMessage());
      } catch (IOException e) {
          System.err.println("Errore di rete durante il logout: " + e.getMessage());
      }
    }

    private void eseguiRicercaProiezioni(SessioneUtente sessione) {
        System.out.println("\n--- RICERCA PROIEZIONI (lascia vuoto per non filtrare) ---");
        System.out.print("Titolo film (anche parziale): ");
        String titolo = scanner.nextLine().trim();
        System.out.print("Genere / tipologia: ");
        String genere = scanner.nextLine().trim();
        System.out.print("Data da (YYYY-MM-DD): ");
        String dataDa = scanner.nextLine().trim();
        System.out.print("Data a (YYYY-MM-DD): ");
        String dataA = scanner.nextLine().trim();
        System.out.print("Prezzo minimo (EUR): ");
        String prezzoMin = scanner.nextLine().trim();
        System.out.print("Prezzo massimo (EUR): ");
        String prezzoMax = scanner.nextLine().trim();
        System.out.print("Solo proiezioni future? (S/n): ");
        String futureAns = scanner.nextLine().trim();
        String tempoFiltro = "n".equalsIgnoreCase(futureAns) ? "0" : "1";

        try {
            List<ProiezioneInfo> proiezioni = conn.cercaProiezioni(titolo, genere, dataDa, dataA, prezzoMin, prezzoMax, tempoFiltro);
            stampaListaProiezioni(proiezioni);
            if (!proiezioni.isEmpty()) {
                selezionaEDettaglioProiezione(sessione);
            }
        } catch (ServerException e) {
            System.out.println("Errore ricerca: " + e.getMessage());
        } catch (IOException e) {
            System.err.println("Errore di rete: " + e.getMessage());
        }
    }

    private void selezionaEDettaglioProiezione(SessioneUtente sessione) {
        Integer id = leggiInteroOpzionale("Inserisci ID proiezione per vedere i dettagli (invio per tornare): ");
        if (id == null) {
            return;
        }
        try {
            ProiezioneInfo p = conn.visualizzaProiezione(id);
            stampaDettaglioProiezione(p);
            if (sessione != null && sessione.ruolo() == Ruolo.CLIENTE) {
                System.out.print("Vuoi prenotare biglietti per questa proiezione? (s/N): ");
                if ("s".equalsIgnoreCase(scanner.nextLine().trim())) {
                    creaPrenotazionePerProiezione(sessione, p);
                }
            }
        } catch (ServerException e) {
            System.out.println("Errore: " + e.getMessage());
        } catch (IOException e) {
            System.err.println("Errore di rete: " + e.getMessage());
        }
    }

    private void creaPrenotazionePerProiezione(SessioneUtente sessione, ProiezioneInfo p) {
        Integer numBiglietti = leggiInteroOpzionale("Numero di biglietti da prenotare: ");
        if (numBiglietti == null || numBiglietti <= 0) {
            System.out.println("Numero di biglietti non valido.");
            return;
        }
        try {
            String[] res = conn.creaPrenotazione(sessione.username(), p.idProiezione(), numBiglietti);
            System.out.println("Prenotazione confermata! Codice univoco: " + res[0]
                    + " | Totale: EUR " + res[1]);
        } catch (ServerException e) {
            System.out.println("Prenotazione rifiutata: " + e.getMessage());
        } catch (IOException e) {
            System.err.println("Errore di rete: " + e.getMessage());
        }
    }

    private void mostraTuttePrenotazioniCliente(SessioneUtente sessione) {
        try {
            List<PrenotazioneClienteInfo> lista = conn.miePrenotazioni(sessione.username());
            System.out.println("\n--- TUTTE LE MIE PRENOTAZIONI ---");
            stampaListaPrenotazioniCliente(lista);
        } catch (ServerException e) {
            System.out.println("Errore: " + e.getMessage());
        } catch (IOException e) {
            System.err.println("Errore di rete: " + e.getMessage());
        }
    }

    private void gestisciPrenotazioniAttiveCliente(SessioneUtente sessione) {
        try {
            List<PrenotazioneClienteInfo> tutte = conn.miePrenotazioni(sessione.username());
            LocalDateTime now = LocalDateTime.now();
            List<PrenotazioneClienteInfo> attive = new ArrayList<>();
            for (PrenotazioneClienteInfo pr : tutte) {
                if (parseTimestampSafe(pr.dataOraProiezione()).isAfter(now)) {
                    attive.add(pr);
                }
            }

            System.out.println("\n--- PRENOTAZIONI ATTIVE (FUTURE) ---");
            stampaListaPrenotazioniCliente(attive);
            if (attive.isEmpty()) {
                return;
            }

            System.out.print("Azione (M = Modifica data/proiezione, C = Cancella, Invio = Indietro): ");
            String azione = scanner.nextLine().trim().toUpperCase();
            if ("M".equals(azione)) {
                System.out.print("Codice prenotazione da modificare: ");
                String codice = scanner.nextLine().trim().toUpperCase();
                if (codice.isEmpty()) {
                  System.out.println("Codice prenotazione non valido.");
                  return;
                }
                System.out.print("Cerca nuova proiezione per titolo (invio per tutte le future): ");
                String titolo = scanner.nextLine().trim();
                List<ProiezioneInfo> future = conn.cercaProiezioni(titolo, "", "", "", "", "", "1");
                stampaListaProiezioni(future);
                if (future.isEmpty()) {
                    return;
                }
                Integer nuovoId = leggiInteroOpzionale("Inserisci ID della nuova proiezione: ");
                if (nuovoId == null) {
                    return;
                }
                String[] res = conn.modificaPrenotazione(sessione.username(), codice, nuovoId);
                System.out.println("Prenotazione " + res[0] + " aggiornata! Nuovo totale: EUR " + res[1]);
            } else if ("C".equals(azione)) {
                System.out.print("Codice prenotazione da cancellare: ");
                String codice = scanner.nextLine().trim().toUpperCase();
                if (codice.isEmpty()) {
                  System.out.println("Codice prenotazione non valido.");
                  return;
                }
                String msg = conn.cancellaPrenotazione(sessione.username(), codice);
                System.out.println("OK: " + msg);
            } else if (!azione.isEmpty()) {
              System.out.println("Azione non riconosciuta.");
            }
        } catch (ServerException e) {
            System.out.println("Operazione non riuscita: " + e.getMessage());
        } catch (IOException e) {
            System.err.println("Errore di rete: " + e.getMessage());
        }
    }

    private void inserisciNuovaProiezione() {
        System.out.println("\n--- INSERISCI NUOVA PROIEZIONE ---");
        System.out.print("Titolo film: ");
        String titolo = scanner.nextLine().trim();
        System.out.print("Genere: ");
        String genere = scanner.nextLine().trim();
        System.out.print("Regista: ");
        String regista = scanner.nextLine().trim();
        Integer anno = leggiInteroOpzionale("Anno di uscita: ");
        Integer durata = leggiInteroOpzionale("Durata (minuti): ");
        Integer etaMinima = leggiInteroOpzionale("Eta minima (0 se per tutti): ");
        System.out.print("Data e ora proiezione (YYYY-MM-DD HH:MM): ");
        String dataOra = scanner.nextLine().trim();
        Double prezzo = leggiDoubleOpzionale("Costo biglietto (EUR): ");

        if (anno == null || durata == null || etaMinima == null || prezzo == null) {
            System.out.println("Dati numerici mancanti o non validi.");
            return;
        }
        try {
            String msg = conn.aggiungiProiezione(titolo, genere, regista, anno, durata, etaMinima, dataOra, prezzo);
            System.out.println("OK: " + msg);
        } catch (ServerException e) {
            System.out.println("Errore inserimento: " + e.getMessage());
        } catch (IOException e) {
            System.err.println("Errore di rete: " + e.getMessage());
        }
    }

    private void gestisciProiezioniPianificate() {
        try {
            System.out.print("Filtra per titolo (invio per tutte le proiezioni future): ");
            String titolo = scanner.nextLine().trim();
            List<ProiezioneInfo> future = conn.cercaProiezioni(titolo, "", "", "", "", "", "1");
            System.out.println("\n--- PROIEZIONI PIANIFICATE (FUTURE) ---");
            stampaListaProiezioni(future);
            if (future.isEmpty()) {
                return;
            }

            System.out.print("Azione (M = Modifica, E = Elimina, S = Statistiche, Invio = Indietro): ");
            String azione = scanner.nextLine().trim().toUpperCase();
            if (azione.isEmpty()) {
                return;
            }
            Integer id = leggiInteroOpzionale("ID proiezione: ");
            if (id == null) {
                return;
            }

            switch (azione) {
                case "M" -> {
                    System.out.print("Nuova data e ora (YYYY-MM-DD HH:MM): ");
                    String nuovaDataOra = scanner.nextLine().trim();
                    System.out.print("Nuovo prezzo (invio per lasciare invariato): ");
                    String nuovoPrezzo = scanner.nextLine().trim();
                    System.out.println("OK: " + conn.modificaProiezione(id, nuovaDataOra, nuovoPrezzo));
                }
                case "E" -> System.out.println("OK: " + conn.eliminaProiezione(id));
                case "S" -> stampaStatistiche(conn.statisticheProiezione(id));
                default -> System.out.println("Azione non riconosciuta.");
            }
        } catch (ServerException e) {
            System.out.println("Operazione non riuscita: " + e.getMessage());
        } catch (IOException e) {
            System.err.println("Errore di rete: " + e.getMessage());
        }
    }

    private void visualizzaProiezioniStoriche() {
        try {
            System.out.print("Filtra per titolo (invio per tutte le proiezioni storiche): ");
            String titolo = scanner.nextLine().trim();
            List<ProiezioneInfo> passate = conn.cercaProiezioni(titolo, "", "", "", "", "", "2");
            System.out.println("\n--- PROIEZIONI STORICHE (PASSATE) ---");
            stampaListaProiezioni(passate);
            if (passate.isEmpty()) {
                return;
            }
            Integer id = leggiInteroOpzionale("Inserisci ID proiezione per statistiche (invio per tornare): ");
            if (id != null) {
                stampaStatistiche(conn.statisticheProiezione(id));
            }
        } catch (ServerException e) {
            System.out.println("Errore: " + e.getMessage());
        } catch (IOException e) {
            System.err.println("Errore di rete: " + e.getMessage());
        }
    }

    private void visualizzaPrenotazioniOdierne() {
        String oggi = LocalDate.now().toString();
        try {
            List<PrenotazioneBigliettaioInfo> lista = conn.cercaPrenotazioni("", "", "", oggi, oggi);
            System.out.println("\n--- PRENOTAZIONI IN DATA ODIERNA (" + oggi + ") ---");
            stampaListaPrenotazioniBigliettaio(lista);
            selezionaDettaglioPrenotazioneBigliettaio(lista);
        } catch (ServerException e) {
            System.out.println("Errore: " + e.getMessage());
        } catch (IOException e) {
            System.err.println("Errore di rete: " + e.getMessage());
        }
    }

    private void cercaPrenotazioniBigliettaio() {
        System.out.println("\n--- CERCA PRENOTAZIONI (lascia vuoto per non filtrare) ---");
        System.out.print("Codice prenotazione: ");
        String codice = scanner.nextLine().trim();
        System.out.print("Nome e/o cognome cliente: ");
        String nomeCognome = scanner.nextLine().trim();
        System.out.print("Titolo film (anche parziale): ");
        String titolo = scanner.nextLine().trim();
        System.out.print("Data proiezione da (YYYY-MM-DD): ");
        String dataDa = scanner.nextLine().trim();
        System.out.print("Data proiezione a (YYYY-MM-DD): ");
        String dataA = scanner.nextLine().trim();

        try {
            List<PrenotazioneBigliettaioInfo> lista = conn.cercaPrenotazioni(codice, nomeCognome, titolo, dataDa, dataA);
            stampaListaPrenotazioniBigliettaio(lista);
            selezionaDettaglioPrenotazioneBigliettaio(lista);
        } catch (ServerException e) {
            System.out.println("Errore ricerca: " + e.getMessage());
        } catch (IOException e) {
            System.err.println("Errore di rete: " + e.getMessage());
        }
    }

    private void selezionaDettaglioPrenotazioneBigliettaio(List<PrenotazioneBigliettaioInfo> lista) {
        if (lista.isEmpty()) {
            return;
        }
        System.out.print("Inserisci codice prenotazione per i dettagli (invio per tornare): ");
        String codice = scanner.nextLine().trim().toUpperCase();
        if (codice.isEmpty()) {
            return;
        }
        for (PrenotazioneBigliettaioInfo p : lista) {
            if (p.codiceUnivoco().equalsIgnoreCase(codice)) {
                System.out.println("\n--- DETTAGLIO PRENOTAZIONE ---");
                System.out.println("Codice prenotazione : " + p.codiceUnivoco());
                System.out.println("Cliente             : " + p.nomeCompleto() + " (" + p.usernameCliente() + ")");
                System.out.println("Film                : " + p.titoloFilm());
                System.out.println("Data e ora          : " + p.dataOraProiezione());
                System.out.println("Numero biglietti    : " + p.numeroBiglietti());
                System.out.println("Costo unitario      : EUR " + p.costoUnitario());
                System.out.println("Costo totale        : EUR " + p.costoTotale());
                return;
            }
        }
        System.out.println("Codice non presente nell'elenco visualizzato.");
    }

    private void stampaListaProiezioni(List<ProiezioneInfo> proiezioni) {
        if (proiezioni.isEmpty()) {
            System.out.println("Nessuna proiezione trovata.");
            return;
        }
        System.out.printf("%-6s | %-32s | %-12s | %-19s | %-7s | %-6s%n",
                "ID", "Titolo", "Genere", "Data/Ora", "Prezzo", "Posti");
        System.out.println("-".repeat(95));
        for (ProiezioneInfo p : proiezioni) {
            String titoloCut = p.titolo().length() > 32 ? p.titolo().substring(0, 29) + "..." : p.titolo();
            String genereCut = p.genere().length() > 12 ? p.genere().substring(0, 9) + "..." : p.genere();
            String dataCut = p.dataOra().length() > 19 ? p.dataOra().substring(0, 19) : p.dataOra();
            System.out.printf("%-6d | %-32s | %-12s | %-19s | EUR %-4s | %-6d%n",
                    p.idProiezione(), titoloCut, genereCut, dataCut, p.prezzoBiglietto(), p.postiDisponibili());
        }
    }

    private void stampaDettaglioProiezione(ProiezioneInfo p) {
        System.out.println("\n--- DETTAGLIO PROIEZIONE #" + p.idProiezione() + " ---");
        System.out.println("Titolo        : " + p.titolo() + " (" + p.anno() + ")");
        System.out.println("Genere        : " + p.genere());
        System.out.println("Regista       : " + p.regista());
        System.out.println("Durata        : " + p.durataMinuti() + " min");
        System.out.println("Eta minima    : " + (p.etaMinima() == 0 ? "Per tutti" : "VM" + p.etaMinima()));
        System.out.println("Data e ora    : " + p.dataOra());
        System.out.println("Costo         : EUR " + p.prezzoBiglietto());
        System.out.println("Posti liberi  : " + p.postiDisponibili() + " / 200");
    }

    private void stampaListaPrenotazioniCliente(List<PrenotazioneClienteInfo> lista) {
        if (lista.isEmpty()) {
            System.out.println("Nessuna prenotazione trovata.");
            return;
        }
        System.out.printf("%-10s | %-30s | %-19s | %-5s | %-7s | %-7s%n",
                "Codice", "Film", "Data/Ora", "Bigl.", "Unit.", "Totale");
        System.out.println("-".repeat(92));
        for (PrenotazioneClienteInfo pr : lista) {
            String titoloCut = pr.titoloFilm().length() > 30 ? pr.titoloFilm().substring(0, 27) + "..." : pr.titoloFilm();
            String dataCut = pr.dataOraProiezione().length() > 19
                    ? pr.dataOraProiezione().substring(0, 19) : pr.dataOraProiezione();
            System.out.printf("%-10s | %-30s | %-19s | %-5d | EUR %-4s | EUR %-4s%n",
                    pr.codiceUnivoco(), titoloCut, dataCut, pr.numeroBiglietti(),
                    pr.costoUnitario(), pr.costoTotale());
        }
    }

    private void stampaListaPrenotazioniBigliettaio(List<PrenotazioneBigliettaioInfo> lista) {
        if (lista.isEmpty()) {
            System.out.println("Nessuna prenotazione trovata.");
            return;
        }
        System.out.printf("%-10s | %-22s | %-26s | %-19s | %-5s | %-7s%n",
                "Codice", "Cliente", "Film", "Data/Ora", "Bigl.", "Totale");
        System.out.println("-".repeat(102));
        for (PrenotazioneBigliettaioInfo pr : lista) {
            String cliCut = pr.nomeCompleto().length() > 22 ? pr.nomeCompleto().substring(0, 19) + "..." : pr.nomeCompleto();
            String filmCut = pr.titoloFilm().length() > 26 ? pr.titoloFilm().substring(0, 23) + "..." : pr.titoloFilm();
            String dataCut = pr.dataOraProiezione().length() > 19
                    ? pr.dataOraProiezione().substring(0, 19) : pr.dataOraProiezione();
            System.out.printf("%-10s | %-22s | %-26s | %-19s | %-5d | EUR %-4s%n",
                    pr.codiceUnivoco(), cliCut, filmCut, dataCut, pr.numeroBiglietti(), pr.costoTotale());
        }
    }

    private void stampaStatistiche(StatisticheInfo s) {
        System.out.println("\n--- STATISTICHE PROIEZIONE ---");
        System.out.println("Film              : " + s.titolo());
        System.out.println("Data e ora        : " + s.dataOra());
        System.out.println("Posti disponibili : " + s.postiDisponibili() + " / 200");
        System.out.println("Biglietti venduti : " + s.bigliettiVenduti());
        System.out.println("Incasso totale    : EUR " + s.incassoTotale());
    }

    private Integer leggiInteroOpzionale(String prompt) {
        System.out.print(prompt);
        String val = scanner.nextLine().trim();
        if (val.isEmpty()) {
            return null;
        }
        try {
            return Integer.parseInt(val);
        } catch (NumberFormatException e) {
            System.out.println("Valore intero non valido.");
            return null;
        }
    }

    private Double leggiDoubleOpzionale(String prompt) {
        System.out.print(prompt);
        String val = scanner.nextLine().trim().replace(",", ".");
        if (val.isEmpty()) {
            return null;
        }
        try {
            double valore = Double.parseDouble(val);
        if (!Double.isFinite(valore)) {
            System.out.println("Valore numerico non valido.");
            return null;
        }
        return valore;
        } catch (NumberFormatException e) {
            System.out.println("Valore numerico non valido.");
            return null;
        }
    }

    private LocalDateTime parseTimestampSafe(String ts) {
        try {
            return Timestamp.valueOf(ts).toLocalDateTime();
        } catch (IllegalArgumentException e) {
            return LocalDateTime.MIN;
        }
    }
}
