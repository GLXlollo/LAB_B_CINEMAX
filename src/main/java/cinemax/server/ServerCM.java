/*
Costantini Marco , 762497 , VA
Colombo Davide , 760761 , VA
Bonza Lorenzo , 760667 , VA
*/
package cinemax.server;

import java.io.BufferedReader;
import java.io.Console;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.sql.Connection;
import java.sql.Date;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.Period;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Scanner;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Server centrale dell'applicazione CineMax.
 * Gestisce richieste concorrenti da client tramite Socket TCP e interagisce
 * con il database PostgreSQL dbCM garantendo consistenza transazionale.
 *
 * @author Costantini Marco
 * @author Colombo Davide
 * @author Bonza Lorenzo
 */
public class ServerCM {

    /** Porta TCP predefinita su cui ascolta il server, salvata in <code>DEFAULT_PORT</code>. */
    private static final int DEFAULT_PORT = 12345;
    /** Alfabeto consentito per i codici prenotazione, salvato in <code>ALFANUMERICO</code>. */
    private static final String ALFANUMERICO = "ABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789";
    /** Generatore crittografico casuale per i codici univoci salvato in <code>RANDOM</code>. */
    private static final SecureRandom RANDOM = new SecureRandom();

    /** Prezzo massimo ammissibile per un biglietto salvato in <code>MAX_PREZZO</code>. */
    private static final double MAX_PREZZO = 9999.99;
    /** Durata massima ammissibile per un film in minuti salvata in <code>MAX_DURATA_MINUTI</code>. */
    private static final int MAX_DURATA_MINUTI = 1440;
    /** Eta minima massima configurabile salvata in <code>MAX_ETA_MINIMA</code>. */
    private static final int MAX_ETA_MINIMA = 21;

    /** Formattatore rigoroso <code>DATA_FMT</code> per le date {@code YYYY-MM-DD}. */
    private static final DateTimeFormatter DATA_FMT =
            DateTimeFormatter.ofPattern("uuuu-MM-dd").withResolverStyle(ResolverStyle.STRICT);
    /** Formattatore rigoroso <code>DATA_ORA_FMT</code> per i timestamp {@code YYYY-MM-DD HH:MM:SS}. */
    private static final DateTimeFormatter DATA_ORA_FMT =
            DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm:ss").withResolverStyle(ResolverStyle.STRICT);
    /** Formattatore rigoroso <code>DATA_ORA_SHORT_FMT</code> per i timestamp {@code YYYY-MM-DD HH:MM}. */
    private static final DateTimeFormatter DATA_ORA_SHORT_FMT =
            DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm").withResolverStyle(ResolverStyle.STRICT);

    /** URL JDBC del database PostgreSQL salvato in <code>dbUrl</code>. */
    private static String dbUrl;
    /** Username di accesso a PostgreSQL salvato in <code>dbUser</code>. */
    private static String dbUser;
    /** Password di accesso a PostgreSQL salvata in <code>dbPassword</code>. */
    private static String dbPassword;

    /**
     * Punto di ingresso del server CineMax.
     * Richiede i parametri di connessione a PostgreSQL e avvia il ServerSocket.
     *
     * @param args argomenti da riga di comando (non utilizzati)
     */
    public static void main(String[] args) {
        Scanner scanner = new Scanner(System.in);
        System.out.println("=== AVVIO SERVER CINEMAX ===");
        System.out.print("Host PostgreSQL (invio per localhost): ");
        String host = scanner.nextLine().trim();
        if (host.isEmpty()) host = "localhost";

        System.out.print("Username PostgreSQL (invio per postgres): ");
        dbUser = scanner.nextLine().trim();
        if (dbUser.isEmpty()) dbUser = "postgres";

        Console console = System.console();
        if (console != null) {
            char[] pwd = console.readPassword("Password PostgreSQL: ");
            dbPassword = pwd == null ? "" : new String(pwd);
        } else {
            System.out.print("Password PostgreSQL: ");
            dbPassword = scanner.nextLine().trim();
        }

        int port = DEFAULT_PORT;
        while (true) {
            System.out.print("Porta TCP Server (invio per " + DEFAULT_PORT + "): ");
            String portStr = scanner.nextLine().trim();
            if (portStr.isEmpty()) {
                break;
            }
            try {
                int candidata = Integer.parseInt(portStr);
                if (candidata >= 1 && candidata <= 65535) {
                    port = candidata;
                    break;
                }
                System.out.println("La porta deve essere compresa tra 1 e 65535.");
            } catch (NumberFormatException e) {
                System.out.println("Valore porta non valido. Inserire un numero intero.");
            }
        }

        dbUrl = "jdbc:postgresql://" + host + ":5432/dbCM";

        // Verifica preliminare della connessione al database
        try (Connection testConn = getConnection()) {
            System.out.println("Connessione a PostgreSQL (dbCM) riuscita!");
        } catch (SQLException e) {
            System.err.println("Errore di connessione al database: " + e.getMessage());
            return;
        } finally {
            scanner.close();
        }   

        ExecutorService pool = Executors.newCachedThreadPool();
        try (ServerSocket serverSocket = new ServerSocket(port)) {
            System.out.println("ServerCM in ascolto sulla porta " + port + "...");
            while (true) {
                Socket clientSocket = serverSocket.accept();
                System.out.println("Nuovo client connesso: " + clientSocket.getRemoteSocketAddress());
                pool.execute(new ClientHandler(clientSocket));
            }
        } catch (IOException e) {
            System.err.println("Errore del ServerSocket: " + e.getMessage());
        } finally {
            pool.shutdown();
        }
    }

    /**
     * Crea una nuova connessione JDBC verso il database dbCM.
     *
     * @return oggetto Connection attivo
     * @throws SQLException in caso di errore di connessione
     */
    public static Connection getConnection() throws SQLException {
        return DriverManager.getConnection(dbUrl, dbUser, dbPassword);
    }

    /**
     * Calcola l'hash SHA-256 esadecimale di una stringa.
     *
     * @param input testo in chiaro
     * @return stringa esadecimale SHA-256
     */
    public static String sha256(String input) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] hash = md.digest(input.getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder();
            for (byte b : hash) {
                hex.append(String.format("%02x", b));
            }
            return hex.toString();
        } catch (Exception e) {
            throw new RuntimeException("Errore algoritmo SHA-256", e);
        }
    }

    /**
     * Genera un codice univoco alfanumerico di 8 caratteri per le prenotazioni.
     *
     * @return codice di 8 caratteri maiuscoli
     */
    private static String generaCodiceUnivoco() {
        StringBuilder sb = new StringBuilder(8);
        for (int i = 0; i < 8; i++) {
            sb.append(ALFANUMERICO.charAt(RANDOM.nextInt(ALFANUMERICO.length())));
        }
        return sb.toString();
    }

    private static String generaCodiceUnivocoUnico(Connection conn) throws SQLException {
        String checkSql = "SELECT 1 FROM prenotazioni WHERE codice_univoco = ?";
        try (PreparedStatement ps = conn.prepareStatement(checkSql)) {
            for (int tentativo = 0; tentativo < 10; tentativo++) {
                String codice = generaCodiceUnivoco();
                ps.setString(1, codice);
                try (ResultSet rs = ps.executeQuery()) {
                    if (!rs.next()) {
                        return codice;
                    }
                }
            }
        }
        throw new SQLException("Impossibile generare un codice prenotazione univoco");
    }

    private static LocalDate parseData(String valore) {
        return LocalDate.parse(valore, DATA_FMT);
    }

    private static LocalDateTime parseDataOra(String valore) {
        if (valore.length() == 16) {
            return LocalDateTime.parse(valore, DATA_ORA_SHORT_FMT);
        }
        if (valore.length() == 19) {
            return LocalDateTime.parse(valore, DATA_ORA_FMT);
        }
        throw new DateTimeParseException("Formato data/ora non valido", valore, 0);
    }

    private static String sanitizzaCampo(String valore) {
        if (valore == null) {
            return "";
        }
        return valore.replace(";", ",").replace("|", "/").replace("\n", " ").replace("\r", " ");
    }

    /**
     * Esegue l'escape dei caratteri jolly SQL ({@code \}, {@code %}, {@code _})
     * per le query {@code LIKE ... ESCAPE '\'}.
     *
     * @param valore testo inserito dall'utente
     * @return stringa sicura per l'uso dentro un pattern {@code LIKE}
     */
    private static String escapeLike(String valore) {
        return valore.replace("\\", "\\\\")
                .replace("%", "\\%")
                .replace("_", "\\_");
    }

    /**
     * Gestore dedicato a ciascun client connesso al server.
     */
    private static class ClientHandler implements Runnable {

        /** Socket TCP del client gestito salvato in <code>socket</code>. */
        private final Socket socket;
        /** Username dell'utente autenticato nella sessione salvato in <code>loggedUsername</code>. */
        private String loggedUsername;
        /** Ruolo dell'utente autenticato nella sessione salvato in <code>loggedRuolo</code>. */
        private String loggedRuolo;

        /**
         * Costruisce un handler per il socket del client specificato.
         *
         * @param socket socket del client connesso
         */
        public ClientHandler(Socket socket) {
            this.socket = socket;
        }

        @Override
        public void run() {
            try (BufferedReader in = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
                 PrintWriter out = new PrintWriter(new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8), true)) {

                String richiesta;
                while ((richiesta = in.readLine()) != null) {
                    if (richiesta.equalsIgnoreCase("QUIT")) {
                        out.println("OK|Arrivederci");
                        break;
                    }
                    elaboraRichiesta(richiesta, out);
                }
            } catch (IOException e) {
                System.out.println("Client disconnesso: " + socket.getRemoteSocketAddress());
            } finally {
                try {
                    socket.close();
                } catch (IOException ignored) {
                }
            }
        }

        private boolean verificaRuolo(String ruoloRichiesto, PrintWriter out) {
            if (loggedUsername == null || loggedRuolo == null) {
                out.println("ERR|Autenticazione richiesta");
                return false;
            }
            if (!ruoloRichiesto.equals(loggedRuolo)) {
                out.println("ERR|Permessi insufficienti per questa operazione");
                return false;
            }
            return true;
        }

        private void elaboraRichiesta(String richiesta, PrintWriter out) {
            String[] parti = richiesta.split("\\|", -1);
            String comando = parti[0].toUpperCase(Locale.ROOT);

            try {
                switch (comando) {
                    case "LOGIN":
                        gestisciLogin(parti, out);
                        break;
                    case "LOGOUT":
                        loggedUsername = null;
                        loggedRuolo = null;
                        out.println("OK|Logout effettuato");
                        break;
                    case "REGISTER":
                        gestisciRegistrazione(parti, out);
                        break;
                    case "IMPOSTA_DATA_NASCITA":
                        gestisciImpostaDataNascita(parti, out);
                        break;
                    case "CERCA_PROIEZIONI":
                        gestisciCercaProiezioni(parti, out);
                        break;
                    case "VISUALIZZA_PROIEZIONE":
                        gestisciVisualizzaProiezione(parti, out);
                        break;
                    case "PRENOTA":
                        gestisciPrenotazione(parti, out);
                        break;
                    case "MIE_PRENOTAZIONI":
                        gestisciMiePrenotazioni(parti, out);
                        break;
                    case "MODIFICA_PRENOTAZIONE":
                        gestisciModificaPrenotazione(parti, out);
                        break;
                    case "CANCELLA_PRENOTAZIONE":
                        gestisciCancellaPrenotazione(parti, out);
                        break;
                    case "AGGIUNGI_PROIEZIONE":
                        gestisciAggiungiProiezione(parti, out);
                        break;
                    case "MODIFICA_PROIEZIONE":
                        gestisciModificaProiezione(parti, out);
                        break;
                    case "ELIMINA_PROIEZIONE":
                        gestisciEliminaProiezione(parti, out);
                        break;
                    case "VERIFICA_CODICE":
                        gestisciVerificaCodice(parti, out);
                        break;
                    case "CERCA_PRENOTAZIONI":
                        gestisciCercaPrenotazioni(parti, out);
                        break;
                    case "STATISTICHE_PROIEZIONE":
                        gestisciStatisticheProiezione(parti, out);
                        break;
                    case "ORARIO_SERVER":
                        out.println("OK|" + LocalDateTime.now().format(DATA_ORA_FMT));
                        break;
                    default:
                        out.println("ERR|Comando non riconosciuto: " + comando);
                }
            } catch (Exception e) {
                System.err.println("Errore interno server: " + e.getMessage());
                out.println("ERR|Errore interno del server");
            }
        }

        private void gestisciLogin(String[] parti, PrintWriter out) throws SQLException {
            if (parti.length < 3) {
                out.println("ERR|Parametri login mancanti");
                return;
            }
            loggedUsername = null;
            loggedRuolo = null;
            String username = parti[1].trim();
            String passwordHash = sha256(parti[2]);

            String sql = "SELECT ruolo, nome, cognome, data_nascita FROM utenti WHERE username = ? AND password_cifrata = ?";
            try (Connection conn = getConnection();
                 PreparedStatement ps = conn.prepareStatement(sql)) {
                ps.setString(1, username);
                ps.setString(2, passwordHash);
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) {
                        loggedUsername = username;
                        loggedRuolo = rs.getString("ruolo");
                        String hasDataNascita = rs.getDate("data_nascita") != null ? "1" : "0";
                        out.println("OK|" + loggedRuolo + "|"
                                + sanitizzaCampo(rs.getString("nome")) + "|"
                                + sanitizzaCampo(rs.getString("cognome")) + "|"
                                + hasDataNascita);
                    } else {
                        out.println("ERR|Credenziali non valide");
                    }
                }
            }
        }

        private void gestisciImpostaDataNascita(String[] parti, PrintWriter out) {
            if (!verificaRuolo("CLIENTE", out)) {
                return;
            }
            if (parti.length < 3) {
                out.println("ERR|Parametri mancanti");
                return;
            }
            String username = parti[1].trim();
            if (!loggedUsername.equals(username)) {
                out.println("ERR|Utente non corrispondente alla sessione attiva");
                return;
            }
            String dataNascitaStr = parti[2].trim();
            if (dataNascitaStr.isEmpty()) {
                out.println("ERR|Inserire la data di nascita (YYYY-MM-DD)");
                return;
            }

            LocalDate dataNascita;
            try {
                dataNascita = parseData(dataNascitaStr);
            } catch (DateTimeParseException e) {
                out.println("ERR|Formato data non valido (usare YYYY-MM-DD)");
                return;
            }
            if (dataNascita.isAfter(LocalDate.now())) {
                out.println("ERR|La data di nascita non può essere nel futuro");
                return;
            }
            if (dataNascita.getYear() < 1900) {
                out.println("ERR|La data di nascita deve essere dal 1900 in poi");
                return;
            }

            String sql = "UPDATE utenti SET data_nascita = ? WHERE username = ? AND data_nascita IS NULL";
            try (Connection conn = getConnection();
                 PreparedStatement ps = conn.prepareStatement(sql)) {
                ps.setDate(1, Date.valueOf(dataNascita));
                ps.setString(2, username);
                if (ps.executeUpdate() > 0) {
                    out.println("OK|Data di nascita salvata correttamente");
                    return;
                }
                try (PreparedStatement psCheck = conn.prepareStatement(
                        "SELECT 1 FROM utenti WHERE username = ?")) {
                    psCheck.setString(1, username);
                    try (ResultSet rs = psCheck.executeQuery()) {
                        if (rs.next()) {
                            out.println("ERR|La data di nascita è già impostata per questo account e non può essere modificata");
                        } else {
                            out.println("ERR|Utente non trovato");
                        }
                    }
                }
            } catch (SQLException e) {
                if ("P0001".equals(e.getSQLState()) || "23514".equals(e.getSQLState())) {
                    out.println("ERR|Data di nascita non valida secondo i vincoli del database");
                } else {
                    System.err.println("Errore aggiornamento data di nascita: " + e.getMessage());
                    out.println("ERR|Errore durante il salvataggio della data di nascita");
                }
            }
        }

        private void gestisciRegistrazione(String[] parti, PrintWriter out) throws SQLException {
            if (parti.length < 7) {
                out.println("ERR|Parametri registrazione mancanti");
                return;
            }
            String username = parti[1].trim();
            String nome = parti[2].trim();
            String cognome = parti[3].trim();
            String passwordRaw = parti[4];
            String dataNascitaStr = parti[5].trim();
            String domicilio = parti[6].trim();

            if (username.isEmpty() || nome.isEmpty() || cognome.isEmpty()
                    || passwordRaw.trim().isEmpty() || domicilio.isEmpty()) {
                out.println("ERR|Compilare tutti i campi obbligatori (password non di soli spazi)");
                return;
            }
            if (username.contains(";") || username.contains("|") || username.matches(".*\\s+.*")) {
                out.println("ERR|Lo username non puo contenere spazi, '|' o ';'");
                return;
            }
            if (username.length() > 50 || nome.length() > 100 || cognome.length() > 100 || domicilio.length() > 150) {
                out.println("ERR|Uno o piu campi superano la lunghezza massima consentita");
                return;
            }

            LocalDate dataNascita = null;
            if (!dataNascitaStr.isEmpty()) {
                try {
                    dataNascita = parseData(dataNascitaStr);
                } catch (DateTimeParseException e) {
                    out.println("ERR|Formato data non valido (usare YYYY-MM-DD)");
                    return;
                }
                if (dataNascita.isAfter(LocalDate.now())) {
                    out.println("ERR|La data di nascita non puo essere nel futuro");
                    return;
                }
                if (dataNascita.getYear() < 1900) {
                    out.println("ERR|La data di nascita deve essere dal 1900 in poi");
                    return;
                }
            }

            String passwordHash = sha256(passwordRaw);
            String sql = "INSERT INTO utenti (username, nome, cognome, password_cifrata, data_nascita, luogo_domicilio, ruolo) "
                       + "VALUES (?, ?, ?, ?, ?, ?, 'CLIENTE')";
            try (Connection conn = getConnection();
                 PreparedStatement ps = conn.prepareStatement(sql)) {
                ps.setString(1, username);
                ps.setString(2, nome);
                ps.setString(3, cognome);
                ps.setString(4, passwordHash);
                if (dataNascita == null) {
                    ps.setNull(5, java.sql.Types.DATE);
                } else {
                    ps.setDate(5, Date.valueOf(dataNascita));
                }
                ps.setString(6, domicilio);
                ps.executeUpdate();
                out.println("OK|Registrazione completata con successo");
            } catch (SQLException e) {
                if ("23505".equals(e.getSQLState())) {
                    out.println("ERR|Username gia esistente");
                } else {
                    System.err.println("Errore registrazione: " + e.getMessage());
                    out.println("ERR|Errore durante la registrazione");
                }
            }
        }

        private void gestisciCercaProiezioni(String[] parti, PrintWriter out) throws SQLException {
            final int maxRisultati = 2000;

            String titolo = parti.length > 1 ? parti[1].trim() : "";
            String genere = parti.length > 2 ? parti[2].trim() : "";
            String dataDaStr = parti.length > 3 ? parti[3].trim() : "";
            String dataAStr = parti.length > 4 ? parti[4].trim() : "";
            String prezzoMinStr = parti.length > 5 ? parti[5].trim() : "";
            String prezzoMaxStr = parti.length > 6 ? parti[6].trim() : "";
            String tempoFiltro = parti.length > 7 ? parti[7].trim() : "";

            LocalDate dataDa = null;
            LocalDate dataA = null;
            try {
                if (!dataDaStr.isEmpty()) dataDa = parseData(dataDaStr);
                if (!dataAStr.isEmpty()) dataA = parseData(dataAStr);
            } catch (DateTimeParseException e) {
                out.println("ERR|Formato data non valido (usare YYYY-MM-DD)");
                return;
            }
            if (dataDa != null && dataA != null && dataDa.isAfter(dataA)) {
                out.println("ERR|La data iniziale non può essere successiva alla data finale");
                return;
            }

            Double prezzoMin = null;
            Double prezzoMax = null;
            try {
                if (!prezzoMinStr.isEmpty()) prezzoMin = Double.parseDouble(prezzoMinStr.replace(",", "."));
                if (!prezzoMaxStr.isEmpty()) prezzoMax = Double.parseDouble(prezzoMaxStr.replace(",", "."));
            } catch (NumberFormatException e) {
                out.println("ERR|Prezzo non valido (inserire un valore numerico)");
                return;
            }
            if ((prezzoMin != null && (!Double.isFinite(prezzoMin) || prezzoMin < 0 || prezzoMin > MAX_PREZZO))
                    || (prezzoMax != null && (!Double.isFinite(prezzoMax) || prezzoMax < 0 || prezzoMax > MAX_PREZZO))) {
                out.println("ERR|Il prezzo deve essere compreso tra 0 e " + MAX_PREZZO);
                return;
            }
            if (prezzoMin != null && prezzoMax != null && prezzoMin > prezzoMax) {
                out.println("ERR|Il prezzo minimo non può essere maggiore del prezzo massimo");
                return;
            }

            StringBuilder sql = new StringBuilder(
                "SELECT p.id_proiezione, f.titolo, f.genere, f.regista, f.anno, f.durata_minuti, f.eta_minima, " +
                "p.data_ora_proiezione, p.prezzo_biglietto, p.posti_disponibili " +
                "FROM proiezioni p JOIN film f ON p.id_film = f.id_film WHERE 1=1 "
            );

            if (!titolo.isEmpty()) sql.append("AND LOWER(f.titolo) LIKE LOWER(?) ESCAPE '\\' ");
            if (!genere.isEmpty()) sql.append("AND LOWER(f.genere) LIKE LOWER(?) ESCAPE '\\' ");
            if (dataDa != null) sql.append("AND p.data_ora_proiezione >= ? ");
            if (dataA != null) sql.append("AND p.data_ora_proiezione < ? ");
            if (prezzoMin != null) sql.append("AND p.prezzo_biglietto >= ? ");
            if (prezzoMax != null) sql.append("AND p.prezzo_biglietto <= ? ");
            if ("1".equals(tempoFiltro)) {
                sql.append("AND p.data_ora_proiezione > ? ");
            } else if ("2".equals(tempoFiltro)) {
                sql.append("AND p.data_ora_proiezione <= ? ");
            }

            sql.append("2".equals(tempoFiltro)
                    ? "ORDER BY p.data_ora_proiezione DESC LIMIT ?"
                    : "ORDER BY p.data_ora_proiezione ASC LIMIT ?");

            LocalDateTime adesso = LocalDateTime.now();
            boolean troncato = false;
            List<String> righe = new ArrayList<>();
            try (Connection conn = getConnection();
                 PreparedStatement ps = conn.prepareStatement(sql.toString())) {
                int idx = 1;
                if (!titolo.isEmpty()) ps.setString(idx++, "%" + escapeLike(titolo) + "%");
                if (!genere.isEmpty()) ps.setString(idx++, "%" + escapeLike(genere) + "%");
                if (dataDa != null) ps.setTimestamp(idx++, Timestamp.valueOf(dataDa.atStartOfDay()));
                if (dataA != null) ps.setTimestamp(idx++, Timestamp.valueOf(dataA.plusDays(1).atStartOfDay()));
                if (prezzoMin != null) ps.setDouble(idx++, prezzoMin);
                if (prezzoMax != null) ps.setDouble(idx++, prezzoMax);
                if ("1".equals(tempoFiltro) || "2".equals(tempoFiltro)) {
                    ps.setTimestamp(idx++, Timestamp.valueOf(adesso));
                }
                ps.setInt(idx++, maxRisultati + 1);

                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        if (righe.size() < maxRisultati) {
                            righe.add(formattaRigaProiezione(rs));
                        } else {
                            troncato = true;
                            break;
                        }
                    }
                }
            }

            out.println("OK|" + righe.size() + (troncato ? "|TRONCATO" : ""));
            for (String r : righe) {
                out.println(r);
            }
        }

        private void gestisciVisualizzaProiezione(String[] parti, PrintWriter out) throws SQLException {
            if (parti.length < 2) {
                out.println("ERR|ID proiezione mancante");
                return;
            }
            int idProiezione;
        try {
            idProiezione = Integer.parseInt(parti[1].trim());
        } catch (NumberFormatException e) {
            out.println("ERR|ID proiezione non valido");
            return;
        }
            String sql = "SELECT p.id_proiezione, f.titolo, f.genere, f.regista, f.anno, f.durata_minuti, f.eta_minima, "
                       + "p.data_ora_proiezione, p.prezzo_biglietto, p.posti_disponibili "
                       + "FROM proiezioni p JOIN film f ON p.id_film = f.id_film WHERE p.id_proiezione = ?";
            try (Connection conn = getConnection();
                 PreparedStatement ps = conn.prepareStatement(sql)) {
                ps.setInt(1, idProiezione);
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) {
                        out.println("OK|" + formattaRigaProiezione(rs));
                    } else {
                        out.println("ERR|Proiezione non trovata");
                    }
                }
            }
        }

        private String formattaRigaProiezione(ResultSet rs) throws SQLException {
            return String.join(";",
                String.valueOf(rs.getInt("id_proiezione")),
                sanitizzaCampo(rs.getString("titolo")),
                sanitizzaCampo(rs.getString("genere")),
                sanitizzaCampo(rs.getString("regista")),
                String.valueOf(rs.getInt("anno")),
                String.valueOf(rs.getInt("durata_minuti")),
                String.valueOf(rs.getInt("eta_minima")),
                rs.getTimestamp("data_ora_proiezione").toString(),
                rs.getBigDecimal("prezzo_biglietto").toPlainString(),
                String.valueOf(rs.getInt("posti_disponibili"))
            );
        }

        private void gestisciPrenotazione(String[] parti, PrintWriter out) throws SQLException {
            if (!verificaRuolo("CLIENTE", out)) {
                return;
            }
            if (parti.length < 4) {
                out.println("ERR|Parametri prenotazione mancanti");
                return;
            }
            String username = parti[1].trim();
            if (!loggedUsername.equals(username)) {
                out.println("ERR|Utente non corrispondente alla sessione attiva");
                return;
            }
            int idProiezione;
            int numBiglietti;
            try {
                idProiezione = Integer.parseInt(parti[2].trim());
                numBiglietti = Integer.parseInt(parti[3].trim());
            } catch (NumberFormatException e) {
                out.println("ERR|ID proiezione o numero biglietti non valido");
                return;
            }

            if (numBiglietti <= 0) {
                out.println("ERR|Il numero di biglietti deve essere maggiore di zero");
                return;
            }

            try (Connection conn = getConnection()) {
                conn.setAutoCommit(false);
                try {
                    // 1. Recupera data di nascita del cliente
                    Date dataNascita = null;
                    try (PreparedStatement psUser = conn.prepareStatement("SELECT data_nascita FROM utenti WHERE username = ?")) {
                        psUser.setString(1, username);
                        try (ResultSet rsUser = psUser.executeQuery()) {
                            if (!rsUser.next()) {
                                conn.rollback();
                                out.println("ERR|Utente non trovato");
                                return;
                            }
                            dataNascita = rsUser.getDate("data_nascita");
                        }
                    }

                    // 2. Blocca la riga della proiezione per evitare overbooking concorrente
                    String sqlLock = "SELECT p.posti_disponibili, p.prezzo_biglietto, p.data_ora_proiezione, f.eta_minima "
                            + "FROM proiezioni p JOIN film f ON p.id_film = f.id_film "
                            + "WHERE p.id_proiezione = ? FOR UPDATE OF p";
                    int postiDisponibili;
                    BigDecimal prezzoUnitario;
                    Timestamp dataOraProj;
                    int etaMinima;

                    try (PreparedStatement psLock = conn.prepareStatement(sqlLock)) {
                        psLock.setInt(1, idProiezione);
                        try (ResultSet rs = psLock.executeQuery()) {
                            if (!rs.next()) {
                                conn.rollback();
                                out.println("ERR|Proiezione inesistente");
                                return;
                            }
                            postiDisponibili = rs.getInt("posti_disponibili");
                            prezzoUnitario = rs.getBigDecimal("prezzo_biglietto").setScale(2, RoundingMode.HALF_UP);
                            dataOraProj = rs.getTimestamp("data_ora_proiezione");
                            etaMinima = rs.getInt("eta_minima");
                        }
                    }

                    // 3. Controllo proiezione futura ed età minima
                    if (!dataOraProj.toLocalDateTime().isAfter(LocalDateTime.now())) {
                        conn.rollback();
                        out.println("ERR|Impossibile prenotare una proiezione già passata o iniziata");
                        return;
                    }
                    if (etaMinima > 0) {
                        if (dataNascita == null) {
                            conn.rollback();
                            out.println("ERR|Data di nascita obbligatoria per film VM" + etaMinima
                                    + ". Aggiungila dall'Area Cliente ('Imposta data di nascita') per poter prenotare.");
                            return;
                        }
                        LocalDate nascita = dataNascita.toLocalDate();
                        LocalDate dataFilm = dataOraProj.toLocalDateTime().toLocalDate();
                        int eta = Period.between(nascita, dataFilm).getYears();
                        if (eta < etaMinima) {
                            conn.rollback();
                            out.println("ERR|Età minima non raggiunta (richiesti " + etaMinima + " anni)");
                            return;
                        }
                    }

                    // 4. Controllo disponibilità posti
                    if (postiDisponibili < numBiglietti) {
                        conn.rollback();
                        out.println("ERR|Posti insufficienti (disponibili: " + postiDisponibili + ")");
                        return;
                    }

                    // 5. Scala i posti disponibili
                    try (PreparedStatement psUpdate = conn.prepareStatement(
                            "UPDATE proiezioni SET posti_disponibili = posti_disponibili - ? WHERE id_proiezione = ?")) {
                        psUpdate.setInt(1, numBiglietti);
                        psUpdate.setInt(2, idProiezione);
                        psUpdate.executeUpdate();
                    }

                    // 6. Genera codice univoco e inserisce prenotazione
                    String codice = generaCodiceUnivocoUnico(conn);
                    BigDecimal costoTotale = prezzoUnitario
                            .multiply(BigDecimal.valueOf(numBiglietti))
                            .setScale(2, RoundingMode.HALF_UP);

                    String sqlInsert = "INSERT INTO prenotazioni (codice_univoco, username_cliente, id_proiezione, numero_biglietti, costo_unitario, costo_totale) "
                            + "VALUES (?, ?, ?, ?, ?, ?)";
                    try (PreparedStatement psIns = conn.prepareStatement(sqlInsert)) {
                        psIns.setString(1, codice);
                        psIns.setString(2, username);
                        psIns.setInt(3, idProiezione);
                        psIns.setInt(4, numBiglietti);
                        psIns.setBigDecimal(5, prezzoUnitario);
                        psIns.setBigDecimal(6, costoTotale);
                        psIns.executeUpdate();
                    }

                    conn.commit();
                    out.println("OK|" + codice + "|" + costoTotale.toPlainString());
                } catch (Exception e) {
                    conn.rollback();
                    throw e;
                } finally {
                    conn.setAutoCommit(true);
                }
            }
        }

        private void gestisciMiePrenotazioni(String[] parti, PrintWriter out) throws SQLException {
            if (!verificaRuolo("CLIENTE", out)) {
              return;
            }
            if (parti.length < 2) {
                out.println("ERR|Username mancante");
                return;
            }
            String username = parti[1].trim();
            if (!loggedUsername.equals(username)) {
              out.println("ERR|Utente non corrispondente alla sessione attiva");
              return;
            }
            String sql = "SELECT pr.codice_univoco, f.titolo, p.data_ora_proiezione, pr.numero_biglietti, pr.costo_unitario, pr.costo_totale "
                       + "FROM prenotazioni pr "
                       + "JOIN proiezioni p ON pr.id_proiezione = p.id_proiezione "
                       + "JOIN film f ON p.id_film = f.id_film "
                       + "WHERE pr.username_cliente = ? ORDER BY p.data_ora_proiezione DESC";

            List<String> righe = new ArrayList<>();
            try (Connection conn = getConnection();
                 PreparedStatement ps = conn.prepareStatement(sql)) {
                ps.setString(1, username);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        righe.add(String.join(";",
                            sanitizzaCampo(rs.getString("codice_univoco")),
                            sanitizzaCampo(rs.getString("titolo")),
                            rs.getTimestamp("data_ora_proiezione").toString(),
                            String.valueOf(rs.getInt("numero_biglietti")),
                            rs.getBigDecimal("costo_unitario").toPlainString(),
                            rs.getBigDecimal("costo_totale").toPlainString()
                        ));
                    }
                }
            }

            out.println("OK|" + righe.size());
            for (String r : righe) {
                out.println(r);
            }
        }

        private void gestisciModificaPrenotazione(String[] parti, PrintWriter out) throws SQLException {
            if (!verificaRuolo("CLIENTE", out)) {
                return;
            }
            if (parti.length < 4) {
                out.println("ERR|Parametri modifica prenotazione mancanti");
                return;
            }
            String username = parti[1].trim();
            if (!loggedUsername.equals(username)) {
                out.println("ERR|Utente non corrispondente alla sessione attiva");
                return;
            }
            String codice = parti[2].trim().toUpperCase();
            int nuovoIdProiezione;
            try {
                nuovoIdProiezione = Integer.parseInt(parti[3].trim());
            } catch (NumberFormatException e) {
                out.println("ERR|ID nuova proiezione non valido");
                return;
            }

            try (Connection conn = getConnection()) {
                conn.setAutoCommit(false);
                try {
                    int vecchioIdProiezione;
                    int vecchioIdFilm;
                    int numBiglietti;
                    Timestamp vecchiaDataOra;

                    String sqlSelect = "SELECT pr.id_proiezione, p.id_film, pr.numero_biglietti, p.data_ora_proiezione "
                            + "FROM prenotazioni pr "
                            + "JOIN proiezioni p ON pr.id_proiezione = p.id_proiezione "
                            + "WHERE pr.codice_univoco = ? AND pr.username_cliente = ? FOR UPDATE OF pr";
                    try (PreparedStatement ps = conn.prepareStatement(sqlSelect)) {
                        ps.setString(1, codice);
                        ps.setString(2, username);
                        try (ResultSet rs = ps.executeQuery()) {
                            if (!rs.next()) {
                                conn.rollback();
                                out.println("ERR|Prenotazione non trovata per questo utente");
                                return;
                            }
                            vecchioIdProiezione = rs.getInt("id_proiezione");
                            vecchioIdFilm = rs.getInt("id_film");
                            numBiglietti = rs.getInt("numero_biglietti");
                            vecchiaDataOra = rs.getTimestamp("data_ora_proiezione");
                        }
                    }

                    if (!vecchiaDataOra.toLocalDateTime().isAfter(LocalDateTime.now())) {
                        conn.rollback();
                        out.println("ERR|Impossibile modificare una prenotazione relativa a una proiezione già passata o iniziata");
                        return;
                    }
                    if (vecchioIdProiezione == nuovoIdProiezione) {
                        conn.rollback();
                        out.println("ERR|La nuova proiezione coincide con quella già prenotata");
                        return;
                    }

                    Date dataNascita = null;
                    try (PreparedStatement psUser = conn.prepareStatement("SELECT data_nascita FROM utenti WHERE username = ?")) {
                        psUser.setString(1, username);
                        try (ResultSet rsUser = psUser.executeQuery()) {
                            if (rsUser.next()) {
                                dataNascita = rsUser.getDate("data_nascita");
                            }
                        }
                    }

                    // Acquisisce i lock sulle due righe di proiezioni in ordine crescente di ID
                    // per prevenire deadlock in caso di spostamenti incrociati concorrenti (A->B e B->A).
                    int primoIdLock = Math.min(vecchioIdProiezione, nuovoIdProiezione);
                    int secondoIdLock = Math.max(vecchioIdProiezione, nuovoIdProiezione);
                    try (PreparedStatement psLockPair = conn.prepareStatement(
                            "SELECT id_proiezione FROM proiezioni WHERE id_proiezione IN (?, ?) ORDER BY id_proiezione FOR UPDATE")) {
                        psLockPair.setInt(1, primoIdLock);
                        psLockPair.setInt(2, secondoIdLock);
                        try (ResultSet rsPair = psLockPair.executeQuery()) {
                            while (rsPair.next()) {
                                // Lock acquisito in ordine deterministico.
                            }
                        }
                    }

                    String sqlNew = "SELECT p.id_film, p.posti_disponibili, p.prezzo_biglietto, p.data_ora_proiezione, f.eta_minima "
                            + "FROM proiezioni p JOIN film f ON p.id_film = f.id_film "
                            + "WHERE p.id_proiezione = ? FOR UPDATE OF p";
                    int nuovoIdFilm;
                    int postiDisponibili;
                    BigDecimal nuovoPrezzo;
                    Timestamp nuovaDataOra;
                    int etaMinima;

                    try (PreparedStatement psNew = conn.prepareStatement(sqlNew)) {
                        psNew.setInt(1, nuovoIdProiezione);
                        try (ResultSet rsNew = psNew.executeQuery()) {
                            if (!rsNew.next()) {
                                conn.rollback();
                                out.println("ERR|Nuova proiezione inesistente");
                                return;
                            }
                            nuovoIdFilm = rsNew.getInt("id_film");
                            postiDisponibili = rsNew.getInt("posti_disponibili");
                            nuovoPrezzo = rsNew.getBigDecimal("prezzo_biglietto").setScale(2, RoundingMode.HALF_UP);
                            nuovaDataOra = rsNew.getTimestamp("data_ora_proiezione");
                            etaMinima = rsNew.getInt("eta_minima");
                        }
                    }

                    if (nuovoIdFilm != vecchioIdFilm) {
                        conn.rollback();
                        out.println("ERR|È possibile cambiare solo data e ora dello stesso film (cambio film non consentito)");
                        return;
                    }

                    if (!nuovaDataOra.toLocalDateTime().isAfter(LocalDateTime.now())) {
                        conn.rollback();
                        out.println("ERR|La nuova data e ora della proiezione deve essere futura");
                        return;
                    }

                    if (etaMinima > 0) {
                        if (dataNascita == null) {
                            conn.rollback();
                            out.println("ERR|Data di nascita obbligatoria per film VM" + etaMinima);
                            return;
                        }
                        int eta = Period.between(dataNascita.toLocalDate(), nuovaDataOra.toLocalDateTime().toLocalDate()).getYears();
                        if (eta < etaMinima) {
                            conn.rollback();
                            out.println("ERR|Età minima non raggiunta (richiesti " + etaMinima + " anni)");
                            return;
                        }
                    }

                    if (postiDisponibili < numBiglietti) {
                        conn.rollback();
                        out.println("ERR|Posti insufficienti sulla nuova proiezione (disponibili: " + postiDisponibili + ")");
                        return;
                    }

                    try (PreparedStatement psRestore = conn.prepareStatement(
                            "UPDATE proiezioni SET posti_disponibili = posti_disponibili + ? WHERE id_proiezione = ?")) {
                        psRestore.setInt(1, numBiglietti);
                        psRestore.setInt(2, vecchioIdProiezione);
                        psRestore.executeUpdate();
                    }

                    try (PreparedStatement psTake = conn.prepareStatement(
                            "UPDATE proiezioni SET posti_disponibili = posti_disponibili - ? WHERE id_proiezione = ?")) {
                        psTake.setInt(1, numBiglietti);
                        psTake.setInt(2, nuovoIdProiezione);
                        psTake.executeUpdate();
                    }

                    BigDecimal nuovoCostoTotale = nuovoPrezzo
                            .multiply(BigDecimal.valueOf(numBiglietti))
                            .setScale(2, RoundingMode.HALF_UP);
                    try (PreparedStatement psUpd = conn.prepareStatement(
                            "UPDATE prenotazioni SET id_proiezione = ?, costo_unitario = ?, costo_totale = ? WHERE codice_univoco = ?")) {
                        psUpd.setInt(1, nuovoIdProiezione);
                        psUpd.setBigDecimal(2, nuovoPrezzo);
                        psUpd.setBigDecimal(3, nuovoCostoTotale);
                        psUpd.setString(4, codice);
                        psUpd.executeUpdate();
                    }

                    conn.commit();
                    out.println("OK|" + codice + "|" + nuovoCostoTotale.toPlainString());
                } catch (Exception e) {
                    conn.rollback();
                    throw e;
                } finally {
                    conn.setAutoCommit(true);
                }
            }
        }

        private void gestisciCancellaPrenotazione(String[] parti, PrintWriter out) throws SQLException {
            if (!verificaRuolo("CLIENTE", out)) {
              return;
            }
            if (parti.length < 3) {
                out.println("ERR|Parametri cancellazione mancanti");
                return;
            }
            String username = parti[1].trim();
            if (!loggedUsername.equals(username)) {
              out.println("ERR|Utente non corrispondente alla sessione attiva");
              return;
          }
            String codice = parti[2].trim().toUpperCase();

            try (Connection conn = getConnection()) {
                conn.setAutoCommit(false);
                try {
                    int idProiezione;
                  int numBiglietti;
                  Timestamp dataOraProj;
                  String sqlSelect = "SELECT pr.id_proiezione, pr.numero_biglietti, p.data_ora_proiezione "
                                   + "FROM prenotazioni pr "
                                   + "JOIN proiezioni p ON pr.id_proiezione = p.id_proiezione "
                                   + "WHERE pr.codice_univoco = ? AND pr.username_cliente = ? FOR UPDATE OF pr";
                  try (PreparedStatement ps = conn.prepareStatement(sqlSelect)) {
                      ps.setString(1, codice);
                      ps.setString(2, username);
                      try (ResultSet rs = ps.executeQuery()) {
                          if (!rs.next()) {
                              conn.rollback();
                              out.println("ERR|Prenotazione non trovata per questo utente");
                              return;
                          }
                          idProiezione = rs.getInt("id_proiezione");
                          numBiglietti = rs.getInt("numero_biglietti");
                          dataOraProj = rs.getTimestamp("data_ora_proiezione");
                      }
                  }

                  if (!dataOraProj.toLocalDateTime().isAfter(LocalDateTime.now())) {
                      conn.rollback();
                      out.println("ERR|Impossibile cancellare una prenotazione relativa a una proiezione gia passata o iniziata");
                      return;
                  }

                    try (PreparedStatement psDel = conn.prepareStatement("DELETE FROM prenotazioni WHERE codice_univoco = ?")) {
                        psDel.setString(1, codice);
                        psDel.executeUpdate();
                    }

                    try (PreparedStatement psUpd = conn.prepareStatement(
                            "UPDATE proiezioni SET posti_disponibili = posti_disponibili + ? WHERE id_proiezione = ?")) {
                        psUpd.setInt(1, numBiglietti);
                        psUpd.setInt(2, idProiezione);
                        psUpd.executeUpdate();
                    }

                    conn.commit();
                    out.println("OK|Prenotazione " + codice + " cancellata e " + numBiglietti + " posti ripristinati");
                } catch (Exception e) {
                    conn.rollback();
                    throw e;
                } finally {
                    conn.setAutoCommit(true);
                }
            }
        }

        private void gestisciAggiungiProiezione(String[] parti, PrintWriter out) throws SQLException {
            if (!verificaRuolo("PROIEZIONISTA", out)) {
                return;
            }
            if (parti.length < 9) {
                out.println("ERR|Parametri proiezione mancanti");
                return;
            }
            String titolo = parti[1].trim();
            String genere = parti[2].trim();
            String regista = parti[3].trim();
            if (titolo.isEmpty()) {
                out.println("ERR|Il titolo del film è obbligatorio");
                return;
            }
            if (genere.isEmpty()) {
                out.println("ERR|Il genere del film è obbligatorio");
                return;
            }
            if (regista.isEmpty()) {
                out.println("ERR|Il regista del film è obbligatorio");
                return;
            }
            if (titolo.length() > 255) {
                out.println("ERR|Il titolo supera la lunghezza massima di 255 caratteri");
                return;
            }
            if (genere.length() > 100) {
                out.println("ERR|Il genere supera la lunghezza massima di 100 caratteri");
                return;
            }
            if (regista.length() > 150) {
                out.println("ERR|Il regista supera la lunghezza massima di 150 caratteri");
                return;
            }

            int anno;
            try {
                anno = Integer.parseInt(parti[4].trim());
            } catch (NumberFormatException e) {
                out.println("ERR|Anno di uscita non valido (inserire un numero intero, es. 2026)");
                return;
            }
            int durata;
            try {
                durata = Integer.parseInt(parti[5].trim());
            } catch (NumberFormatException e) {
                out.println("ERR|Durata non valida (inserire il numero intero di minuti, es. 120)");
                return;
            }
            int etaMinima;
            try {
                etaMinima = Integer.parseInt(parti[6].trim());
            } catch (NumberFormatException e) {
                out.println("ERR|Età minima non valida (inserire un numero intero da 0 a " + MAX_ETA_MINIMA + ")");
                return;
            }
            double prezzo;
            try {
                prezzo = Double.parseDouble(parti[8].trim().replace(",", "."));
            } catch (NumberFormatException e) {
                out.println("ERR|Prezzo non valido (inserire un valore numerico, es. 8.50)");
                return;
            }

            int annoMax = LocalDate.now().getYear() + 2;
            if (anno <= 1880 || anno > annoMax) {
                out.println("ERR|L'anno deve essere compreso tra 1881 e " + annoMax);
                return;
            }
            if (durata <= 0 || durata > MAX_DURATA_MINUTI) {
                out.println("ERR|La durata deve essere compresa tra 1 e " + MAX_DURATA_MINUTI + " minuti");
                return;
            }
            if (etaMinima < 0 || etaMinima > MAX_ETA_MINIMA) {
                out.println("ERR|L'età minima deve essere compresa tra 0 e " + MAX_ETA_MINIMA);
                return;
            }
            if (!Double.isFinite(prezzo) || prezzo < 0 || prezzo > MAX_PREZZO) {
                out.println("ERR|Il prezzo del biglietto deve essere compreso tra 0 e " + MAX_PREZZO);
                return;
            }

            LocalDateTime inizio;
            try {
                inizio = parseDataOra(parti[7].trim());
            } catch (DateTimeParseException e) {
                out.println("ERR|Formato data/ora non valido (usare YYYY-MM-DD HH:MM o YYYY-MM-DD HH:MM:SS)");
                return;
            }
            if (!inizio.isAfter(LocalDateTime.now())) {
                out.println("ERR|Impossibile inserire una proiezione già passata o iniziata");
                return;
            }

            boolean confermaMetadatiEsistenti = parti.length > 9 && "1".equals(parti[9].trim());

            String sqlFindFilm = "SELECT id_film, titolo, genere, regista, anno, durata_minuti, eta_minima "
                    + "FROM film WHERE LOWER(titolo) = LOWER(?) LIMIT 1";
            String sqlInsertFilm = "INSERT INTO film (titolo, genere, regista, anno, durata_minuti, eta_minima) "
                    + "VALUES (?, ?, ?, ?, ?, ?) RETURNING id_film, durata_minuti";
            String sqlOverlap = "SELECT f.titolo, p.data_ora_proiezione, f.durata_minuti FROM proiezioni p "
                    + "JOIN film f ON p.id_film = f.id_film "
                    + "WHERE p.data_ora_proiezione < ? AND (p.data_ora_proiezione + (f.durata_minuti * INTERVAL '1 minute')) > ?";
            String sqlProj = "INSERT INTO proiezioni (id_film, data_ora_proiezione, prezzo_biglietto, posti_disponibili) "
                    + "VALUES (?, ?, ?, 200) RETURNING id_proiezione";

            try (Connection conn = getConnection()) {
                conn.setAutoCommit(false);
                try {
                    try (PreparedStatement psAdvLock = conn.prepareStatement(
                            "SELECT pg_advisory_xact_lock(987654321)")) {
                        psAdvLock.execute();
                    }
                    int idFilm;
                    int durataEffettiva;
                    String notaMetadati = "";

                    try (PreparedStatement psFind = conn.prepareStatement(sqlFindFilm)) {
                        psFind.setString(1, titolo);
                        try (ResultSet rs = psFind.executeQuery()) {
                            if (rs.next()) {
                                idFilm = rs.getInt("id_film");
                                String titoloEsistente = sanitizzaCampo(rs.getString("titolo"));
                                String genereEsistente = rs.getString("genere");
                                String registaEsistente = rs.getString("regista");
                                int annoEsistente = rs.getInt("anno");
                                durataEffettiva = rs.getInt("durata_minuti");
                                int etaEsistente = rs.getInt("eta_minima");

                                List<String> differenze = new ArrayList<>();
                                if (!genereEsistente.equalsIgnoreCase(genere)) {
                                    differenze.add("genere: salvato '" + sanitizzaCampo(genereEsistente)
                                            + "' vs inserito '" + sanitizzaCampo(genere) + "'");
                                }
                                if (!registaEsistente.equalsIgnoreCase(regista)) {
                                    differenze.add("regista: salvato '" + sanitizzaCampo(registaEsistente)
                                            + "' vs inserito '" + sanitizzaCampo(regista) + "'");
                                }
                                if (annoEsistente != anno) {
                                    differenze.add("anno: salvato " + annoEsistente + " vs inserito " + anno);
                                }
                                if (durataEffettiva != durata) {
                                    differenze.add("durata: salvata " + durataEffettiva + " min vs inserita " + durata + " min");
                                }
                                if (etaEsistente != etaMinima) {
                                    differenze.add("età minima: salvata " + etaEsistente + " vs inserita " + etaMinima);
                                }

                                if (!differenze.isEmpty()) {
                                    if (!confermaMetadatiEsistenti) {
                                        conn.rollback();
                                        out.println("ERR|CONFERMA_FILM: Il film '" + titoloEsistente
                                                + "' esiste già in catalogo con dati diversi ("
                                                + String.join(", ", differenze)
                                                + "). Per un film omonimo usa un titolo distintivo (es. '"
                                                + sanitizzaCampo(titolo) + " (" + anno + ")').");
                                        return;
                                    }
                                    notaMetadati = " (riutilizzati i metadati del film '" + titoloEsistente + "' già in catalogo)";
                                }
                            } else {
                                try (PreparedStatement psFilm = conn.prepareStatement(sqlInsertFilm)) {
                                    psFilm.setString(1, titolo);
                                    psFilm.setString(2, genere);
                                    psFilm.setString(3, regista);
                                    psFilm.setInt(4, anno);
                                    psFilm.setInt(5, durata);
                                    psFilm.setInt(6, etaMinima);
                                    try (ResultSet rsIns = psFilm.executeQuery()) {
                                        rsIns.next();
                                        idFilm = rsIns.getInt(1);
                                        durataEffettiva = rsIns.getInt(2);
                                    }
                                }
                            }
                        }
                    }

                    Timestamp inizioTs = Timestamp.valueOf(inizio);
                    Timestamp fineTs = Timestamp.valueOf(inizio.plusMinutes(durataEffettiva));

                    try (PreparedStatement psOvl = conn.prepareStatement(sqlOverlap)) {
                        psOvl.setTimestamp(1, fineTs);
                        psOvl.setTimestamp(2, inizioTs);
                        try (ResultSet rsOvl = psOvl.executeQuery()) {
                            if (rsOvl.next()) {
                                LocalDateTime ovlInizio = rsOvl.getTimestamp("data_ora_proiezione").toLocalDateTime();
                                int ovlDurata = rsOvl.getInt("durata_minuti");
                                LocalDateTime ovlFine = ovlInizio.plusMinutes(ovlDurata);
                                conn.rollback();
                                out.println("ERR|Sovrapposizione con la proiezione '"
                                        + sanitizzaCampo(rsOvl.getString("titolo"))
                                        + "' (" + ovlInizio.format(DATA_ORA_SHORT_FMT)
                                        + " - " + ovlFine.format(DATA_ORA_SHORT_FMT)
                                        + ", durata " + ovlDurata + " min)");
                                return;
                            }
                        }
                    }

                    int idProj;
                    try (PreparedStatement psProj = conn.prepareStatement(sqlProj)) {
                        psProj.setInt(1, idFilm);
                        psProj.setTimestamp(2, inizioTs);
                        psProj.setDouble(3, prezzo);
                        try (ResultSet rs = psProj.executeQuery()) {
                            rs.next();
                            idProj = rs.getInt(1);
                        }
                    }

                    conn.commit();
                    out.println("OK|Proiezione inserita con ID " + idProj + notaMetadati);
                } catch (SQLException e) {
                    conn.rollback();
                    if ("23505".equals(e.getSQLState())) {
                        String msgDb = e.getMessage() == null ? "" : e.getMessage().toLowerCase(Locale.ROOT);
                        if (msgDb.contains("titolo") || msgDb.contains("film_titolo")) {
                            out.println("ERR|Esiste già un film con questo titolo in catalogo. Riprova per riutilizzarlo oppure usa un titolo distintivo (es. con l'anno).");
                        } else {
                            out.println("ERR|Esiste già una proiezione programmata in questa data e ora");
                        }
                    } else if ("P0001".equals(e.getSQLState()) || "23514".equals(e.getSQLState())) {
                        System.err.println("Vincolo DB in inserimento proiezione: " + e.getMessage());
                        out.println("ERR|Operazione rifiutata dai vincoli del database: verifica data, durata e prezzo.");
                    } else {
                        System.err.println("Errore inserimento proiezione: " + e.getMessage());
                        out.println("ERR|Errore durante l'inserimento della proiezione");
                    }
                } finally {
                    conn.setAutoCommit(true);
                }
            }
        }

        private void gestisciModificaProiezione(String[] parti, PrintWriter out) throws SQLException {
            if (!verificaRuolo("PROIEZIONISTA", out)) {
                return;
            }
            if (parti.length < 3) {
                out.println("ERR|Parametri modifica proiezione mancanti");
                return;
            }
            int idProiezione;
            try {
                idProiezione = Integer.parseInt(parti[1].trim());
            } catch (NumberFormatException e) {
                out.println("ERR|ID proiezione non valido");
                return;
            }

            try (Connection conn = getConnection()) {
                conn.setAutoCommit(false);
                try {
                    try (PreparedStatement psAdvLock = conn.prepareStatement(
                            "SELECT pg_advisory_xact_lock(987654321)")) {
                        psAdvLock.execute();
                    }
                    int durata;
                    double prezzoAttuale;
                    Timestamp dataAttuale;

                    String sqlInfo = "SELECT f.durata_minuti, p.prezzo_biglietto, p.data_ora_proiezione "
                            + "FROM proiezioni p JOIN film f ON p.id_film = f.id_film "
                            + "WHERE p.id_proiezione = ? FOR UPDATE OF p";
                    try (PreparedStatement psInfo = conn.prepareStatement(sqlInfo)) {
                        psInfo.setInt(1, idProiezione);
                        try (ResultSet rs = psInfo.executeQuery()) {
                            if (!rs.next()) {
                                conn.rollback();
                                out.println("ERR|Proiezione non trovata");
                                return;
                            }
                            durata = rs.getInt("durata_minuti");
                            prezzoAttuale = rs.getDouble("prezzo_biglietto");
                            dataAttuale = rs.getTimestamp("data_ora_proiezione");
                        }
                    }

                    if (!dataAttuale.toLocalDateTime().isAfter(LocalDateTime.now())) {
                        conn.rollback();
                        out.println("ERR|Impossibile modificare una proiezione già passata o iniziata");
                        return;
                    }

                    try (PreparedStatement psCount = conn.prepareStatement(
                            "SELECT COUNT(*) FROM prenotazioni WHERE id_proiezione = ?")) {
                        psCount.setInt(1, idProiezione);
                        try (ResultSet rsCnt = psCount.executeQuery()) {
                            rsCnt.next();
                            if (rsCnt.getInt(1) > 0) {
                                conn.rollback();
                                out.println("ERR|Impossibile modificare: esistono già prenotazioni per questa proiezione");
                                return;
                            }
                        }
                    }

                    LocalDateTime nuovoInizio;
                    try {
                        nuovoInizio = parseDataOra(parti[2].trim());
                    } catch (DateTimeParseException e) {
                        conn.rollback();
                        out.println("ERR|Formato data/ora non valido (usare YYYY-MM-DD HH:MM o YYYY-MM-DD HH:MM:SS)");
                        return;
                    }
                    if (!nuovoInizio.isAfter(LocalDateTime.now())) {
                        conn.rollback();
                        out.println("ERR|La nuova data e ora della proiezione deve essere futura");
                        return;
                    }

                    String nuovoPrezzoStr = parti.length > 3 ? parti[3].trim() : "";
                    Double nuovoPrezzoParsed = null;
                    if (!nuovoPrezzoStr.isEmpty()) {
                        try {
                            nuovoPrezzoParsed = Double.parseDouble(nuovoPrezzoStr.replace(",", "."));
                        } catch (NumberFormatException e) {
                            conn.rollback();
                            out.println("ERR|Prezzo non valido (inserire un valore numerico)");
                            return;
                        }
                        if (!Double.isFinite(nuovoPrezzoParsed) || nuovoPrezzoParsed < 0 || nuovoPrezzoParsed > MAX_PREZZO) {
                            conn.rollback();
                            out.println("ERR|Il prezzo del biglietto deve essere compreso tra 0 e " + MAX_PREZZO);
                            return;
                        }
                    }

                    double prezzoFinale = nuovoPrezzoParsed == null ? prezzoAttuale : nuovoPrezzoParsed;
                    if (nuovoInizio.equals(dataAttuale.toLocalDateTime())
                            && Double.compare(prezzoFinale, prezzoAttuale) == 0) {
                        conn.rollback();
                        out.println("ERR|Nessuna modifica effettuata: data, ora e prezzo sono invariati");
                        return;
                    }

                    Timestamp inizioTs = Timestamp.valueOf(nuovoInizio);
                    Timestamp fineTs = Timestamp.valueOf(nuovoInizio.plusMinutes(durata));
                    String sqlOverlap = "SELECT f.titolo, p.data_ora_proiezione FROM proiezioni p "
                            + "JOIN film f ON p.id_film = f.id_film "
                            + "WHERE p.id_proiezione <> ? "
                            + "AND p.data_ora_proiezione < ? "
                            + "AND (p.data_ora_proiezione + (f.durata_minuti * INTERVAL '1 minute')) > ?";
                    try (PreparedStatement psOvl = conn.prepareStatement(sqlOverlap)) {
                        psOvl.setInt(1, idProiezione);
                        psOvl.setTimestamp(2, fineTs);
                        psOvl.setTimestamp(3, inizioTs);
                        try (ResultSet rsOvl = psOvl.executeQuery()) {
                            if (rsOvl.next()) {
                                conn.rollback();
                                out.println("ERR|Sovrapposizione con la proiezione '"
                                        + sanitizzaCampo(rsOvl.getString("titolo"))
                                        + "' del " + rsOvl.getTimestamp("data_ora_proiezione"));
                                return;
                            }
                        }
                    }

                    try (PreparedStatement psUpd = conn.prepareStatement(
                            "UPDATE proiezioni SET data_ora_proiezione = ?, prezzo_biglietto = ? WHERE id_proiezione = ?")) {
                        psUpd.setTimestamp(1, inizioTs);
                        psUpd.setDouble(2, prezzoFinale);
                        psUpd.setInt(3, idProiezione);
                        psUpd.executeUpdate();
                    }

                    conn.commit();
                    out.println("OK|Proiezione " + idProiezione + " modificata con successo");
                } catch (Exception e) {
                    conn.rollback();
                    throw e;
                } finally {
                    conn.setAutoCommit(true);
                }
            }
        }

        private void gestisciEliminaProiezione(String[] parti, PrintWriter out) throws SQLException {
          if (!verificaRuolo("PROIEZIONISTA", out)) {
              return;
          }
          if (parti.length < 2) {
              out.println("ERR|ID proiezione mancante");
              return;
          }
          int idProiezione;
          try {
              idProiezione = Integer.parseInt(parti[1].trim());
          } catch (NumberFormatException e) {
              out.println("ERR|ID proiezione non valido");
              return;
          }

          try (Connection conn = getConnection()) {
              conn.setAutoCommit(false);
              try {
                  Timestamp dataOraProj;
                  try (PreparedStatement psCheck = conn.prepareStatement(
                          "SELECT data_ora_proiezione FROM proiezioni WHERE id_proiezione = ? FOR UPDATE")) {
                      psCheck.setInt(1, idProiezione);
                      try (ResultSet rs = psCheck.executeQuery()) {
                          if (!rs.next()) {
                              conn.rollback();
                              out.println("ERR|Proiezione non trovata");
                              return;
                          }
                          dataOraProj = rs.getTimestamp("data_ora_proiezione");
                      }
                  }

                  if (!dataOraProj.toLocalDateTime().isAfter(LocalDateTime.now())) {
                      conn.rollback();
                      out.println("ERR|Impossibile eliminare una proiezione gia passata o iniziata");
                      return;
                  }

                  try (PreparedStatement ps = conn.prepareStatement("DELETE FROM proiezioni WHERE id_proiezione = ?")) {
                      ps.setInt(1, idProiezione);
                      ps.executeUpdate();
                  }

                  conn.commit();
                  out.println("OK|Proiezione " + idProiezione + " eliminata");
              } catch (SQLException e) {
                  conn.rollback();
                  if ("23503".equals(e.getSQLState())) {
                      out.println("ERR|Impossibile eliminare: esistono gia prenotazioni per questa proiezione");
                  } else {
                      System.err.println("Errore eliminazione proiezione: " + e.getMessage());
                      out.println("ERR|Errore durante l'eliminazione della proiezione");
                  }
              } catch (Exception e) {
                  conn.rollback();
                  throw e;
              } finally {
                  conn.setAutoCommit(true);
              }
          }
      }

        private void gestisciVerificaCodice(String[] parti, PrintWriter out) throws SQLException {
            if (!verificaRuolo("BIGLIETTAIO", out)) {
              return;
            }
            if (parti.length < 2) {
                out.println("ERR|Codice prenotazione mancante");
                return;
            }
            String codice = parti[1].trim().toUpperCase();
            String sql = "SELECT pr.codice_univoco, u.username, u.nome, u.cognome, f.titolo, p.data_ora_proiezione, pr.numero_biglietti, pr.costo_totale "
                       + "FROM prenotazioni pr "
                       + "JOIN utenti u ON pr.username_cliente = u.username "
                       + "JOIN proiezioni p ON pr.id_proiezione = p.id_proiezione "
                       + "JOIN film f ON p.id_film = f.id_film "
                       + "WHERE pr.codice_univoco = ?";

            try (Connection conn = getConnection();
                 PreparedStatement ps = conn.prepareStatement(sql)) {
                ps.setString(1, codice);
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) {
                        String info = String.join(";",
                            sanitizzaCampo(rs.getString("codice_univoco")),
                            sanitizzaCampo(rs.getString("username")),
                            sanitizzaCampo(rs.getString("nome") + " " + rs.getString("cognome")),
                            sanitizzaCampo(rs.getString("titolo")),
                            rs.getTimestamp("data_ora_proiezione").toString(),
                            String.valueOf(rs.getInt("numero_biglietti")),
                            rs.getBigDecimal("costo_totale").toPlainString()
                        );
                        out.println("OK|" + info);
                    } else {
                        out.println("ERR|Codice prenotazione non valido o inesistente");
                    }
                }
            }
        }

        private void gestisciCercaPrenotazioni(String[] parti, PrintWriter out) throws SQLException {
            if (!verificaRuolo("BIGLIETTAIO", out)) {
                return;
            }
            final int maxRisultati = 1000;

            String codice = parti.length > 1 ? parti[1].trim() : "";
            String nomeCognome = parti.length > 2 ? parti[2].trim() : "";
            String titoloFilm = parti.length > 3 ? parti[3].trim() : "";
            String dataDaStr = parti.length > 4 ? parti[4].trim() : "";
            String dataAStr = parti.length > 5 ? parti[5].trim() : "";

            LocalDate dataDa = null;
            LocalDate dataA = null;
            try {
                if (!dataDaStr.isEmpty()) dataDa = parseData(dataDaStr);
                if (!dataAStr.isEmpty()) dataA = parseData(dataAStr);
            } catch (DateTimeParseException e) {
                out.println("ERR|Formato data non valido (usare YYYY-MM-DD)");
                return;
            }
            if (dataDa != null && dataA != null && dataDa.isAfter(dataA)) {
                out.println("ERR|La data iniziale non può essere successiva alla data finale");
                return;
            }

            StringBuilder sql = new StringBuilder(
                "SELECT pr.codice_univoco, u.username, u.nome, u.cognome, f.titolo, p.data_ora_proiezione, "
                + "pr.numero_biglietti, pr.costo_unitario, pr.costo_totale "
                + "FROM prenotazioni pr "
                + "JOIN utenti u ON pr.username_cliente = u.username "
                + "JOIN proiezioni p ON pr.id_proiezione = p.id_proiezione "
                + "JOIN film f ON p.id_film = f.id_film WHERE 1=1 "
            );

            if (!codice.isEmpty()) sql.append("AND UPPER(pr.codice_univoco) LIKE UPPER(?) ESCAPE '\\' ");
            if (!nomeCognome.isEmpty()) {
                sql.append("AND (LOWER(u.nome || ' ' || u.cognome) LIKE LOWER(?) ESCAPE '\\' "
                        + "OR LOWER(u.cognome || ' ' || u.nome) LIKE LOWER(?) ESCAPE '\\') ");
            }
            if (!titoloFilm.isEmpty()) sql.append("AND LOWER(f.titolo) LIKE LOWER(?) ESCAPE '\\' ");
            if (dataDa != null) sql.append("AND p.data_ora_proiezione >= ? ");
            if (dataA != null) sql.append("AND p.data_ora_proiezione < ? ");
            sql.append("ORDER BY p.data_ora_proiezione ASC LIMIT ?");

            boolean troncato = false;
            List<String> righe = new ArrayList<>();
            try (Connection conn = getConnection();
                 PreparedStatement ps = conn.prepareStatement(sql.toString())) {
                int idx = 1;
                if (!codice.isEmpty()) ps.setString(idx++, "%" + escapeLike(codice) + "%");
                if (!nomeCognome.isEmpty()) {
                    String pattern = "%" + escapeLike(nomeCognome.replaceAll("\\s+", " ")) + "%";
                    ps.setString(idx++, pattern);
                    ps.setString(idx++, pattern);
                }
                if (!titoloFilm.isEmpty()) ps.setString(idx++, "%" + escapeLike(titoloFilm) + "%");
                if (dataDa != null) ps.setTimestamp(idx++, Timestamp.valueOf(dataDa.atStartOfDay()));
                if (dataA != null) ps.setTimestamp(idx++, Timestamp.valueOf(dataA.plusDays(1).atStartOfDay()));
                ps.setInt(idx++, maxRisultati + 1);

                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        if (righe.size() < maxRisultati) {
                            righe.add(String.join(";",
                                    sanitizzaCampo(rs.getString("codice_univoco")),
                                    sanitizzaCampo(rs.getString("username")),
                                    sanitizzaCampo(rs.getString("nome") + " " + rs.getString("cognome")),
                                    sanitizzaCampo(rs.getString("titolo")),
                                    rs.getTimestamp("data_ora_proiezione").toString(),
                                    String.valueOf(rs.getInt("numero_biglietti")),
                                    rs.getBigDecimal("costo_unitario").toPlainString(),
                                    rs.getBigDecimal("costo_totale").toPlainString()
                            ));
                        } else {
                            troncato = true;
                            break;
                        }
                    }
                }
            }

            out.println("OK|" + righe.size() + (troncato ? "|TRONCATO" : ""));
            for (String r : righe) {
                out.println(r);
            }
        }

        private void gestisciStatisticheProiezione(String[] parti, PrintWriter out) throws SQLException {
            if (!verificaRuolo("PROIEZIONISTA", out)) {
              return;
          }
            if (parti.length < 2) {
                out.println("ERR|ID proiezione mancante");
                return;
            }
            int idProiezione;
        try {
            idProiezione = Integer.parseInt(parti[1].trim());
        } catch (NumberFormatException e) {
            out.println("ERR|ID proiezione non valido");
            return;
        }
            String sql = "SELECT f.titolo, p.data_ora_proiezione, p.posti_disponibili, "
                       + "COALESCE(SUM(pr.numero_biglietti), 0) AS venduti, "
                       + "COALESCE(SUM(pr.costo_totale), 0.00) AS incasso "
                       + "FROM proiezioni p "
                       + "JOIN film f ON p.id_film = f.id_film "
                       + "LEFT JOIN prenotazioni pr ON p.id_proiezione = pr.id_proiezione "
                       + "WHERE p.id_proiezione = ? "
                       + "GROUP BY f.titolo, p.data_ora_proiezione, p.posti_disponibili";

            try (Connection conn = getConnection();
                 PreparedStatement ps = conn.prepareStatement(sql)) {
                ps.setInt(1, idProiezione);
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) {
                        String info = String.join(";",
                            sanitizzaCampo(rs.getString("titolo")),
                            rs.getTimestamp("data_ora_proiezione").toString(),
                            String.valueOf(rs.getInt("posti_disponibili")),
                            String.valueOf(rs.getInt("venduti")),
                            rs.getBigDecimal("incasso").toPlainString()
                        );
                        out.println("OK|" + info);
                    } else {
                        out.println("ERR|Proiezione non trovata");
                    }
                }
            }
        }
    }
}