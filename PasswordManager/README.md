# PasswordManager (Java Swing)

Applicazione desktop Java per la gestione di credenziali (username, sito, password) con interfaccia grafica Swing e archivio locale cifrato.

## Obiettivo del progetto

Il progetto permette di:
- accedere alle sezioni operative tramite password nella schermata iniziale
- inserire nuove credenziali
- cercare tutte le credenziali associate a uno username
- eliminare una credenziale specifica tramite coppia username + sito

I dati vengono salvati nel file locale `passwords.enc`, cifrato con AES-GCM. Il file non va versionato.

## Tecnologie

- Java (JDK 21 consigliato)
- Swing/AWT per la GUI
- Crittografia standard Java (AES-GCM e PBKDF2-HMAC-SHA-256)
- File I/O

## Struttura del progetto

- `Main.java`: entry point dell'applicazione (avvia la GUI principale su EDT)
- `MainManagerGUI.java`: schermata menu iniziale con controllo password e opzione "Ricordami"
- `PasswordManagerGUI.java`: schermata di inserimento nuove credenziali
- `OttieniDatiGUI.java`: schermata di ricerca/eliminazione credenziali
- `PasswordService.java`: cifratura, caricamento, ricerca e salvataggio
- `PasswordEntry.java`: modello dati (username, website, password)
- `passwords.enc`: archivio cifrato locale, escluso da Git
- `Appunti.txt`: note funzionali di progetto

## Accesso all'applicazione

All'avvio viene mostrata la schermata principale con:
- campo passphrase master (`JPasswordField`)
- pulsante `Sezione Aggiunta`
- pulsante `Ottieni Dati`

Comportamento:
- Al primo avvio, inserisci una nuova passphrase di almeno 12 caratteri per creare l'archivio.
- Negli avvii successivi, la passphrase sblocca l'archivio; una passphrase errata o un archivio alterato non vengono sovrascritti.
- La passphrase non viene salvata nelle preferenze o nel codice.

## Regole funzionali (da specifica/Appunti)

### Inserimento credenziali
- Un inserimento viene bloccato se tutti i campi sono uguali a una credenziale gia presente.
- E permesso riutilizzare parzialmente i dati (ad esempio stesso username con sito diverso, oppure stessa password su siti diversi).
- Non e accettabile inserire una coppia `username + sito` gia esistente (anche con password diversa): in questo caso l'app suggerisce di eliminare il record precedente e reinserire.

### Eliminazione credenziali
- Per eliminare e necessario compilare tutti i campi richiesti nella schermata `OttieniDati` (username e sito).
- L'eliminazione rimuove il record sia dalla lista in memoria sia da `passwords.txt`.

### Ricerca credenziali
- La ricerca per username mostra tutti i record associati a quello username (piu siti/password possibili).

## Protezione dei dati

L'archivio usa AES-GCM con chiave derivata dalla passphrase tramite PBKDF2-HMAC-SHA-256. Le nuove versioni migrano automaticamente un eventuale `passwords.txt` locale nel vault cifrato e lo rimuovono dopo la migrazione riuscita. Il vecchio file non e incluso nel repository.

La passphrase non e recuperabile: conserva una copia sicura e usa una passphrase robusta. L'archivio cifrato resta un file locale; proteggi anche il dispositivo e i backup.

## Come avviare il progetto

Dal terminale nella cartella del progetto:

```bash
javac *.java
java Main
```

Su Windows PowerShell i comandi sono gli stessi.

Il progetto e didattico e non e stato sottoposto a un audit indipendente; non usarlo come sostituto di un password manager verificato per credenziali critiche.
