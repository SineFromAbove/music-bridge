# Music Bridge

[English](README.md) · [Scarica APK beta](https://github.com/SineFromAbove/music-bridge/releases) · [Privacy](PRIVACY.md)

App Android gratuita e open source che riceve richieste musicali da Android Auto e le inoltra alla sessione attiva di Amazon Music separando titolo e artista.

**È una soluzione sperimentale.** Gemini deve inviare il comando a Music Bridge: può rifiutare l'app prima ancora che il ponte riceva qualcosa. Il progetto non modifica le app supportate da Gemini e non garantisce la registrazione scelta da Amazon.

## Prova verificata

Con telefono Android reale e simulatore ufficiale Android Auto Desktop Head Unit, ha funzionato:

> Chiedi a Music Bridge di riprodurre Poker Face di Lady Gaga.

La stessa formula ha funzionato per *Bad Romance* di Lady Gaga e *Due Vite* di Marco Mengoni. Amazon ha dichiarato il brano corretto in riproduzione. La prova in un'auto reale resta da fare. La formula più breve «Riproduci … su Music Bridge» è stata talvolta rifiutata da Gemini.

La prova vocale usava l'identificazione online dei metadati, **disattivata inizialmente** nella beta pubblica. Va abilitata consapevolmente per interpretare i comandi ricevuti come solo testo. [Dettagli e limiti delle prove](docs/TESTING.md).

## Installazione

Servono Android 11 o successivo, Android Auto, Amazon Music con accesso effettuato e un piano che consenta l'ascolto su richiesta del brano. Le prove sono state fatte con Unlimited Famiglia. Music Bridge non richiede pagamenti, non contiene pubblicità e non sostituisce l'abbonamento Amazon.

1. Scarica l'APK firmato dalle [release](https://github.com/SineFromAbove/music-bridge/releases) e installalo sul telefono. Se richiesto, autorizza l'installazione dalla sorgente del download.
2. Apri Music Bridge e abilita l'accesso alle notifiche dopo aver letto la spiegazione. È l'autorizzazione ampia richiesta da Android per controllare la sessione musicale di un'altra app. Il ponte non legge i messaggi delle notifiche. Se Android blocca l'opzione, consenti prima le **impostazioni con limitazioni** dal menu Informazioni app di Music Bridge.
3. Apri Amazon Music e avvia un brano per creare la sessione; poi puoi metterlo in pausa.
4. Per i comandi vocali ricevuti come testo, abilita **Riconoscimento automatico dei brani**. Il testo viene inviato via HTTPS al catalogo pubblico iTunes di Apple, con regione Italia. Non vengono inviati audio o credenziali Amazon. Leggi la [privacy](PRIVACY.md).
5. Se manca l'app in Android Auto, apri le impostazioni Android Auto sul telefono, tocca ripetutamente la versione per abilitare le impostazioni sviluppatore e attiva **Origini sconosciute**. Ricollega Android Auto e controlla anche la personalizzazione del launcher. La disponibilità può dipendere dalla versione di Android Auto.
6. Apri Music Bridge in Android Auto e usa la frase verificata sopra. Configura ed esegui le prove a macchina ferma.

La schermata sul telefono guida la configurazione un passaggio alla volta e rileva automaticamente il collegamento ad Amazon. Nelle impostazioni rimane un solo interruttore per il riconoscimento; guida e rapporti sono in schermate secondarie. Nessun brano di prova salvato viene usato in auto. «Riproduci» senza una ricerca preparata viene rifiutato; per riprendere una coda esistente usa Amazon Music.

## Se non funziona

- Gemini chiede Spotify o YouTube Music: prova «Chiedi a Music Bridge di riprodurre [titolo] di [artista]». Se continua a rifiutare, il ponte non può intervenire su un comando che non riceve.
- Nessuna sessione Amazon: verifica il permesso e avvia un brano in Amazon Music. Controlla le restrizioni della batteria se Android chiude le app.
- Titolo/artista mancanti: abilita il riconoscimento automatico e specifica sia il titolo sia l’artista. In caso di corrispondenze ambigue il ponte si ferma. Il catalogo italiano potrebbe non includere la registrazione.
- Brano o versione errati: Amazon sceglie la registrazione finale dalla ricerca strutturata; non viene riprodotto un ID di catalogo verificato.
- Il rapporto diagnostico resta sul telefono e viene condiviso solo su tua richiesta. Contiene ricerche e orari: rimuovi le informazioni personali prima di pubblicarlo in una issue.

La preview 0.5.0-beta.3 include comandi locali e risorse di interfaccia in 27 lingue europee, con selezione automatica. Le regole lavorano solo sulle frasi che Gemini consegna al ponte: non possono intercettare un rifiuto né riproporre un comando a Gemini. Le coppie titolo/artista esplicitamente tra virgolette sono separabili sul telefono; per le altre richieste incomplete resta il riconoscimento opzionale tramite catalogo. Le prove vocali reali restano limitate all’italiano nel simulatore. [Lingue, esempi e limiti](docs/LANGUAGES.md). I log diagnostici dettagliati restano in italiano. Per compilazione, architettura e contributi consulta il [README inglese](README.md).

Licenza [MIT](LICENSE), progetto indipendente da Google, Amazon e Apple. Donazioni del tutto facoltative tramite [PayPal](https://paypal.me/morealuca): app e sorgenti restano gratuiti.
