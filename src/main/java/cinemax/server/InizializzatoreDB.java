/*
 * Costantini Marco, 762497, VA
 * Colombo Davide, 760761, VA
 * Bonza Lorenzo, 760667, VA
 */

package cinemax.server;

import java.io.Console;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Scanner;

/**
 * Utility di inizializzazione del database PostgreSQL per <strong>CineMax</strong>.
 * <p>
 * Verifica l'esistenza del database {@code dbCM} (creandolo se assente), esegue
 * lo script {@code doc/schema.sql} e, su richiesta ({@code -Dimport.csv=true}),
 * invoca {@link ImportatoreCSV} per caricare i dati iniziali da {@code proiezioni.csv}.
 * <p>
 * I parametri di connessione possono essere specificati tramite le proprieta di
 * sistema {@code db.host}, {@code db.port}, {@code db.name}, {@code db.user},
 * {@code db.password}, {@code schema.path} e {@code csv.path}, oppure inseriti
 * interattivamente da console.
 *
 * @author Costantini Marco
 * @author Colombo Davide
 * @author Bonza Lorenzo
 */
public class InizializzatoreDB {

    /**
     * Avvia la creazione dello schema del database e l'eventuale importazione CSV.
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
        String schemaPath = System.getProperty("schema.path", "doc/schema.sql").trim();
        boolean importCsv = Boolean.parseBoolean(System.getProperty("import.csv", "false"));

        if (host.isEmpty()) {
            System.out.print("Host PostgreSQL (invio per localhost): ");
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
        if (!dbName.matches("[a-zA-Z0-9_]+")) {
            System.err.println("Nome database non valido: " + dbName);
            System.exit(1);
        }

        String adminUrl = "jdbc:postgresql://" + host + ":" + port + "/postgres";
        String dbUrl = "jdbc:postgresql://" + host + ":" + port + "/" + dbName;

        try {
            creaDatabaseSeAssente(adminUrl, user, password, dbName);
            eseguiSchema(dbUrl, user, password, Path.of(schemaPath));
            System.out.println("Schema inizializzato correttamente su '" + dbName + "'.");

            if (importCsv) {
                System.setProperty("db.host", host);
                System.setProperty("db.port", port);
                System.setProperty("db.name", dbName);
                System.setProperty("db.user", user);
                System.setProperty("db.password", password);
                ImportatoreCSV.main(new String[0]);
            }
        } catch (SQLException | IOException e) {
            System.err.println("Errore durante l'inizializzazione del database: " + e.getMessage());
            e.printStackTrace();
            System.exit(1);
        } finally {
            scanner.close();
        }
    }

    /**
     * Crea il database indicato se non esiste gia sull'istanza PostgreSQL.
     *
     * @param adminUrl URL JDBC del database di manutenzione {@code postgres}
     * @param user username PostgreSQL
     * @param password password PostgreSQL
     * @param dbName nome del database da verificare/creare
     * @throws SQLException in caso di errore SQL o di connessione
     */
    private static void creaDatabaseSeAssente(String adminUrl, String user, String password, String dbName)
            throws SQLException {
        try (Connection conn = DriverManager.getConnection(adminUrl, user, password)) {
            boolean esiste;
            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT 1 FROM pg_database WHERE datname = ?")) {
                ps.setString(1, dbName);
                try (ResultSet rs = ps.executeQuery()) {
                    esiste = rs.next();
                }
            }
            if (!esiste) {
                try (Statement st = conn.createStatement()) {
                    st.execute("CREATE DATABASE \"" + dbName + "\" ENCODING 'UTF8'");
                }
                System.out.println("Database '" + dbName + "' creato.");
            } else {
                System.out.println("Database '" + dbName + "' gia esistente.");
            }
        }
    }

    /**
     * Esegue lo script SQL di creazione tabelle, indici, trigger e utenti staff.
     *
     * @param dbUrl URL JDBC del database applicativo
     * @param user username PostgreSQL
     * @param password password PostgreSQL
     * @param schemaPath percorso del file SQL
     * @throws IOException se il file SQL non e leggibile
     * @throws SQLException in caso di errore SQL
     */
    private static void eseguiSchema(String dbUrl, String user, String password, Path schemaPath)
            throws IOException, SQLException {
        String sql = Files.readString(schemaPath, StandardCharsets.UTF_8);
        try (Connection conn = DriverManager.getConnection(dbUrl, user, password)) {
            conn.setAutoCommit(false);
            try (Statement st = conn.createStatement()) {
                st.execute(sql);
                conn.commit();
            } catch (SQLException e) {
                conn.rollback();
                throw e;
            }
        }
    }
}
