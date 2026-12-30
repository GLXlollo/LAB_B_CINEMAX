=========================================================
      PROGETTO CINEMAX - LABORATORIO INTERDISCIPLINARE B
=========================================================

1. PREREQUISITI
   - JDK 17 o superiore (configurato in pom.xml con release 17)
   - Apache Maven 3.x
   - PostgreSQL (in ascolto sulla porta 5432, salvo diversa configurazione)

2. LIBRERIE ESTERNE
   - Driver JDBC PostgreSQL: org.postgresql:postgresql:42.7.3
     Gestito automaticamente da Maven e incorporato (shaded) in bin/serverCM.jar.
     bin/clientCM.jar non richiede il driver PostgreSQL.

3. COMPILAZIONE E GENERAZIONE DEI FILE JAR (in bin/)
   mvn clean package

   Vengono generati due eseguibili separati:
   - bin/serverCM.jar  (main: cinemax.server.ServerCM, include driver PostgreSQL)
   - bin/clientCM.jar  (main: cinemax.client.ClientGUI, interfaccia grafica Swing)

4. CREAZIONE DEL DATABASE E IMPORTAZIONE DATI (proiezioni.csv)
   Metodo automatico tramite Maven (consigliato):
   mvn -Psetup-db exec:java -Ddb.host=localhost -Ddb.user=postgres -Ddb.password=LA_TUA_PASSWORD

   In alternativa, in due passaggi separati:
   - Solo creazione database dbCM e schema (doc/schema.sql):
     mvn -Pinit-db exec:java -Ddb.host=localhost -Ddb.user=postgres -Ddb.password=LA_TUA_PASSWORD
   - Solo importazione proiezioni.csv:
     mvn -Pimport-csv exec:java -Ddb.host=localhost -Ddb.user=postgres -Ddb.password=LA_TUA_PASSWORD

   Metodo manuale:
   1. Creare il database PostgreSQL chiamato dbCM (encoding UTF8).
   2. Eseguire lo script doc/schema.sql su dbCM (es. tramite pgAdmin o psql).
   3. Importare il file proiezioni.csv presente nella radice del progetto:
      java -cp bin/serverCM.jar cinemax.server.ImportatoreCSV

5. CREDENZIALI STAFF PREDEFINITE (inserite da doc/schema.sql)
   - Proiezionisti: proj1, proj2
   - Bigliettai:    bigliettaio1, bigliettaio2, bigliettaio3, bigliettaio4, bigliettaio5
   - Password iniziale (uguale per gli account di test sopra): password123

6. GENERAZIONE DOCUMENTAZIONE JAVADOC (in doc/javadoc/)
   mvn javadoc:javadoc

7. AVVIO DELL'APPLICAZIONE
   - Avvio Server (richiede host, username, password PostgreSQL e porta TCP):
     java -jar bin/serverCM.jar

   - Avvio Client grafico (GUI Swing - predefinito):
     java -jar bin/clientCM.jar

   - Avvio Client testuale alternativo (CLI):
     java -cp bin/clientCM.jar cinemax.client.ClientCM
