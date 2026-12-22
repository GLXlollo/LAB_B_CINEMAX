/*
 * Costantini Marco, 762497, VA
 * Colombo Davide, 760761, VA
 * Bonza Lorenzo, 760667, VA
 */

package cinemax.client;

import cinemax.client.ClientConnection.PrenotazioneBigliettaioInfo;
import cinemax.client.ClientConnection.PrenotazioneClienteInfo;
import cinemax.client.ClientConnection.ProiezioneInfo;
import cinemax.client.ClientConnection.ServerException;
import cinemax.client.ClientConnection.SessioneUtente;
import cinemax.model.Ruolo;
import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.GridLayout;
import java.awt.Insets;
import java.awt.event.ActionListener;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.function.Consumer;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.JScrollPane;
import javax.swing.JSpinner;
import javax.swing.JTabbedPane;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.ListSelectionModel;
import javax.swing.SpinnerNumberModel;
import javax.swing.SwingUtilities;
import javax.swing.SwingWorker;
import javax.swing.UIManager;
import javax.swing.border.EmptyBorder;
import javax.swing.table.DefaultTableModel;

/**
 * Interfaccia grafica Swing per il modulo client <strong>CineMax</strong>.
 * <p>
 * Riutilizza {@link ClientConnection} per comunicare con {@code serverCM} via TCP
 * ed espone tutte le schermate previste per utenti guest, clienti registrati,
 * proiezionisti e bigliettai (incluse le statistiche per proiezione). Tutte le
 * chiamate di rete sono eseguite in background con {@link SwingWorker} per
 * evitare blocchi dell'EDT e richieste concorrenti sulla stessa connessione.
 * @author Costantini Marco
 * @author Colombo Davide
 * @author Bonza Lorenzo
 */
public class ClientGUI extends JFrame {

    /** Host predefinito del server TCP salvato in <code>DEFAULT_HOST</code>. */
    private static final String DEFAULT_HOST = "localhost";
    /** Porta TCP predefinita del server salvata in <code>DEFAULT_PORT</code>. */
    private static final int DEFAULT_PORT = 12345;
    /** Capienza della sala cinematografica monosala salvata in <code>CAPIENZA_SALA</code>. */
    private static final int CAPIENZA_SALA = 200;

    /** Identificativo <code>CARD_HOME</code> della scheda menu iniziale. */
    private static final String CARD_HOME = "HOME";
    /** Identificativo <code>CARD_REGISTER</code> della scheda registrazione cliente. */
    private static final String CARD_REGISTER = "REGISTER";
    /** Identificativo <code>CARD_PROIEZIONI</code> della scheda ricerca proiezioni. */
    private static final String CARD_PROIEZIONI = "PROIEZIONI";
    /** Identificativo <code>CARD_DETTAGLIO</code> della scheda dettaglio proiezione. */
    private static final String CARD_DETTAGLIO = "DETTAGLIO";
    /** Identificativo <code>CARD_CLIENTE</code> della scheda area cliente. */
    private static final String CARD_CLIENTE = "CLIENTE";
    /** Identificativo <code>CARD_PROIEZIONISTA</code> della scheda area proiezionista. */
    private static final String CARD_PROIEZIONISTA = "PROIEZIONISTA";
    /** Identificativo <code>CARD_BIGLIETTAIO</code> della scheda area bigliettaio. */
    private static final String CARD_BIGLIETTAIO = "BIGLIETTAIO";

    /** Connessione TCP attiva verso il server gestita tramite <code>conn</code>. */
    private final ClientConnection conn;
    /** Gestore di layout a schede <code>cardLayout</code> per la navigazione. */
    private final CardLayout cardLayout = new CardLayout();
    /** Pannello contenitore principale <code>rootPanel</code> associato a <code>cardLayout</code>. */
    private final JPanel rootPanel = new JPanel(cardLayout);
    /** Livello trasparente <code>busyOverlay</code> attivo durante le chiamate di rete. */
    private final JPanel busyOverlay = new JPanel();
    /** Flag <code>richiestaInCorso</code> che impedisce chiamate TCP sovrapposte. */
    private boolean richiestaInCorso;
    /** Sessione utente corrente <code>sessione</code>, oppure <code>null</code> se guest. */
    private SessioneUtente sessione;
    /** Flag <code>modalitaGuestTreMesi</code> per il filtro automatico ai prossimi 3 mesi. */
    private boolean modalitaGuestTreMesi;

    /** Campo <code>txtLoginUser</code> per lo username nella schermata di login. */
    private JTextField txtLoginUser;
    /** Campo <code>txtLoginPass</code> per la password nella schermata di login. */
    private JPasswordField txtLoginPass;
    /** Campo <code>txtGuestTitolo</code> per il titolo film in accesso rapido guest. */
    private JTextField txtGuestTitolo;

    /** Campo <code>txtRegUser</code> per lo username in registrazione. */
    private JTextField txtRegUser;
    /** Campo <code>txtRegNome</code> per il nome del cliente in registrazione. */
    private JTextField txtRegNome;
    /** Campo <code>txtRegCognome</code> per il cognome del cliente in registrazione. */
    private JTextField txtRegCognome;
    /** Campo <code>txtRegPass</code> per la password in registrazione. */
    private JPasswordField txtRegPass;
    /** Campo <code>txtRegDataNascita</code> per la data di nascita facoltativa. */
    private JTextField txtRegDataNascita;
    /** Campo <code>txtRegDomicilio</code> per il luogo di domicilio del cliente. */
    private JTextField txtRegDomicilio;

    /** Etichetta <code>lblHeaderProiezioni</code> con il titolo della schermata proiezioni. */
    private JLabel lblHeaderProiezioni;
    /** Campo filtro <code>txtFiltroTitolo</code> per titolo film. */
    private JTextField txtFiltroTitolo;
    /** Campo filtro <code>txtFiltroGenere</code> per genere film. */
    private JTextField txtFiltroGenere;
    /** Campo filtro <code>txtFiltroDataDa</code> per data iniziale proiezione. */
    private JTextField txtFiltroDataDa;
    /** Campo filtro <code>txtFiltroDataA</code> per data finale proiezione. */
    private JTextField txtFiltroDataA;
    /** Campo filtro <code>txtFiltroPrezzoMin</code> per prezzo minimo biglietto. */
    private JTextField txtFiltroPrezzoMin;
    /** Campo filtro <code>txtFiltroPrezzoMax</code> per prezzo massimo biglietto. */
    private JTextField txtFiltroPrezzoMax;
    /** Casella <code>chkSoloFuture</code> per limitare la ricerca alle proiezioni future. */
    private JCheckBox chkSoloFuture;
    /** Modello dati <code>modelProiezioni</code> della tabella proiezioni. */
    private DefaultTableModel modelProiezioni;
    /** Tabella <code>tblProiezioni</code> con i risultati della ricerca proiezioni. */
    private JTable tblProiezioni;
    /** Elenco corrente <code>listaProiezioni</code> ricevuto dal server. */
    private List<ProiezioneInfo> listaProiezioni = new ArrayList<>();

    /** Proiezione attualmente aperta <code>proiezioneCorrente</code> nella vista dettaglio. */
    private ProiezioneInfo proiezioneCorrente;
    /** Etichetta <code>lblDetId</code> per l'identificativo della proiezione. */
    private JLabel lblDetId;
    /** Etichetta <code>lblDetTitolo</code> per titolo e anno del film. */
    private JLabel lblDetTitolo;
    /** Etichetta <code>lblDetGenere</code> per il genere del film. */
    private JLabel lblDetGenere;
    /** Etichetta <code>lblDetRegista</code> per il regista del film. */
    private JLabel lblDetRegista;
    /** Etichetta <code>lblDetDurata</code> per la durata in minuti del film. */
    private JLabel lblDetDurata;
    /** Etichetta <code>lblDetEta</code> per l'età minima consigliata. */
    private JLabel lblDetEta;
    /** Etichetta <code>lblDetDataOra</code> per data e ora della proiezione. */
    private JLabel lblDetDataOra;
    /** Etichetta <code>lblDetPrezzo</code> per il costo unitario del biglietto. */
    private JLabel lblDetPrezzo;
    /** Etichetta <code>lblDetPosti</code> per il numero di posti disponibili. */
    private JLabel lblDetPosti;
    /** Etichetta <code>lblStimaTotale</code> con il totale stimato della prenotazione. */
    private JLabel lblStimaTotale;
    /** Etichetta <code>lblStatoPrenotazione</code> con eventuali avvisi su disponibilità o orario. */
    private JLabel lblStatoPrenotazione;
    /** Pannello <code>pnlPrenotazioneCliente</code> visibile ai soli clienti autenticati. */
    private JPanel pnlPrenotazioneCliente;
    /** Selettore numerico <code>spnNumBiglietti</code> per i biglietti da prenotare. */
    private JSpinner spnNumBiglietti;
    /** Pulsante <code>btnConfermaPrenotazione</code> per inviare la prenotazione. */
    private JButton btnConfermaPrenotazione;

    /** Etichetta <code>lblClienteWelcome</code> di benvenuto dell'area cliente. */
    private JLabel lblClienteWelcome;
    /** Modello dati <code>modelPrenAttive</code> delle prenotazioni future del cliente. */
    private DefaultTableModel modelPrenAttive;
    /** Modello dati <code>modelPrenTutte</code> di tutte le prenotazioni del cliente. */
    private DefaultTableModel modelPrenTutte;
    /** Tabella <code>tblPrenAttive</code> delle prenotazioni attive gestibili dal cliente. */
    private JTable tblPrenAttive;
    /** Elenco corrente <code>listaPrenAttive</code> delle prenotazioni future del cliente. */
    private List<PrenotazioneClienteInfo> listaPrenAttive = new ArrayList<>();

    /** Etichetta <code>lblProiezionistaWelcome</code> di benvenuto dell'area proiezionista. */
    private JLabel lblProiezionistaWelcome;
    /** Campo <code>txtNewTitolo</code> per il titolo della nuova proiezione. */
    private JTextField txtNewTitolo;
    /** Campo <code>txtNewGenere</code> per il genere della nuova proiezione. */
    private JTextField txtNewGenere;
    /** Campo <code>txtNewRegista</code> per il regista della nuova proiezione. */
    private JTextField txtNewRegista;
    /** Campo <code>txtNewAnno</code> per l'anno di uscita del film. */
    private JTextField txtNewAnno;
    /** Campo <code>txtNewDurata</code> per la durata in minuti del film. */
    private JTextField txtNewDurata;
    /** Campo <code>txtNewEta</code> per l'età minima del pubblico. */
    private JTextField txtNewEta;
    /** Campo <code>txtNewDataOra</code> per data e ora della nuova proiezione. */
    private JTextField txtNewDataOra;
    /** Campo <code>txtNewPrezzo</code> per il prezzo del biglietto della nuova proiezione. */
    private JTextField txtNewPrezzo;
    /** Campo <code>txtFiltroPian</code> per filtrare per titolo le proiezioni pianificate. */
    private JTextField txtFiltroPian;
    /** Campo <code>txtFiltroStor</code> per filtrare per titolo le proiezioni storiche. */
    private JTextField txtFiltroStor;
    /** Modello dati <code>modelPian</code> delle proiezioni pianificate. */
    private DefaultTableModel modelPian;
    /** Modello dati <code>modelStor</code> delle proiezioni storiche. */
    private DefaultTableModel modelStor;
    /** Tabella <code>tblPian</code> delle proiezioni future gestibili dal proiezionista. */
    private JTable tblPian;
    /** Tabella <code>tblStor</code> delle proiezioni passate consultabili dal proiezionista. */
    private JTable tblStor;
    /** Elenco corrente <code>listaPian</code> delle proiezioni pianificate. */
    private List<ProiezioneInfo> listaPian = new ArrayList<>();
    /** Elenco corrente <code>listaStor</code> delle proiezioni storiche. */
    private List<ProiezioneInfo> listaStor = new ArrayList<>();

    /** Etichetta <code>lblBigliettaioWelcome</code> di benvenuto dell'area bigliettaio. */
    private JLabel lblBigliettaioWelcome;
    /** Campo <code>txtBiglCodice</code> per la ricerca per codice prenotazione. */
    private JTextField txtBiglCodice;
    /** Campo <code>txtBiglCliente</code> per la ricerca per nome o cognome cliente. */
    private JTextField txtBiglCliente;
    /** Campo <code>txtBiglFilm</code> per la ricerca per titolo film. */
    private JTextField txtBiglFilm;
    /** Campo <code>txtBiglDataDa</code> per la data iniziale ricerca prenotazioni. */
    private JTextField txtBiglDataDa;
    /** Campo <code>txtBiglDataA</code> per la data finale ricerca prenotazioni. */
    private JTextField txtBiglDataA;
    /** Modello dati <code>modelOggi</code> delle prenotazioni della data odierna. */
    private DefaultTableModel modelOggi;
    /** Modello dati <code>modelBiglRicerca</code> dei risultati ricerca prenotazioni. */
    private DefaultTableModel modelBiglRicerca;
    /** Tabella <code>tblOggi</code> delle prenotazioni nella data odierna. */
    private JTable tblOggi;
    /** Tabella <code>tblBiglRicerca</code> dei risultati ricerca lato bigliettaio. */
    private JTable tblBiglRicerca;
    /** Elenco corrente <code>listaOggi</code> delle prenotazioni odierne. */
    private List<PrenotazioneBigliettaioInfo> listaOggi = new ArrayList<>();
    /** Elenco corrente <code>listaBiglRicerca</code> dei risultati di ricerca. */
    private List<PrenotazioneBigliettaioInfo> listaBiglRicerca = new ArrayList<>();

    /**
     * Costruisce la finestra principale collegata a una connessione TCP già aperta.
     * @param conn connessione attiva verso il server CineMax
     */
    public ClientGUI(ClientConnection conn) {
        super("CineMax - Gestione Cinema");
        this.conn = conn;
        setDefaultCloseOperation(DO_NOTHING_ON_CLOSE);
        setSize(1060, 680);
        setMinimumSize(new Dimension(920, 580));
        setLocationRelativeTo(null);
        setContentPane(rootPanel);

        busyOverlay.setOpaque(false);
        busyOverlay.setCursor(Cursor.getPredefinedCursor(Cursor.WAIT_CURSOR));
        busyOverlay.addMouseListener(new MouseAdapter() { });
        setGlassPane(busyOverlay);

        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent e) {
                chiudiApplicazione();
            }
        });

        rootPanel.add(creaPannelloHome(), CARD_HOME);
        rootPanel.add(creaPannelloRegistrazione(), CARD_REGISTER);
        rootPanel.add(creaPannelloProiezioni(), CARD_PROIEZIONI);
        rootPanel.add(creaPannelloDettaglio(), CARD_DETTAGLIO);
        rootPanel.add(creaPannelloCliente(), CARD_CLIENTE);
        rootPanel.add(creaPannelloProiezionista(), CARD_PROIEZIONISTA);
        rootPanel.add(creaPannelloBigliettaio(), CARD_BIGLIETTAIO);
        cardLayout.show(rootPanel, CARD_HOME);
    }

    /**
     * Avvia il client grafico CineMax richiedendo prima host e porta del server.
     * @param args argomenti da riga di comando (non utilizzati)
     */
    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            try {
                UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
            } catch (Exception ignored) {
                // Mantiene il Look & Feel predefinito della JVM.
            }
            ClientConnection conn = apriDialogConnessione();
            if (conn != null) {
                new ClientGUI(conn).setVisible(true);
            }
        });
    }

    /**
     * Mostra una finestra di dialogo per configurare la connessione al server TCP.
     * @return connessione aperta, oppure <code>null</code> se l'utente annulla
     */
    private static ClientConnection apriDialogConnessione() {
        JTextField txtHost = new JTextField(DEFAULT_HOST, 18);
        JTextField txtPort = new JTextField(String.valueOf(DEFAULT_PORT), 8);
        JPanel panel = new JPanel(new GridBagLayout());
        aggiungiRiga(panel, 0, "Host serverCM:", txtHost);
        aggiungiRiga(panel, 1, "Porta TCP serverCM:", txtPort);

        while (true) {
            int scelta = JOptionPane.showConfirmDialog(null, panel,
                    "Connessione a serverCM", JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
            if (scelta != JOptionPane.OK_OPTION) {
                return null;
            }
            String host = txtHost.getText().trim().isEmpty() ? DEFAULT_HOST : txtHost.getText().trim();
            int port = DEFAULT_PORT;
            String portStr = txtPort.getText().trim();
            if (!portStr.isEmpty()) {
                try {
                    port = Integer.parseInt(portStr);
                    if (port < 1 || port > 65535) {
                        throw new NumberFormatException();
                    }
                } catch (NumberFormatException e) {
                    JOptionPane.showMessageDialog(null, "Inserire una porta valida (1-65535).",
                            "Porta non valida", JOptionPane.WARNING_MESSAGE);
                    continue;
                }
            }
            ClientConnection c = new ClientConnection(host, port);
            try {
                c.connect();
                return c;
            } catch (IOException e) {
                try {
                    c.close();
                } catch (IOException ignored) {
                    // Chiusura best-effort dopo tentativo fallito.
                }
                JOptionPane.showMessageDialog(null,
                        "Impossibile connettersi a " + host + ":" + port + "\n" + e.getMessage(),
                        "Errore di connessione", JOptionPane.ERROR_MESSAGE);
            }
        }
    }

    /**
     * Chiude ordinatamente la connessione verso il server e termina l'applicazione.
     */
    private void chiudiApplicazione() {
        try {
            conn.quit();
            conn.close();
        } catch (IOException ignored) {
            // Il server potrebbe essersi già disconnesso.
        } finally {
            dispose();
            System.exit(0);
        }
    }

    /**
     * Costruisce la schermata iniziale con login, registrazione e accesso guest.
     * @return pannello della schermata iniziale
     */
    private JPanel creaPannelloHome() {
        JPanel p = new JPanel(new BorderLayout(12, 16));
        p.setBorder(new EmptyBorder(24, 36, 24, 36));

        JLabel titolo = intestazione("CineMax", 30f, JLabel.CENTER);
        JLabel sub = new JLabel("Sistema di gestione palinsesto e prenotazioni", JLabel.CENTER);
        sub.setForeground(Color.DARK_GRAY);
        JPanel north = new JPanel(new GridLayout(2, 1, 0, 4));
        north.add(titolo);
        north.add(sub);
        p.add(north, BorderLayout.NORTH);

        JPanel center = new JPanel(new GridLayout(1, 2, 24, 0));

        JPanel loginBox = creaBoxForm("Accesso utente registrato");
        txtLoginUser = new JTextField(16);
        txtLoginPass = new JPasswordField(16);
        associaInvio(e -> eseguiLogin(), txtLoginUser, txtLoginPass);
        JButton btnLogin = bottone("Accedi", e -> eseguiLogin());
        JButton btnReg = bottone("Registrati come nuovo cliente", e -> {
            pulisciRegistrazione();
            cardLayout.show(rootPanel, CARD_REGISTER);
        });
        aggiungiRiga(loginBox, 0, "Username:", txtLoginUser);
        aggiungiRiga(loginBox, 1, "Password:", txtLoginPass);
        aggiungiIntero(loginBox, 2, colonnaBottoni(btnLogin, btnReg));

        JPanel guestBox = creaBoxForm("Accesso senza login (Guest)");
        txtGuestTitolo = new JTextField(16);
        txtGuestTitolo.addActionListener(e -> apriSchermataProiezioni(true, txtGuestTitolo.getText().trim()));
        JButton btnGuest = bottone("Prosegui come Guest (prossimi 3 mesi)",
                e -> apriSchermataProiezioni(true, txtGuestTitolo.getText().trim()));
        JButton btnRicerca = bottone("Ricerca avanzata proiezioni",
                e -> apriSchermataProiezioni(false, ""));
        aggiungiRiga(guestBox, 0, "Titolo film:", txtGuestTitolo);
        JLabel hint = new JLabel("Anche parziale. Lascia vuoto per mostrare tutti i film.");
        hint.setFont(hint.getFont().deriveFont(Font.ITALIC, 11f));
        hint.setForeground(Color.GRAY);
        aggiungiIntero(guestBox, 1, hint);
        aggiungiIntero(guestBox, 2, colonnaBottoni(btnGuest, btnRicerca));

        center.add(loginBox);
        center.add(guestBox);
        p.add(center, BorderLayout.CENTER);
        p.add(barraDestra(bottone("Esci", e -> chiudiApplicazione())), BorderLayout.SOUTH);
        return p;
    }

    /**
     * Costruisce la schermata di registrazione di un nuovo cliente.
     * @return pannello del modulo di registrazione
     */
    private JPanel creaPannelloRegistrazione() {
        JPanel p = new JPanel(new BorderLayout(12, 12));
        p.setBorder(new EmptyBorder(24, 120, 24, 120));
        p.add(intestazione("Registrazione nuovo cliente", 20f, JLabel.CENTER), BorderLayout.NORTH);

        JPanel form = creaBoxForm("Dati anagrafici (* obbligatori)");
        txtRegUser = new JTextField(20);
        txtRegNome = new JTextField(20);
        txtRegCognome = new JTextField(20);
        txtRegPass = new JPasswordField(20);
        txtRegDataNascita = new JTextField(20);
        txtRegDomicilio = new JTextField(20);
        associaInvio(e -> eseguiRegistrazione(), txtRegUser, txtRegNome,
                txtRegCognome, txtRegPass, txtRegDataNascita, txtRegDomicilio);
        aggiungiRiga(form, 0, "Username*:", txtRegUser);
        aggiungiRiga(form, 1, "Nome*:", txtRegNome);
        aggiungiRiga(form, 2, "Cognome*:", txtRegCognome);
        aggiungiRiga(form, 3, "Password*:", txtRegPass);
        aggiungiRiga(form, 4, "Data di nascita (YYYY-MM-DD):", txtRegDataNascita);
        aggiungiRiga(form, 5, "Luogo di domicilio*:", txtRegDomicilio);
        p.add(form, BorderLayout.CENTER);

        JPanel btns = new JPanel(new FlowLayout(FlowLayout.CENTER, 12, 6));
        btns.add(bottone("Torna al menu iniziale", e -> cardLayout.show(rootPanel, CARD_HOME)));
        btns.add(bottone("Completa registrazione", e -> eseguiRegistrazione()));
        p.add(btns, BorderLayout.SOUTH);
        return p;
    }

    /**
     * Costruisce la schermata di ricerca proiezioni, usata anche per la vista guest a 3 mesi.
     * @return pannello di ricerca e tabella risultati
     */
    private JPanel creaPannelloProiezioni() {
        JPanel p = new JPanel(new BorderLayout(10, 10));
        p.setBorder(new EmptyBorder(14, 16, 14, 16));

        lblHeaderProiezioni = intestazione("Ricerca proiezioni", 18f, JLabel.LEFT);
        JButton btnBack = bottone("Indietro", e -> cardLayout.show(rootPanel,
                sessione != null && sessione.ruolo() == Ruolo.CLIENTE ? CARD_CLIENTE : CARD_HOME));
        JPanel top = new JPanel(new BorderLayout());
        top.add(lblHeaderProiezioni, BorderLayout.WEST);
        top.add(btnBack, BorderLayout.EAST);

        JPanel filtri = new JPanel(new GridBagLayout());
        filtri.setBorder(BorderFactory.createTitledBorder("Criteri di ricerca"));
        txtFiltroTitolo = new JTextField(12);
        txtFiltroGenere = new JTextField(10);
        txtFiltroDataDa = new JTextField(9);
        txtFiltroDataA = new JTextField(9);
        txtFiltroPrezzoMin = new JTextField(6);
        txtFiltroPrezzoMax = new JTextField(6);
        chkSoloFuture = new JCheckBox("Solo proiezioni future", true);
        associaInvio(e -> caricaProiezioni(), txtFiltroTitolo, txtFiltroGenere,
                txtFiltroDataDa, txtFiltroDataA, txtFiltroPrezzoMin, txtFiltroPrezzoMax);

        GridBagConstraints gc = gbc();
        gc.gridy = 0;
        gc.gridx = 0; filtri.add(new JLabel("Titolo:"), gc);
        gc.gridx = 1; filtri.add(txtFiltroTitolo, gc);
        gc.gridx = 2; filtri.add(new JLabel("Genere:"), gc);
        gc.gridx = 3; filtri.add(txtFiltroGenere, gc);
        gc.gridx = 4; filtri.add(new JLabel("Data da (YYYY-MM-DD):"), gc);
        gc.gridx = 5; filtri.add(txtFiltroDataDa, gc);
        gc.gridx = 6; filtri.add(new JLabel("Data a:"), gc);
        gc.gridx = 7; filtri.add(txtFiltroDataA, gc);
        gc.gridy = 1;
        gc.gridx = 0; filtri.add(new JLabel("Prezzo min (EUR):"), gc);
        gc.gridx = 1; filtri.add(txtFiltroPrezzoMin, gc);
        gc.gridx = 2; filtri.add(new JLabel("Prezzo max (EUR):"), gc);
        gc.gridx = 3; filtri.add(txtFiltroPrezzoMax, gc);
        gc.gridx = 4; gc.gridwidth = 2; filtri.add(chkSoloFuture, gc);
        gc.gridwidth = 1;
        gc.gridx = 6; filtri.add(bottone("Cerca", e -> caricaProiezioni()), gc);
        gc.gridx = 7; filtri.add(bottone("Pulisci", e -> resetFiltriProiezioni()), gc);

        JPanel north = new JPanel(new BorderLayout(0, 8));
        north.add(top, BorderLayout.NORTH);
        north.add(filtri, BorderLayout.CENTER);
        p.add(north, BorderLayout.NORTH);

        modelProiezioni = creaModello("ID", "Titolo", "Genere", "Data / Ora", "Prezzo (EUR)", "Posti liberi");
        tblProiezioni = creaTabella(modelProiezioni, this::apriDettaglioSelezionata);
        impostaLarghezze(tblProiezioni, 55, 290, 140, 165, 100, 95);
        p.add(new JScrollPane(tblProiezioni), BorderLayout.CENTER);
        p.add(barraDestra(bottone("Visualizza dettagli / Prenota", e -> apriDettaglioSelezionata())),
                BorderLayout.SOUTH);
        return p;
    }

    /**
     * Costruisce la schermata con i dettagli della proiezione e l'eventuale prenotazione.
     * @return pannello di dettaglio proiezione
     */
    private JPanel creaPannelloDettaglio() {
        JPanel p = new JPanel(new BorderLayout(12, 12));
        p.setBorder(new EmptyBorder(24, 90, 24, 90));
        p.add(intestazione("Dettagli proiezione", 22f, JLabel.CENTER), BorderLayout.NORTH);

        JPanel info = new JPanel(new GridLayout(9, 2, 10, 8));
        info.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createTitledBorder("Scheda film e proiezione"),
                new EmptyBorder(12, 16, 12, 16)));
        lblDetId = new JLabel();
        lblDetTitolo = new JLabel();
        lblDetGenere = new JLabel();
        lblDetRegista = new JLabel();
        lblDetDurata = new JLabel();
        lblDetEta = new JLabel();
        lblDetDataOra = new JLabel();
        lblDetPrezzo = new JLabel();
        lblDetPosti = new JLabel();
        aggiungiCoppia(info, "ID proiezione:", lblDetId);
        aggiungiCoppia(info, "Titolo (anno):", lblDetTitolo);
        aggiungiCoppia(info, "Genere:", lblDetGenere);
        aggiungiCoppia(info, "Regista:", lblDetRegista);
        aggiungiCoppia(info, "Durata:", lblDetDurata);
        aggiungiCoppia(info, "Età minima:", lblDetEta);
        aggiungiCoppia(info, "Data e ora:", lblDetDataOra);
        aggiungiCoppia(info, "Costo biglietto:", lblDetPrezzo);
        aggiungiCoppia(info, "Posti liberi:", lblDetPosti);

        pnlPrenotazioneCliente = new JPanel(new FlowLayout(FlowLayout.LEFT, 12, 10));
        pnlPrenotazioneCliente.setBorder(BorderFactory.createTitledBorder("Nuova prenotazione"));
        spnNumBiglietti = new JSpinner(new SpinnerNumberModel(1, 1, CAPIENZA_SALA, 1));
        spnNumBiglietti.addChangeListener(e -> aggiornaStimaTotale());
        lblStimaTotale = new JLabel("Totale: EUR 0.00");
        lblStimaTotale.setFont(lblStimaTotale.getFont().deriveFont(Font.BOLD));
        btnConfermaPrenotazione = bottone("Conferma prenotazione", e -> eseguiPrenotazioneCorrente());
        lblStatoPrenotazione = new JLabel();
        lblStatoPrenotazione.setForeground(new Color(160, 40, 40));
        pnlPrenotazioneCliente.add(new JLabel("Numero biglietti:"));
        pnlPrenotazioneCliente.add(spnNumBiglietti);
        pnlPrenotazioneCliente.add(lblStimaTotale);
        pnlPrenotazioneCliente.add(btnConfermaPrenotazione);
        pnlPrenotazioneCliente.add(lblStatoPrenotazione);

        JPanel center = new JPanel(new BorderLayout(0, 16));
        center.add(info, BorderLayout.CENTER);
        center.add(pnlPrenotazioneCliente, BorderLayout.SOUTH);
        p.add(center, BorderLayout.CENTER);
        p.add(barraDestra(bottone("Torna ai risultati", e -> {
            cardLayout.show(rootPanel, CARD_PROIEZIONI);
            caricaProiezioni();
        })), BorderLayout.SOUTH);
        return p;
    }

    /**
     * Costruisce la dashboard dedicata al cliente autenticato.
     * @return pannello area cliente
     */
    private JPanel creaPannelloCliente() {
        JPanel p = new JPanel(new BorderLayout(10, 10));
        p.setBorder(new EmptyBorder(14, 16, 14, 16));

        lblClienteWelcome = intestazione("Area Cliente", 18f, JLabel.LEFT);
        JPanel header = new JPanel(new BorderLayout());
        header.add(lblClienteWelcome, BorderLayout.WEST);
        header.add(barraDestra(
                bottone("Cerca proiezioni e prenota", e -> apriSchermataProiezioni(false, "")),
                bottone("Logout", e -> eseguiLogout())
        ), BorderLayout.EAST);
        p.add(header, BorderLayout.NORTH);

        JTabbedPane tabs = new JTabbedPane();
        modelPrenAttive = creaModello("Codice", "Film", "Data / Ora", "Biglietti", "Unitario (EUR)", "Totale (EUR)");
        tblPrenAttive = creaTabella(modelPrenAttive, null);
        impostaLarghezze(tblPrenAttive, 130, 290, 165, 80, 110, 110);
        JPanel tabAttive = new JPanel(new BorderLayout(8, 8));
        tabAttive.add(new JScrollPane(tblPrenAttive), BorderLayout.CENTER);
        tabAttive.add(barraDestra(
                bottone("Aggiorna", e -> aggiornaPrenotazioniCliente()),
                bottone("Modifica data / proiezione", e -> apriDialogModificaPrenotazione()),
                bottone("Cancella prenotazione", e -> eseguiCancellaPrenotazione())
        ), BorderLayout.SOUTH);

        modelPrenTutte = creaModello("Codice", "Film", "Data / Ora", "Biglietti", "Unitario (EUR)", "Totale (EUR)");
        JTable tblTutte = creaTabella(modelPrenTutte, null);
        impostaLarghezze(tblTutte, 130, 290, 165, 80, 110, 110);
        JPanel tabTutte = new JPanel(new BorderLayout(8, 8));
        tabTutte.add(new JScrollPane(tblTutte), BorderLayout.CENTER);
        tabTutte.add(barraDestra(bottone("Aggiorna", e -> aggiornaPrenotazioniCliente())), BorderLayout.SOUTH);

        tabs.addTab("Prenotazioni attive (future)", tabAttive);
        tabs.addTab("Tutte le mie prenotazioni", tabTutte);
        p.add(tabs, BorderLayout.CENTER);
        return p;
    }

    /**
     * Costruisce la dashboard dedicata al proiezionista autenticato.
     * @return pannello area proiezionista
     */
    private JPanel creaPannelloProiezionista() {
        JPanel p = new JPanel(new BorderLayout(10, 10));
        p.setBorder(new EmptyBorder(14, 16, 14, 16));

        lblProiezionistaWelcome = intestazione("Area Proiezionista", 18f, JLabel.LEFT);
        JPanel header = new JPanel(new BorderLayout());
        header.add(lblProiezionistaWelcome, BorderLayout.WEST);
        header.add(bottone("Logout", e -> eseguiLogout()), BorderLayout.EAST);
        p.add(header, BorderLayout.NORTH);

        JTabbedPane tabs = new JTabbedPane();

        JPanel tabNuova = new JPanel(new BorderLayout(8, 8));
        JPanel form = creaBoxForm("Inserisci nuovo film e dati proiezione");
        txtNewTitolo = new JTextField(22);
        txtNewGenere = new JTextField(22);
        txtNewRegista = new JTextField(22);
        txtNewAnno = new JTextField(10);
        txtNewDurata = new JTextField(10);
        txtNewEta = new JTextField("0", 10);
        txtNewDataOra = new JTextField(18);
        txtNewPrezzo = new JTextField(10);
        aggiungiRiga(form, 0, "Titolo film*:", txtNewTitolo);
        aggiungiRiga(form, 1, "Genere*:", txtNewGenere);
        aggiungiRiga(form, 2, "Regista*:", txtNewRegista);
        aggiungiRiga(form, 3, "Anno di uscita*:", txtNewAnno);
        aggiungiRiga(form, 4, "Durata (minuti)*:", txtNewDurata);
        aggiungiRiga(form, 5, "Età minima (0 = tutti)*:", txtNewEta);
        aggiungiRiga(form, 6, "Data e ora (YYYY-MM-DD HH:MM)*:", txtNewDataOra);
        aggiungiRiga(form, 7, "Costo biglietto (EUR)*:", txtNewPrezzo);
        JPanel nuovaBtns = new JPanel(new FlowLayout(FlowLayout.CENTER, 12, 8));
        nuovaBtns.add(bottone("Svuota campi", e -> pulisciFormProiezione()));
        nuovaBtns.add(bottone("Inserisci proiezione", e -> eseguiInserimentoProiezione()));
        tabNuova.add(form, BorderLayout.CENTER);
        tabNuova.add(nuovaBtns, BorderLayout.SOUTH);

        txtFiltroPian = new JTextField(20);
        txtFiltroPian.addActionListener(e -> caricaProiezioniTempo("1"));
        modelPian = creaModello("ID", "Titolo", "Genere", "Data / Ora", "Prezzo (EUR)", "Posti liberi");
        tblPian = creaTabella(modelPian, null);
        impostaLarghezze(tblPian, 55, 290, 140, 165, 100, 95);
        JPanel tabPian = creaTabListaProiezioni(txtFiltroPian, tblPian,
                () -> caricaProiezioniTempo("1"),
                bottone("Modifica data / prezzo", e -> apriDialogModificaProiezione()),
                bottone("Elimina proiezione", e -> eseguiEliminaProiezione()),
                bottone("Statistiche", e -> mostraStatistiche(tblPian, listaPian)));

        txtFiltroStor = new JTextField(20);
        txtFiltroStor.addActionListener(e -> caricaProiezioniTempo("2"));
        modelStor = creaModello("ID", "Titolo", "Genere", "Data / Ora", "Prezzo (EUR)", "Posti liberi");
        tblStor = creaTabella(modelStor, null);
        impostaLarghezze(tblStor, 55, 290, 140, 165, 100, 95);
        JPanel tabStor = creaTabListaProiezioni(txtFiltroStor, tblStor,
                () -> caricaProiezioniTempo("2"),
                bottone("Statistiche", e -> mostraStatistiche(tblStor, listaStor)));

        tabs.addTab("Nuova proiezione", tabNuova);
        tabs.addTab("Proiezioni pianificate (future)", tabPian);
        tabs.addTab("Proiezioni storiche (passate)", tabStor);
        p.add(tabs, BorderLayout.CENTER);
        return p;
    }

    /**
     * Costruisce la dashboard dedicata al bigliettaio autenticato.
     * @return pannello area bigliettaio
     */
    private JPanel creaPannelloBigliettaio() {
        JPanel p = new JPanel(new BorderLayout(10, 10));
        p.setBorder(new EmptyBorder(14, 16, 14, 16));

        lblBigliettaioWelcome = intestazione("Area Bigliettaio", 18f, JLabel.LEFT);
        JPanel header = new JPanel(new BorderLayout());
        header.add(lblBigliettaioWelcome, BorderLayout.WEST);
        header.add(bottone("Logout", e -> eseguiLogout()), BorderLayout.EAST);
        p.add(header, BorderLayout.NORTH);

        JTabbedPane tabs = new JTabbedPane();

        modelOggi = creaModello("Codice", "Cliente", "Film", "Data / Ora", "Biglietti", "Totale (EUR)");
        tblOggi = creaTabella(modelOggi, () -> mostraDettaglioBigliettaio(tblOggi, listaOggi));
        impostaLarghezze(tblOggi, 130, 180, 240, 165, 80, 100);
        JPanel tabOggi = new JPanel(new BorderLayout(8, 8));
        tabOggi.add(new JScrollPane(tblOggi), BorderLayout.CENTER);
        tabOggi.add(barraDestra(
                bottone("Aggiorna", e -> caricaPrenotazioniOdierne()),
                bottone("Visualizza dettaglio", e -> mostraDettaglioBigliettaio(tblOggi, listaOggi))
        ), BorderLayout.SOUTH);

        JPanel tabCerca = new JPanel(new BorderLayout(8, 8));
        JPanel filtri = new JPanel(new GridBagLayout());
        filtri.setBorder(BorderFactory.createTitledBorder("Criteri ricerca prenotazioni"));
        txtBiglCodice = new JTextField(10);
        txtBiglCliente = new JTextField(14);
        txtBiglFilm = new JTextField(14);
        txtBiglDataDa = new JTextField(10);
        txtBiglDataA = new JTextField(10);
        associaInvio(e -> caricaPrenotazioniRicerca(), txtBiglCodice, txtBiglCliente,
                txtBiglFilm, txtBiglDataDa, txtBiglDataA);

        GridBagConstraints gc = gbc();
        gc.gridy = 0;
        gc.gridx = 0; filtri.add(new JLabel("Codice:"), gc);
        gc.gridx = 1; filtri.add(txtBiglCodice, gc);
        gc.gridx = 2; filtri.add(new JLabel("Nome/Cognome cliente:"), gc);
        gc.gridx = 3; filtri.add(txtBiglCliente, gc);
        gc.gridx = 4; filtri.add(new JLabel("Titolo film:"), gc);
        gc.gridx = 5; filtri.add(txtBiglFilm, gc);
        gc.gridy = 1;
        gc.gridx = 0; filtri.add(new JLabel("Data da (YYYY-MM-DD):"), gc);
        gc.gridx = 1; filtri.add(txtBiglDataDa, gc);
        gc.gridx = 2; filtri.add(new JLabel("Data a (YYYY-MM-DD):"), gc);
        gc.gridx = 3; filtri.add(txtBiglDataA, gc);
        gc.gridx = 4; filtri.add(bottone("Cerca", e -> caricaPrenotazioniRicerca()), gc);
        gc.gridx = 5; filtri.add(bottone("Pulisci", e -> {
            txtBiglCodice.setText("");
            txtBiglCliente.setText("");
            txtBiglFilm.setText("");
            txtBiglDataDa.setText("");
            txtBiglDataA.setText("");
        }), gc);

        modelBiglRicerca = creaModello("Codice", "Cliente", "Film", "Data / Ora", "Biglietti", "Totale (EUR)");
        tblBiglRicerca = creaTabella(modelBiglRicerca,
                () -> mostraDettaglioBigliettaio(tblBiglRicerca, listaBiglRicerca));
        impostaLarghezze(tblBiglRicerca, 130, 180, 240, 165, 80, 100);
        tabCerca.add(filtri, BorderLayout.NORTH);
        tabCerca.add(new JScrollPane(tblBiglRicerca), BorderLayout.CENTER);
        tabCerca.add(barraDestra(bottone("Visualizza dettaglio",
                e -> mostraDettaglioBigliettaio(tblBiglRicerca, listaBiglRicerca))), BorderLayout.SOUTH);

        tabs.addTab("Prenotazioni di oggi", tabOggi);
        tabs.addTab("Cerca prenotazioni", tabCerca);
        p.add(tabs, BorderLayout.CENTER);
        return p;
    }

    /**
     * Effettua l'autenticazione dell'utente e apre l'area corrispondente al ruolo.
     */
    private void eseguiLogin() {
        String user = txtLoginUser.getText().trim();
        String pass = new String(txtLoginPass.getPassword());
        if (user.isEmpty() || pass.isEmpty()) {
            avviso("Inserire username e password.");
            return;
        }
        eseguiTask(() -> conn.login(user, pass), s -> {
            sessione = s;
            txtLoginPass.setText("");
            String info = s.nome() + " " + s.cognome() + " (" + s.username() + ")";
            switch (s.ruolo()) {
                case CLIENTE -> {
                    lblClienteWelcome.setText("Area Cliente - " + info);
                    cardLayout.show(rootPanel, CARD_CLIENTE);
                    aggiornaPrenotazioniCliente();
                }
                case PROIEZIONISTA -> {
                    lblProiezionistaWelcome.setText("Area Proiezionista - " + info);
                    cardLayout.show(rootPanel, CARD_PROIEZIONISTA);
                    caricaDatiProiezionista();
                }
                case BIGLIETTAIO -> {
                    lblBigliettaioWelcome.setText("Area Bigliettaio - " + info);
                    cardLayout.show(rootPanel, CARD_BIGLIETTAIO);
                    caricaPrenotazioniOdierne();
                }
            }
        });
    }

    /**
     * Esegue il logout dal server e ripulisce lo stato locale dell'interfaccia.
     */
    private void eseguiLogout() {
        eseguiTask(() -> {
            conn.logout();
            return null;
        }, u -> {
            sessione = null;
            proiezioneCorrente = null;
            listaProiezioni.clear();
            listaPrenAttive.clear();
            listaPian.clear();
            listaStor.clear();
            listaOggi.clear();
            listaBiglRicerca.clear();
            modelProiezioni.setRowCount(0);
            modelPrenAttive.setRowCount(0);
            modelPrenTutte.setRowCount(0);
            modelPian.setRowCount(0);
            modelStor.setRowCount(0);
            modelOggi.setRowCount(0);
            modelBiglRicerca.setRowCount(0);
            cardLayout.show(rootPanel, CARD_HOME);
        });
    }

    /**
     * Valida e invia al server la richiesta di registrazione di un nuovo cliente.
     */
    private void eseguiRegistrazione() {
        String u = txtRegUser.getText().trim();
        String n = txtRegNome.getText().trim();
        String c = txtRegCognome.getText().trim();
        String pw = new String(txtRegPass.getPassword());
        String dn = txtRegDataNascita.getText().trim();
        String dom = txtRegDomicilio.getText().trim();
        if (u.isEmpty() || n.isEmpty() || c.isEmpty() || pw.trim().isEmpty() || dom.isEmpty()) {
            avviso("Compilare tutti i campi obbligatori (*).");
            return;
        }
        eseguiTask(() -> conn.registraCliente(u, n, c, pw, dn, dom), msg -> {
            info(msg, "Registrazione completata");
            pulisciRegistrazione();
            txtLoginUser.setText(u);
            cardLayout.show(rootPanel, CARD_HOME);
        });
    }

    /**
     * Svuota tutti i campi del modulo di registrazione.
     */
    private void pulisciRegistrazione() {
        txtRegUser.setText("");
        txtRegNome.setText("");
        txtRegCognome.setText("");
        txtRegPass.setText("");
        txtRegDataNascita.setText("");
        txtRegDomicilio.setText("");
    }

    /**
     * Apre la schermata di ricerca proiezioni impostando eventualmente il filtro guest a 3 mesi.
     * @param guestTreMesi <code>true</code> per limitare i risultati ai prossimi 3 mesi
     * @param titoloIniziale titolo parziale o completo da precompilare
     */
    private void apriSchermataProiezioni(boolean guestTreMesi, String titoloIniziale) {
        modalitaGuestTreMesi = guestTreMesi;
        txtFiltroTitolo.setText(titoloIniziale);
        txtFiltroGenere.setText("");
        txtFiltroPrezzoMin.setText("");
        txtFiltroPrezzoMax.setText("");
        if (guestTreMesi) {
            LocalDate oggi = LocalDate.now();
            txtFiltroDataDa.setText(oggi.toString());
            txtFiltroDataA.setText(oggi.plusMonths(3).toString());
            chkSoloFuture.setSelected(true);
            chkSoloFuture.setEnabled(false);
            lblHeaderProiezioni.setText("Proiezioni nei prossimi 3 mesi (Guest)");
        } else {
            txtFiltroDataDa.setText("");
            txtFiltroDataA.setText("");
            chkSoloFuture.setSelected(true);
            chkSoloFuture.setEnabled(true);
            lblHeaderProiezioni.setText(sessione != null && sessione.ruolo() == Ruolo.CLIENTE
                    ? "Ricerca proiezioni e prenotazione" : "Ricerca proiezioni");
        }
        cardLayout.show(rootPanel, CARD_PROIEZIONI);
        caricaProiezioni();
    }

    /**
     * Ripristina i filtri di ricerca proiezioni mantenendo la modalità attiva corrente.
     */
    private void resetFiltriProiezioni() {
        apriSchermataProiezioni(modalitaGuestTreMesi, "");
    }

    /**
     * Esegue la ricerca proiezioni secondo i filtri correnti e aggiorna la tabella.
     */
    private void caricaProiezioni() {
        String tit = txtFiltroTitolo.getText().trim();
        String gen = txtFiltroGenere.getText().trim();
        String dDa = txtFiltroDataDa.getText().trim();
        String dA = txtFiltroDataA.getText().trim();
        String pMin = txtFiltroPrezzoMin.getText().trim();
        String pMax = txtFiltroPrezzoMax.getText().trim();
        String tempo = chkSoloFuture.isSelected() ? "1" : "0";
        boolean soloTreMesi = modalitaGuestTreMesi;

        eseguiTask(() -> {
            List<ProiezioneInfo> trovate = conn.cercaProiezioni(tit, gen, dDa, dA, pMin, pMax, tempo);
            if (!soloTreMesi) {
                return trovate;
            }
            LocalDateTime now = LocalDateTime.now();
            LocalDateTime limite = now.plusMonths(3);
            List<ProiezioneInfo> filtrate = new ArrayList<>();
            for (ProiezioneInfo x : trovate) {
                LocalDateTime dt = parseTimestampSafe(x.dataOra());
                if (dt.isAfter(now) && !dt.isAfter(limite)) {
                    filtrate.add(x);
                }
            }
            return filtrate;
        }, res -> {
            listaProiezioni = res;
            popolaProiezioni(modelProiezioni, res);
        });
    }

    /**
     * Richiede al server il dettaglio della proiezione selezionata e apre la relativa schermata.
     */
    private void apriDettaglioSelezionata() {
        int row = tblProiezioni.getSelectedRow();
        if (row < 0 || row >= listaProiezioni.size()) {
            avviso("Seleziona prima una proiezione dall'elenco.");
            return;
        }
        int id = listaProiezioni.get(row).idProiezione();
        eseguiTask(() -> conn.visualizzaProiezione(id), d -> {
            mostraDettaglioProiezione(d);
            cardLayout.show(rootPanel, CARD_DETTAGLIO);
        });
    }

    /**
     * Aggiorna i campi visivi della schermata di dettaglio proiezione.
     * @param p dati dettagliati della proiezione
     */
    private void mostraDettaglioProiezione(ProiezioneInfo p) {
        proiezioneCorrente = p;
        lblDetId.setText(String.valueOf(p.idProiezione()));
        lblDetTitolo.setText(p.titolo() + " (" + p.anno() + ")");
        lblDetGenere.setText(p.genere());
        lblDetRegista.setText(p.regista());
        lblDetDurata.setText(p.durataMinuti() + " min");
        lblDetEta.setText(p.etaMinima() == 0 ? "Per tutti" : "VM" + p.etaMinima());
        lblDetDataOra.setText(formattaDataOra(p.dataOra()));
        lblDetPrezzo.setText("EUR " + p.prezzoBiglietto());
        lblDetPosti.setText(p.postiDisponibili() + " / " + CAPIENZA_SALA);

        boolean eCliente = sessione != null && sessione.ruolo() == Ruolo.CLIENTE;
        pnlPrenotazioneCliente.setVisible(eCliente);
        if (eCliente) {
            boolean futura = parseTimestampSafe(p.dataOra()).isAfter(LocalDateTime.now());
            int posti = p.postiDisponibili();
            if (!futura || posti <= 0) {
                spnNumBiglietti.setEnabled(false);
                btnConfermaPrenotazione.setEnabled(false);
                lblStatoPrenotazione.setText(!futura ? "Proiezione già iniziata o passata." : "Posti esauriti.");
            } else {
                spnNumBiglietti.setModel(new SpinnerNumberModel(1, 1, posti, 1));
                spnNumBiglietti.setEnabled(true);
                btnConfermaPrenotazione.setEnabled(true);
                lblStatoPrenotazione.setText("");
            }
            aggiornaStimaTotale();
        }
    }

    /**
     * Calcola e mostra il totale stimato per il numero di biglietti selezionato.
     */
    private void aggiornaStimaTotale() {
        if (proiezioneCorrente == null) {
            return;
        }
        int num = (Integer) spnNumBiglietti.getValue();
        try {
            BigDecimal tot = new BigDecimal(proiezioneCorrente.prezzoBiglietto())
                    .multiply(BigDecimal.valueOf(num))
                    .setScale(2, RoundingMode.HALF_UP);
            lblStimaTotale.setText("Totale: EUR " + tot.toPlainString());
        } catch (NumberFormatException e) {
            lblStimaTotale.setText("Totale: n/d");
        }
    }

    /**
     * Invia la richiesta di creazione prenotazione per la proiezione aperta nel dettaglio.
     */
    private void eseguiPrenotazioneCorrente() {
        if (sessione == null || proiezioneCorrente == null) {
            return;
        }
        int num = (Integer) spnNumBiglietti.getValue();
        int idProj = proiezioneCorrente.idProiezione();
        if (!conferma("Confermare la prenotazione di " + num + " bigliett" + (num == 1 ? "o" : "i")
                + " per '" + proiezioneCorrente.titolo() + "'?\n" + lblStimaTotale.getText(),
                "Conferma prenotazione")) {
            return;
        }
        eseguiTask(() -> new Object[] {
                conn.creaPrenotazione(sessione.username(), idProj, num),
                conn.visualizzaProiezione(idProj)
        }, dati -> {
            String[] res = (String[]) dati[0];
            mostraDettaglioProiezione((ProiezioneInfo) dati[1]);
            aggiornaPrenotazioniCliente();
            info("Prenotazione confermata!\nCodice univoco: " + res[0] + "\nTotale: EUR " + res[1],
                    "Prenotazione riuscita");
        });
    }

    /**
     * Ricarica le prenotazioni attive e complessive del cliente corrente.
     */
    private void aggiornaPrenotazioniCliente() {
        if (sessione == null || sessione.ruolo() != Ruolo.CLIENTE) {
            return;
        }
        String username = sessione.username();
        eseguiTask(() -> conn.miePrenotazioni(username), tutte -> {
            LocalDateTime now = LocalDateTime.now();
            List<PrenotazioneClienteInfo> attive = new ArrayList<>();
            for (PrenotazioneClienteInfo pr : tutte) {
                if (parseTimestampSafe(pr.dataOraProiezione()).isAfter(now)) {
                    attive.add(pr);
                }
            }
            listaPrenAttive = attive;
            popolaPrenotazioniCliente(modelPrenAttive, attive);
            popolaPrenotazioniCliente(modelPrenTutte, tutte);
        });
    }

    /**
     * Apre una finestra di dialogo per spostare una prenotazione attiva su un'altra proiezione futura.
     */
    private void apriDialogModificaPrenotazione() {
        int row = tblPrenAttive.getSelectedRow();
        if (row < 0 || row >= listaPrenAttive.size()) {
            avviso("Seleziona una prenotazione attiva da modificare.");
            return;
        }
        PrenotazioneClienteInfo sel = listaPrenAttive.get(row);
        JDialog d = new JDialog(this, "Modifica prenotazione " + sel.codiceUnivoco(), true);
        d.setSize(740, 430);
        d.setLocationRelativeTo(this);
        d.setLayout(new BorderLayout(8, 8));

        JTextField txtTit = new JTextField(sel.titoloFilm(), 20);
        DefaultTableModel mod = creaModello("ID", "Titolo", "Genere", "Data / Ora", "Prezzo (EUR)", "Posti liberi");
        JTable tbl = creaTabella(mod, null);
        impostaLarghezze(tbl, 50, 220, 110, 150, 90, 90);
        List<ProiezioneInfo> future = new ArrayList<>();

        Runnable carica = () -> eseguiTask(
                () -> conn.cercaProiezioni(txtTit.getText().trim(), "", "", "", "", "", "1"),
                res -> {
                    future.clear();
                    future.addAll(res);
                    popolaProiezioni(mod, res);
                });
        txtTit.addActionListener(e -> carica.run());

        JPanel top = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 6));
        top.add(new JLabel("Filtra per titolo:"));
        top.add(txtTit);
        top.add(bottone("Cerca proiezioni future", e -> carica.run()));

        d.add(top, BorderLayout.NORTH);
        d.add(new JScrollPane(tbl), BorderLayout.CENTER);
        d.add(barraDestra(
                bottone("Annulla", e -> d.dispose()),
                bottone("Sposta su questa proiezione", e -> {
                    int i = tbl.getSelectedRow();
                    if (i < 0 || i >= future.size()) {
                        JOptionPane.showMessageDialog(d, "Seleziona la nuova proiezione.",
                                "Attenzione", JOptionPane.WARNING_MESSAGE);
                        return;
                    }
                    int nuovoId = future.get(i).idProiezione();
                    eseguiTask(() -> conn.modificaPrenotazione(sessione.username(), sel.codiceUnivoco(), nuovoId),
                            res -> {
                                d.dispose();
                                info("Prenotazione " + res[0] + " aggiornata!\nNuovo totale: EUR " + res[1],
                                        "Modifica completata");
                                aggiornaPrenotazioniCliente();
                            });
                })
        ), BorderLayout.SOUTH);

        carica.run();
        d.setVisible(true);
    }

    /**
     * Cancella la prenotazione attiva selezionata previa conferma dell'utente.
     */
    private void eseguiCancellaPrenotazione() {
        int row = tblPrenAttive.getSelectedRow();
        if (row < 0 || row >= listaPrenAttive.size()) {
            avviso("Seleziona una prenotazione attiva da cancellare.");
            return;
        }
        PrenotazioneClienteInfo pr = listaPrenAttive.get(row);
        if (!conferma("Cancellare la prenotazione " + pr.codiceUnivoco() + " per '" + pr.titoloFilm()
                + "' (" + formattaDataOra(pr.dataOraProiezione()) + ")?", "Conferma cancellazione")) {
            return;
        }
        eseguiTask(() -> conn.cancellaPrenotazione(sessione.username(), pr.codiceUnivoco()), msg -> {
            info(msg, "Cancellazione effettuata");
            aggiornaPrenotazioniCliente();
        });
    }

    /**
     * Valida il modulo proiezionista e inserisce una nuova proiezione tramite server.
     */
    private void eseguiInserimentoProiezione() {
        String tit = txtNewTitolo.getText().trim();
        String gen = txtNewGenere.getText().trim();
        String reg = txtNewRegista.getText().trim();
        String dataOra = txtNewDataOra.getText().trim();
        if (tit.isEmpty() || gen.isEmpty() || reg.isEmpty() || dataOra.isEmpty()) {
            avviso("Compilare tutti i campi obbligatori (*).");
            return;
        }
        int anno;
        int durata;
        int eta;
        double prezzo;
        try {
            anno = Integer.parseInt(txtNewAnno.getText().trim());
            durata = Integer.parseInt(txtNewDurata.getText().trim());
            eta = Integer.parseInt(txtNewEta.getText().trim());
            prezzo = Double.parseDouble(txtNewPrezzo.getText().trim().replace(",", "."));
            if (!Double.isFinite(prezzo)) {
                throw new NumberFormatException();
            }
        } catch (NumberFormatException e) {
            avviso("Anno, durata, età minima o prezzo non validi.");
            return;
        }
        eseguiTask(() -> conn.aggiungiProiezione(tit, gen, reg, anno, durata, eta, dataOra, prezzo), msg -> {
            info(msg, "Proiezione inserita");
            pulisciFormProiezione();
            caricaProiezioniTempo("1");
        });
    }

    /**
     * Ripulisce tutti i campi del modulo di inserimento proiezione.
     */
    private void pulisciFormProiezione() {
        txtNewTitolo.setText("");
        txtNewGenere.setText("");
        txtNewRegista.setText("");
        txtNewAnno.setText("");
        txtNewDurata.setText("");
        txtNewEta.setText("0");
        txtNewDataOra.setText("");
        txtNewPrezzo.setText("");
    }

    /**
     * Carica insieme le proiezioni pianificate (future) e storiche (passate).
     */
    private void caricaDatiProiezionista() {
        String fp = txtFiltroPian.getText().trim();
        String fs = txtFiltroStor.getText().trim();
        eseguiTask(() -> new Object[] {
                conn.cercaProiezioni(fp, "", "", "", "", "", "1"),
                conn.cercaProiezioni(fs, "", "", "", "", "", "2")
        }, res -> {
            @SuppressWarnings("unchecked")
            List<ProiezioneInfo> pian = (List<ProiezioneInfo>) res[0];
            @SuppressWarnings("unchecked")
            List<ProiezioneInfo> stor = (List<ProiezioneInfo>) res[1];
            listaPian = pian;
            listaStor = stor;
            popolaProiezioni(modelPian, pian);
            popolaProiezioni(modelStor, stor);
        });
    }

    /**
     * Ricarica una sola delle due tabelle del proiezionista.
     * @param tempo <code>"1"</code> per future, <code>"2"</code> per storiche
     */
    private void caricaProiezioniTempo(String tempo) {
        String filtro = "1".equals(tempo) ? txtFiltroPian.getText().trim() : txtFiltroStor.getText().trim();
        eseguiTask(() -> conn.cercaProiezioni(filtro, "", "", "", "", "", tempo), res -> {
            if ("1".equals(tempo)) {
                listaPian = res;
                popolaProiezioni(modelPian, res);
            } else {
                listaStor = res;
                popolaProiezioni(modelStor, res);
            }
        });
    }

    /**
     * Apre un dialogo per modificare data/ora ed eventualmente prezzo di una proiezione pianificata.
     */
    private void apriDialogModificaProiezione() {
        int row = tblPian.getSelectedRow();
        if (row < 0 || row >= listaPian.size()) {
            avviso("Seleziona una proiezione pianificata da modificare.");
            return;
        }
        ProiezioneInfo p = listaPian.get(row);
        String iniziale = p.dataOra().length() >= 16 ? p.dataOra().substring(0, 16) : p.dataOra();
        JTextField txtData = new JTextField(iniziale, 18);
        JTextField txtPrezzo = new JTextField("", 10);
        JPanel form = new JPanel(new GridBagLayout());
        aggiungiRiga(form, 0, "Nuova data e ora (YYYY-MM-DD HH:MM):", txtData);
        aggiungiRiga(form, 1, "Nuovo prezzo EUR (vuoto = invariato):", txtPrezzo);

        if (JOptionPane.showConfirmDialog(this, form,
                "Modifica proiezione #" + p.idProiezione() + " - " + p.titolo(),
                JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE) != JOptionPane.OK_OPTION) {
            return;
        }
        String nuovaData = txtData.getText().trim();
        if (nuovaData.isEmpty()) {
            avviso("Inserire la nuova data e ora.");
            return;
        }
        String nuovoPrezzo = txtPrezzo.getText().trim().replace(",", ".");
        eseguiTask(() -> conn.modificaProiezione(p.idProiezione(), nuovaData, nuovoPrezzo), msg -> {
            info(msg, "Modifica completata");
            caricaProiezioniTempo("1");
        });
    }

    /**
     * Elimina la proiezione pianificata selezionata previa conferma.
     */
    private void eseguiEliminaProiezione() {
        int row = tblPian.getSelectedRow();
        if (row < 0 || row >= listaPian.size()) {
            avviso("Seleziona una proiezione pianificata da eliminare.");
            return;
        }
        ProiezioneInfo p = listaPian.get(row);
        if (!conferma("Eliminare la proiezione #" + p.idProiezione() + " ('" + p.titolo()
                + "' del " + formattaDataOra(p.dataOra()) + ")?", "Conferma eliminazione")) {
            return;
        }
        eseguiTask(() -> conn.eliminaProiezione(p.idProiezione()), msg -> {
            info(msg, "Eliminazione effettuata");
            caricaProiezioniTempo("1");
        });
    }

    /**
     * Richiede e mostra in una finestra modale le statistiche di vendita della proiezione selezionata.
     * @param tbl tabella da cui leggere la riga selezionata
     * @param lista elenco proiezioni corrispondente alle righe della tabella
     */
    private void mostraStatistiche(JTable tbl, List<ProiezioneInfo> lista) {
        int row = tbl.getSelectedRow();
        if (row < 0 || row >= lista.size()) {
            avviso("Seleziona prima una proiezione.");
            return;
        }
        int id = lista.get(row).idProiezione();
        eseguiTask(() -> conn.statisticheProiezione(id), s -> info(
                "Film: " + s.titolo()
                        + "\nData e ora: " + formattaDataOra(s.dataOra())
                        + "\nPosti disponibili: " + s.postiDisponibili() + " / " + CAPIENZA_SALA
                        + "\nBiglietti venduti: " + s.bigliettiVenduti()
                        + "\nIncasso totale: EUR " + s.incassoTotale(),
                "Statistiche proiezione #" + id));
    }

    /**
     * Carica le prenotazioni relative alla data odierna per il bigliettaio.
     */
    private void caricaPrenotazioniOdierne() {
        String oggi = LocalDate.now().toString();
        eseguiTask(() -> conn.cercaPrenotazioni("", "", "", oggi, oggi), res -> {
            listaOggi = res;
            popolaBigliettaio(modelOggi, res);
        });
    }

    /**
     * Esegue la ricerca prenotazioni usando i criteri impostati dal bigliettaio.
     */
    private void caricaPrenotazioniRicerca() {
        String cod = txtBiglCodice.getText().trim();
        String cli = txtBiglCliente.getText().trim();
        String film = txtBiglFilm.getText().trim();
        String da = txtBiglDataDa.getText().trim();
        String a = txtBiglDataA.getText().trim();
        eseguiTask(() -> conn.cercaPrenotazioni(cod, cli, film, da, a), res -> {
            listaBiglRicerca = res;
            popolaBigliettaio(modelBiglRicerca, res);
        });
    }

    /**
     * Mostra una finestra con tutti i dettagli richiesti per la prenotazione selezionata.
     * @param tbl tabella da cui leggere la riga selezionata
     * @param lista elenco dati corrispondente alle righe della tabella
     */
    private void mostraDettaglioBigliettaio(JTable tbl, List<PrenotazioneBigliettaioInfo> lista) {
        int row = tbl.getSelectedRow();
        if (row < 0 || row >= lista.size()) {
            avviso("Seleziona prima una prenotazione.");
            return;
        }
        PrenotazioneBigliettaioInfo p = lista.get(row);
        info("Codice prenotazione: " + p.codiceUnivoco()
                + "\nCliente: " + p.nomeCompleto() + " (" + p.usernameCliente() + ")"
                + "\nFilm: " + p.titoloFilm()
                + "\nData e ora: " + formattaDataOra(p.dataOraProiezione())
                + "\nNumero biglietti: " + p.numeroBiglietti()
                + "\nCosto unitario: EUR " + p.costoUnitario()
                + "\nCosto totale: EUR " + p.costoTotale(),
                "Dettaglio prenotazione " + p.codiceUnivoco());
    }

    /**
     * Esegue un'operazione di rete in background con gestione errori centralizzata.
     * @param <T> tipo del risultato restituito dal lavoro asincrono
     * @param lavoro operazione da eseguire fuori dall'EDT
     * @param onSuccess callback eseguita sull'EDT in caso di successo
     */
    private <T> void eseguiTask(Callable<T> lavoro, Consumer<T> onSuccess) {
        if (richiestaInCorso) {
            return;
        }
        richiestaInCorso = true;
        busyOverlay.setVisible(true);
        new SwingWorker<T, Void>() {
            @Override
            protected T doInBackground() throws Exception {
                return lavoro.call();
            }

            @Override
            protected void done() {
                richiestaInCorso = false;
                busyOverlay.setVisible(false);
                try {
                    T result = get();
                    if (onSuccess != null) {
                        onSuccess.accept(result);
                    }
                } catch (Exception ex) {
                    Throwable causa = ex.getCause() != null ? ex.getCause() : ex;
                    if (causa instanceof ServerException) {
                        avviso(causa.getMessage());
                    } else if (causa instanceof IOException) {
                        errore("Errore di comunicazione con il server:\n" + causa.getMessage());
                    } else {
                        errore("Errore inatteso:\n" + causa.getMessage());
                    }
                }
            }
        }.execute();
    }

    /**
     * Crea una scheda tabellare con filtro titolo e pulsanti operativi per il proiezionista.
     * @param filtro campo di testo per filtrare il titolo
     * @param tbl tabella da mostrare
     * @param ricarica azione di ricaricamento
     * @param azioni pulsanti da posizionare nella barra inferiore
     * @return pannello completo della scheda
     */
    private JPanel creaTabListaProiezioni(JTextField filtro, JTable tbl, Runnable ricarica, JButton... azioni) {
        JPanel tab = new JPanel(new BorderLayout(8, 8));
        JPanel top = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 4));
        top.add(new JLabel("Filtra per titolo:"));
        top.add(filtro);
        top.add(bottone("Cerca / Aggiorna", e -> ricarica.run()));
        tab.add(top, BorderLayout.NORTH);
        tab.add(new JScrollPane(tbl), BorderLayout.CENTER);
        if (azioni.length > 0) {
            tab.add(barraDestra(azioni), BorderLayout.SOUTH);
        }
        return tab;
    }

    /**
     * Crea un modello tabella di sola lettura.
     * @param colonne intestazioni delle colonne
     * @return modello tabella non modificabile
     */
    private static DefaultTableModel creaModello(String... colonne) {
        return new DefaultTableModel(colonne, 0) {
            @Override
            public boolean isCellEditable(int row, int column) {
                return false;
            }
        };
    }

    /**
     * Crea una tabella configurata a selezione singola con eventuale azione su doppio clic.
     * @param mod modello dati associato
     * @param onDoubleClick azione facoltativa sul doppio clic
     * @return tabella configurata
     */
    private static JTable creaTabella(DefaultTableModel mod, Runnable onDoubleClick) {
        JTable t = new JTable(mod);
        t.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        t.setRowHeight(24);
        t.getTableHeader().setReorderingAllowed(false);
        if (onDoubleClick != null) {
            t.addMouseListener(new MouseAdapter() {
                @Override
                public void mouseClicked(MouseEvent e) {
                    if (e.getClickCount() == 2) {
                        onDoubleClick.run();
                    }
                }
            });
        }
        return t;
    }

    /**
     * Imposta le larghezze preferite delle colonne di una tabella.
     * @param tbl tabella da configurare
     * @param widths larghezze in pixel nell'ordine delle colonne
     */
    private static void impostaLarghezze(JTable tbl, int... widths) {
        for (int i = 0; i < widths.length && i < tbl.getColumnModel().getColumnCount(); i++) {
            tbl.getColumnModel().getColumn(i).setPreferredWidth(widths[i]);
        }
    }

    /**
     * Popola un modello tabella con un elenco di proiezioni.
     * @param mod modello di destinazione
     * @param righe proiezioni da inserire
     */
    private static void popolaProiezioni(DefaultTableModel mod, List<ProiezioneInfo> righe) {
        mod.setRowCount(0);
        for (ProiezioneInfo p : righe) {
            mod.addRow(new Object[] {
                    p.idProiezione(), p.titolo(), p.genere(),
                    formattaDataOra(p.dataOra()), p.prezzoBiglietto(), p.postiDisponibili()
            });
        }
    }

    /**
     * Popola un modello tabella con le prenotazioni del cliente.
     * @param mod modello di destinazione
     * @param righe prenotazioni da inserire
     */
    private static void popolaPrenotazioniCliente(DefaultTableModel mod, List<PrenotazioneClienteInfo> righe) {
        mod.setRowCount(0);
        for (PrenotazioneClienteInfo p : righe) {
            mod.addRow(new Object[] {
                    p.codiceUnivoco(), p.titoloFilm(), formattaDataOra(p.dataOraProiezione()),
                    p.numeroBiglietti(), p.costoUnitario(), p.costoTotale()
            });
        }
    }

    /**
     * Popola un modello tabella con le prenotazioni visibili al bigliettaio.
     * @param mod modello di destinazione
     * @param righe prenotazioni da inserire
     */
    private static void popolaBigliettaio(DefaultTableModel mod, List<PrenotazioneBigliettaioInfo> righe) {
        mod.setRowCount(0);
        for (PrenotazioneBigliettaioInfo p : righe) {
            mod.addRow(new Object[] {
                    p.codiceUnivoco(), p.nomeCompleto(), p.titoloFilm(),
                    formattaDataOra(p.dataOraProiezione()), p.numeroBiglietti(), p.costoTotale()
            });
        }
    }

    /**
     * Crea un pannello riquadrato per i moduli di inserimento dati.
     * @param titolo testo del bordo titolato
     * @return pannello form pronto all'uso
     */
    private static JPanel creaBoxForm(String titolo) {
        JPanel p = new JPanel(new GridBagLayout());
        p.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createTitledBorder(titolo), new EmptyBorder(12, 14, 12, 14)));
        return p;
    }

    /**
     * Crea un'etichetta in grassetto usata come intestazione di schermata.
     * @param testo testo da visualizzare
     * @param size dimensione del carattere
     * @param align allineamento orizzontale Swing
     * @return etichetta formattata
     */
    private static JLabel intestazione(String testo, float size, int align) {
        JLabel l = new JLabel(testo, align);
        l.setFont(l.getFont().deriveFont(Font.BOLD, size));
        return l;
    }

    /**
     * Crea un pulsante con listener associato.
     * @param testo etichetta del pulsante
     * @param listener azione al clic
     * @return pulsante configurato
     */
    private static JButton bottone(String testo, ActionListener listener) {
        JButton b = new JButton(testo);
        b.addActionListener(listener);
        return b;
    }

    /**
     * Associa la pressione del tasto Invio a una lista di campi di testo.
     * @param listener azione da eseguire
     * @param campi campi di testo da collegare
     */
    private static void associaInvio(ActionListener listener, JTextField... campi) {
        for (JTextField c : campi) {
            c.addActionListener(listener);
        }
    }

    /**
     * Crea una barra orizzontale allineata a destra.
     * @param comps componenti da aggiungere
     * @return pannello barra
     */
    private static JPanel barraDestra(Component... comps) {
        JPanel p = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 4));
        for (Component c : comps) {
            p.add(c);
        }
        return p;
    }

    /**
     * Impila verticalmente una serie di pulsanti con spaziatura uniforme.
     * @param btns pulsanti da impilare
     * @return pannello verticale
     */
    private static JPanel colonnaBottoni(JButton... btns) {
        JPanel p = new JPanel(new GridLayout(btns.length, 1, 0, 8));
        for (JButton b : btns) {
            p.add(b);
        }
        return p;
    }

    /**
     * Restituisce vincoli standard per {@link GridBagLayout}.
     * @return oggetto <code>GridBagConstraints</code> preconfigurato
     */
    private static GridBagConstraints gbc() {
        GridBagConstraints g = new GridBagConstraints();
        g.insets = new Insets(4, 6, 4, 6);
        g.anchor = GridBagConstraints.WEST;
        g.fill = GridBagConstraints.HORIZONTAL;
        return g;
    }

    /**
     * Aggiunge una coppia etichetta-campo su una riga di un {@link GridBagLayout}.
     * @param p pannello contenitore
     * @param row indice di riga
     * @param label testo dell'etichetta
     * @param campo componente di input
     */
    private static void aggiungiRiga(JPanel p, int row, String label, JComponent campo) {
        GridBagConstraints g = gbc();
        g.gridy = row;
        g.gridx = 0;
        g.weightx = 0.0;
        p.add(new JLabel(label), g);
        g.gridx = 1;
        g.weightx = 1.0;
        p.add(campo, g);
    }

    /**
     * Aggiunge un componente che occupa entrambe le colonne di un modulo.
     * @param p pannello contenitore
     * @param row indice di riga
     * @param c componente da inserire
     */
    private static void aggiungiIntero(JPanel p, int row, Component c) {
        GridBagConstraints g = gbc();
        g.gridy = row;
        g.gridx = 0;
        g.gridwidth = 2;
        g.weightx = 1.0;
        p.add(c, g);
    }

    /**
     * Aggiunge una coppia etichetta in grassetto e valore in una griglia informativa.
     * @param p pannello griglia
     * @param label testo descrittivo
     * @param val etichetta con il valore dinamico
     */
    private static void aggiungiCoppia(JPanel p, String label, JLabel val) {
        JLabel l = new JLabel(label);
        l.setFont(l.getFont().deriveFont(Font.BOLD));
        p.add(l);
        p.add(val);
    }

    /**
     * Tronca i millisecondi di un timestamp SQL per migliorare la leggibilità.
     * @param ts stringa timestamp ricevuta dal server
     * @return stringa data/ora formattata
     */
    private static String formattaDataOra(String ts) {
        if (ts == null) {
            return "";
        }
        return ts.length() > 19 ? ts.substring(0, 19) : ts;
    }

    /**
     * Converte in modo sicuro un timestamp SQL in {@link LocalDateTime}.
     * @param ts stringa timestamp da convertire
     * @return istante convertito, oppure {@link LocalDateTime#MIN} se non valido
     */
    private static LocalDateTime parseTimestampSafe(String ts) {
        try {
            return Timestamp.valueOf(ts).toLocalDateTime();
        } catch (IllegalArgumentException e) {
            return LocalDateTime.MIN;
        }
    }

    /**
     * Mostra un messaggio informativo modale.
     * @param msg testo del messaggio
     * @param titolo titolo della finestra
     */
    private void info(String msg, String titolo) {
        JOptionPane.showMessageDialog(this, msg, titolo, JOptionPane.INFORMATION_MESSAGE);
    }

    /**
     * Mostra un messaggio di avviso modale.
     * @param msg testo dell'avviso
     */
    private void avviso(String msg) {
        JOptionPane.showMessageDialog(this, msg, "Attenzione", JOptionPane.WARNING_MESSAGE);
    }

    /**
     * Mostra un messaggio di errore modale.
     * @param msg testo dell'errore
     */
    private void errore(String msg) {
        JOptionPane.showMessageDialog(this, msg, "Errore", JOptionPane.ERROR_MESSAGE);
    }

    /**
     * Chiede conferma Sì/No all'utente tramite finestra modale.
     * @param msg testo della domanda
     * @param titolo titolo della finestra
     * @return <code>true</code> se l'utente seleziona Sì
     */
    private boolean conferma(String msg, String titolo) {
        return JOptionPane.showConfirmDialog(this, msg, titolo, JOptionPane.YES_NO_OPTION)
                == JOptionPane.YES_OPTION;
    }
}