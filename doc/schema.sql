DROP VIEW IF EXISTS v_proiezioni_posti;
DROP TABLE IF EXISTS prenotazioni CASCADE;
DROP TABLE IF EXISTS proiezioni CASCADE;
DROP TABLE IF EXISTS film CASCADE;
DROP TABLE IF EXISTS utenti CASCADE;

-- ============================================================
-- 1. TABELLE E VINCOLI
-- ============================================================
CREATE TABLE film (
    id_film SERIAL PRIMARY KEY,
    titolo VARCHAR(255) NOT NULL UNIQUE,
    genere VARCHAR(100) NOT NULL,
    regista VARCHAR(150) NOT NULL,
    anno INT NOT NULL CHECK (anno > 1880),
    durata_minuti INT NOT NULL,
    eta_minima INT NOT NULL DEFAULT 0,
    CONSTRAINT chk_film_durata CHECK (durata_minuti > 0 AND durata_minuti <= 1440),
    CONSTRAINT chk_film_eta CHECK (eta_minima >= 0 AND eta_minima <= 21)
);

CREATE TABLE proiezioni (
    id_proiezione SERIAL PRIMARY KEY,
    id_film INT NOT NULL REFERENCES film(id_film) ON DELETE RESTRICT,
    data_ora_proiezione TIMESTAMP NOT NULL UNIQUE,
    prezzo_biglietto NUMERIC(6, 2) NOT NULL,
    posti_disponibili INT NOT NULL DEFAULT 200 CHECK (posti_disponibili >= 0 AND posti_disponibili <= 200),
    CONSTRAINT chk_proiezioni_prezzo CHECK (prezzo_biglietto >= 0 AND prezzo_biglietto <= 9999.99)
);

CREATE TABLE utenti (
    username VARCHAR(50) PRIMARY KEY,
    nome VARCHAR(100) NOT NULL,
    cognome VARCHAR(100) NOT NULL,
    password_cifrata VARCHAR(255) NOT NULL,
    data_nascita DATE,
    luogo_domicilio VARCHAR(150) NOT NULL,
    ruolo VARCHAR(20) NOT NULL CHECK (ruolo IN ('CLIENTE', 'PROIEZIONISTA', 'BIGLIETTAIO'))
);

CREATE TABLE prenotazioni (
    codice_univoco VARCHAR(8) PRIMARY KEY,
    username_cliente VARCHAR(50) NOT NULL,
    id_proiezione INT NOT NULL REFERENCES proiezioni(id_proiezione) ON DELETE RESTRICT,
    numero_biglietti INT NOT NULL,
    costo_unitario NUMERIC(6, 2) NOT NULL,
    costo_totale NUMERIC(8, 2) NOT NULL,
    CONSTRAINT fk_prenotazioni_cliente FOREIGN KEY (username_cliente) REFERENCES utenti(username) ON DELETE RESTRICT,
    CONSTRAINT chk_pren_biglietti CHECK (numero_biglietti > 0 AND numero_biglietti <= 200),
    CONSTRAINT chk_costo_unitario_non_neg CHECK (costo_unitario >= 0),
    CONSTRAINT chk_costo_totale_coerente CHECK (costo_totale >= 0 AND costo_totale = numero_biglietti * costo_unitario)
);

-- ============================================================
-- 2. INDICI
-- ============================================================
CREATE INDEX idx_film_titolo_lower ON film (LOWER(titolo));
CREATE INDEX idx_proiezioni_film ON proiezioni (id_film);
CREATE INDEX idx_prenotazioni_proiezione ON prenotazioni (id_proiezione);
CREATE INDEX idx_prenotazioni_cliente ON prenotazioni (username_cliente);

-- ============================================================
-- 3. TRIGGER DI INTEGRITÀ
-- ============================================================

-- Impedisce sovrapposizioni orarie in sala
CREATE OR REPLACE FUNCTION check_sovrapposizione_proiezione()
RETURNS TRIGGER AS $$
DECLARE
    v_durata INT;
    v_fine TIMESTAMP;
BEGIN
    SELECT durata_minuti INTO v_durata
    FROM film
    WHERE id_film = NEW.id_film;

    IF v_durata IS NULL THEN
        RETURN NEW;
    END IF;

    v_fine := NEW.data_ora_proiezione + make_interval(mins => v_durata);

    IF EXISTS (
        SELECT 1
        FROM proiezioni p
        JOIN film f ON f.id_film = p.id_film
        WHERE p.id_proiezione <> COALESCE(NEW.id_proiezione, -1)
          AND p.data_ora_proiezione < v_fine
          AND (p.data_ora_proiezione + make_interval(mins => f.durata_minuti)) > NEW.data_ora_proiezione
    ) THEN
        RAISE EXCEPTION 'Sovrapposizione oraria con un''altra proiezione (% - %)',
            NEW.data_ora_proiezione, v_fine;
    END IF;

    RETURN NEW;
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER trg_no_sovrapposizione
BEFORE INSERT OR UPDATE OF id_film, data_ora_proiezione
ON proiezioni
FOR EACH ROW
EXECUTE FUNCTION check_sovrapposizione_proiezione();

-- Blocca modifiche a film, data/ora o prezzo se esistono già prenotazioni
CREATE OR REPLACE FUNCTION check_modifica_proiezione_con_prenotazioni()
RETURNS TRIGGER AS $$
BEGIN
    IF (NEW.id_film IS DISTINCT FROM OLD.id_film
        OR NEW.data_ora_proiezione IS DISTINCT FROM OLD.data_ora_proiezione
        OR NEW.prezzo_biglietto IS DISTINCT FROM OLD.prezzo_biglietto)
       AND EXISTS (
           SELECT 1 FROM prenotazioni WHERE id_proiezione = OLD.id_proiezione
       ) THEN
        RAISE EXCEPTION 'Impossibile modificare film, data/ora o prezzo: esistono prenotazioni per questa proiezione';
    END IF;

    RETURN NEW;
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER trg_blocco_modifica_proiezione
BEFORE UPDATE OF id_film, data_ora_proiezione, prezzo_biglietto
ON proiezioni
FOR EACH ROW
EXECUTE FUNCTION check_modifica_proiezione_con_prenotazioni();

-- Consente le prenotazioni solo agli utenti con ruolo CLIENTE
CREATE OR REPLACE FUNCTION check_ruolo_cliente()
RETURNS TRIGGER AS $$
DECLARE
    v_ruolo VARCHAR(20);
BEGIN
    SELECT ruolo INTO v_ruolo
    FROM utenti
    WHERE username = NEW.username_cliente;

    IF v_ruolo IS NOT NULL AND v_ruolo <> 'CLIENTE' THEN
        RAISE EXCEPTION 'Solo un utente con ruolo CLIENTE può prenotare (trovato: %)', v_ruolo;
    END IF;

    RETURN NEW;
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER trg_check_ruolo_cliente
BEFORE INSERT OR UPDATE OF username_cliente
ON prenotazioni
FOR EACH ROW
EXECUTE FUNCTION check_ruolo_cliente();

-- ============================================================
-- 4. VISTA DI CONTROLLO DISPONIBILITÀ POSTI
-- ============================================================
CREATE OR REPLACE VIEW v_proiezioni_posti AS
SELECT
    pr.id_proiezione,
    f.titolo,
    pr.data_ora_proiezione,
    pr.prezzo_biglietto,
    pr.posti_disponibili,
    200 - COALESCE(SUM(pn.numero_biglietti), 0) AS posti_liberi_calcolati
FROM proiezioni pr
JOIN film f ON f.id_film = pr.id_film
LEFT JOIN prenotazioni pn ON pn.id_proiezione = pr.id_proiezione
GROUP BY pr.id_proiezione, f.titolo, pr.data_ora_proiezione, pr.prezzo_biglietto, pr.posti_disponibili;

-- ============================================================
-- 5. UTENTI PREDEFINITI (STAFF)
-- ============================================================
INSERT INTO utenti (username, nome, cognome, password_cifrata, data_nascita, luogo_domicilio, ruolo) VALUES
('proj1', 'Mario', 'Rossi', 'ef92b778bafe771e89245b89ecbc08a44a4e166c06659911881f383d4473e94f', '1985-04-12', 'Varese', 'PROIEZIONISTA'),
('proj2', 'Luigi', 'Verdi', 'ef92b778bafe771e89245b89ecbc08a44a4e166c06659911881f383d4473e94f', '1990-09-23', 'Como', 'PROIEZIONISTA'),
('bigliettaio1', 'Anna', 'Bianchi', 'ef92b778bafe771e89245b89ecbc08a44a4e166c06659911881f383d4473e94f', '1995-01-15', 'Varese', 'BIGLIETTAIO'),
('bigliettaio2', 'Marco', 'Neri', 'ef92b778bafe771e89245b89ecbc08a44a4e166c06659911881f383d4473e94f', '1992-07-08', 'Gallarate', 'BIGLIETTAIO'),
('bigliettaio3', 'Sara', 'Gialli', 'ef92b778bafe771e89245b89ecbc08a44a4e166c06659911881f383d4473e94f', NULL, 'Busto Arsizio', 'BIGLIETTAIO'),
('bigliettaio4', 'Luca', 'Blu', 'ef92b778bafe771e89245b89ecbc08a44a4e166c06659911881f383d4473e94f', '1998-11-30', 'Saronno', 'BIGLIETTAIO'),
('bigliettaio5', 'Elena', 'Viola', 'ef92b778bafe771e89245b89ecbc08a44a4e166c06659911881f383d4473e94f', '1993-03-19', 'Como', 'BIGLIETTAIO');