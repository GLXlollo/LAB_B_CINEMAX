/*
 * Costantini Marco, 762497, VA
 * Colombo Davide, 760761, VA
 * Bonza Lorenzo, 760667, VA
 */

package cinemax.server;

import java.io.BufferedReader;
import java.io.Console;
import java.io.FileReader;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Timestamp;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Scanner;

/**
 * Utility da eseguire una sola volta per importare i dati da {@code proiezioni.csv}
 * nelle tabelle normalizzate {@code film} e {@code proiezioni} di PostgreSQL.
 * <p>
 * I parametri di connessione possono essere forniti da console oppure tramite le
 * proprieta di sistema {@code db.host}, {@code db.port}, {@code db.name},
 * {@code db.user} e {@code db.password} (o il file CSV tramite {@code csv.path}).
 *
 * @author Costantini Marco
 * @author Colombo Davide
 * @author Bonza Lorenzo
 */
public class ImportatoreCSV {

    /**
     * Avvia l'importazione di film e proiezioni da {@code proiezioni.csv} nel database {@code dbCM}.
     *
     * @param args argomenti da riga di comando (non utilizzati)
     */
    public static void main(String[] args) {
        Scanner scanner = new Scanner(System.in);
        String host = System.getProperty("db.host", "").trim();
        String port = System.getProperty("db.port", "5432").trim();
        String dbName = System.getProperty("db.name", "dbCM").trim();
        String user = System.getProperty("db.user", "").trim();
        String password = System.getProperty("db.password");
        String csvPath = System.getProperty("csv.path", "proiezioni.csv").trim();

        if (host.isEmpty()) {
            System.out.print("Host DB (invio per localhost): ");
            host = scanner.nextLine().trim();
            if (host.isEmpty()) {
                host = "localhost";
            }
        }
        if (user.isEmpty()) {
            System.out.print("Username PostgreSQL (invio per postgres): ");
            user = scanner.nextLine().trim();
            if (user.isEmpty()) {
                user = "postgres";
            }
        }
        if (password == null || password.isEmpty()) {
            Console console = System.console();
            if (console != null) {
                char[] pwd = console.readPassword("Password PostgreSQL: ");
                password = pwd == null ? "" : new String(pwd);
            } else {
                System.out.print("Password PostgreSQL: ");
                password = scanner.nextLine();
            }
        }
        if (port.isEmpty()) {
            port = "5432";
        }
        if (dbName.isEmpty()) {
            dbName = "dbCM";
        }
        if (csvPath.isEmpty()) {
            csvPath = "proiezioni.csv";
        }

        String url = "jdbc:postgresql://" + host + ":" + port + "/" + dbName;
        String sqlFilm = "INSERT INTO film (titolo, genere, regista, anno, durata_minuti, eta_minima) "
                + "VALUES (?, ?, ?, ?, ?, ?) ON CONFLICT (titolo) DO UPDATE SET titolo = EXCLUDED.titolo RETURNING id_film";
        String sqlProiezione = "INSERT INTO proiezioni (id_film, data_ora_proiezione, prezzo_biglietto, posti_disponibili) "
                + "VALUES (?, ?, ?, 200) ON CONFLICT (data_ora_proiezione) DO NOTHING";

        Map<String, Integer> cacheFilm = new HashMap<>();

        try (Connection conn = DriverManager.getConnection(url, user, password);
             BufferedReader br = new BufferedReader(new FileReader(csvPath, StandardCharsets.UTF_8));
             PreparedStatement psFilm = conn.prepareStatement(sqlFilm);
             PreparedStatement psProj = conn.prepareStatement(sqlProiezione)) {

            conn.setAutoCommit(false);
            try {
                br.readLine(); // Salta l'intestazione
                int count = 0;
                String linea;

                while ((linea = br.readLine()) != null) {
                    if (linea.isBlank()) {
                        continue;
                    }
                    String[] dati = linea.split(",(?=(?:[^\"]*\"[^\"]*\")*[^\"]*$)", -1);
                    if (dati.length < 8) {
                        continue;
                    }

                    String dataOra = rimuoviVirgolette(dati[0]);
                    if (dataOra.length() == 16) {
                        dataOra += ":00";
                    }
                    String titolo = rimuoviVirgolette(dati[1]);
                    String genere = rimuoviVirgolette(dati[2]);
                    String regista = rimuoviVirgolette(dati[3]);
                    int anno = Integer.parseInt(rimuoviVirgolette(dati[4]));
                    int durata = Integer.parseInt(rimuoviVirgolette(dati[5]));
                    int etaMinima = Integer.parseInt(rimuoviVirgolette(dati[6]));
                    BigDecimal prezzo = new BigDecimal(rimuoviVirgolette(dati[7]).replace(",", "."))
                            .setScale(2, RoundingMode.HALF_UP);

                    String chiaveFilm = titolo.toLowerCase(Locale.ROOT);
                    Integer idFilm = cacheFilm.get(chiaveFilm);
                    if (idFilm == null) {
                        psFilm.setString(1, titolo);
                        psFilm.setString(2, genere);
                        psFilm.setString(3, regista);
                        psFilm.setInt(4, anno);
                        psFilm.setInt(5, durata);
                        psFilm.setInt(6, etaMinima);
                        try (ResultSet rs = psFilm.executeQuery()) {
                            if (rs.next()) {
                                idFilm = rs.getInt(1);
                                cacheFilm.put(chiaveFilm, idFilm);
                            }
                        }
                    }

                    if (idFilm == null) {
                        continue;
                    }
                    psProj.setInt(1, idFilm);
                    psProj.setTimestamp(2, Timestamp.valueOf(dataOra));
                    psProj.setBigDecimal(3, prezzo);
                    psProj.addBatch();
                    count++;
                }

                int[] esiti = psProj.executeBatch();
                int inserite = 0;
                for (int r : esiti) {
                    if (r > 0) {
                        inserite++;
                    }
                }
                conn.commit();
                System.out.println("Fatto! Film processati: " + cacheFilm.size()
                        + " | Proiezioni lette: " + count
                        + " | Nuove inserite: " + inserite);
            } catch (Exception e) {
                conn.rollback();
                throw e;
            }
        } catch (Exception e) {
            System.err.println("Errore durante l'importazione CSV: " + e.getMessage());
            e.printStackTrace();
            System.exit(1);
        } finally {
            scanner.close();
        }
    }

    /**
     * Rimuove spazi esterni ed eventuali doppi apici racchiudenti un campo CSV,
     * ripristinando le eventuali virgolette doppie interne ({@code ""}).
     *
     * @param campo valore grezzo letto dalla riga CSV
     * @return stringa ripulita
     */
    private static String rimuoviVirgolette(String campo) {
        String s = campo.trim();
        if (s.length() >= 2 && s.startsWith("\"") && s.endsWith("\"")) {
            s = s.substring(1, s.length() - 1).replace("\"\"", "\"");
        }
        return s.trim();
    }
}
