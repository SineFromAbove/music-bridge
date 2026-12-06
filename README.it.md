# Music Bridge

Nella 1.0.0-rc.1 Amazon riceve la richiesta originale quando Deezer non trova una corrispondenza convincente o quando chiedi una versione live o Amazon Original. Se MusicLink raggiunge un limite, la ricerca prosegue su Amazon con tempi e risultati variabili. Nelle impostazioni trovi il conteggio mensile locale (UTC) della chiave, la dashboard con il limite effettivo e il collegamento ai piani. Music Bridge è indipendente da MusicLink.

Dalla versione 0.7.0-beta.1 puoi attivare MusicLink da **Impostazioni → Collega MusicLink**. Crea una chiave personale nella [dashboard MusicLink](https://musiclink.one/dashboard) e salvala sul telefono. Deezer identifica la registrazione e MusicLink cerca il brano su Amazon Music. Se manca il link, Amazon Music cerca automaticamente il titolo e l'artista identificati. A telefono bloccato, Music Bridge invia titolo e artista ad Amazon Music appena Deezer identifica il brano. Questa ricerca non consuma la quota MusicLink. Rimuovendo la chiave ripristini la ricerca standard. Il manutentore prova regolarmente le release in auto. La RC firmata è preparata per la prossima prova a telefono bloccato.

[English](README.md) · [Scarica APK beta](https://github.com/SineFromAbove/music-bridge/releases) · [Privacy](PRIVACY.md)

App Android gratuita e open source che riceve le richieste da Android Auto, identifica il brano quando possibile e si collega ad Amazon Music per riprodurlo.

**È una soluzione sperimentale.** Gemini deve inviare il comando a Music Bridge: può rifiutare l'app prima ancora che il ponte riceva qualcosa. Il progetto non modifica le app supportate da Gemini e non garantisce la registrazione scelta da Amazon.

## Prova verificata

Con il telefono reale collegato al simulatore ufficiale Android Auto, sulla 0.6 è riuscito il primo comando vocale a lettore inattivo:

> Riproduci Che guaio l’amore di Seltsam su Music Bridge.

Nel test l’artista è stato pronunciato «Seltz Men». Gemini ha inviato al ponte «che guaio l'amore salesman». Amazon ha dichiarato in riproduzione il brano corretto di Seltsam. Anche *Bad Romance* di Lady Gaga è partito al primo comando dopo aver arrestato Amazon Music. La formula «Chiedi a Music Bridge di riprodurre…» aveva funzionato in prove precedenti ma, in questa sessione, Gemini non ha inoltrato quella richiesta. Il primo test in auto della beta precedente aveva evidenziato gli errori sul nome dell’artista e la necessità di avviare manualmente la riproduzione. Le prove del manutentore proseguono in auto a ogni release.

La prova vocale usava il riconoscimento online, **disattivato inizialmente**. La versione 0.6 prova a correggere anche una trascrizione imperfetta. Se il catalogo è disattivato o indisponibile, inoltra ad Amazon la ricerca corrente. [Dettagli delle prove](docs/TESTING.md).

## Installazione

Servono Android 11 o successivo, Android Auto, Amazon Music con accesso effettuato e un piano che consenta l'ascolto su richiesta del brano. Le prove sono state fatte con Unlimited Famiglia. Music Bridge non richiede pagamenti, non contiene pubblicità e non sostituisce l'abbonamento Amazon.

1. Scarica l'APK firmato dalle [release](https://github.com/SineFromAbove/music-bridge/releases) e installalo sul telefono. Se richiesto, autorizza l'installazione dalla sorgente del download.
2. Apri Music Bridge e abilita l'accesso alle notifiche dopo aver letto la spiegazione. È l'autorizzazione ampia richiesta da Android per controllare la sessione musicale di un'altra app. Il ponte non legge i messaggi delle notifiche. Se Android blocca l'opzione, consenti prima le **impostazioni con limitazioni** dal menu Informazioni app di Music Bridge.
3. Per correggere anche i nomi trascritti male, puoi abilitare **Riconoscimento automatico dei brani**. Il testo, il titolo o l’artista vengono cercati nel catalogo pubblico iTunes di Apple (Italia). Dopo un aggiornamento puoi scegliere se estendere il consenso alle richieste che contengono già entrambi i campi. [Privacy](PRIVACY.md).
4. Se manca l'app in Android Auto, apri le impostazioni Android Auto sul telefono, tocca ripetutamente la versione per abilitare le impostazioni sviluppatore e attiva **Origini sconosciute**. Ricollega Android Auto e controlla anche la personalizzazione del launcher.
5. In Android Auto chiedi direttamente il brano a Gemini con la frase riportata sopra. Al primo comando, Music Bridge prova a collegarsi ad Amazon Music anche se il lettore è inattivo.

La schermata sul telefono guida la configurazione un passaggio alla volta e rileva automaticamente il collegamento ad Amazon. Nelle impostazioni rimane un solo interruttore per il riconoscimento; guida e rapporti sono in schermate secondarie. Nessun brano di prova salvato viene usato in auto. «Riproduci» senza una ricerca preparata viene rifiutato; per riprendere una coda esistente usa Amazon Music.

## Se non funziona

- Se Gemini chiede Spotify o YouTube Music, riprova nominando esplicitamente «su Music Bridge». Se Gemini rifiuta ancora il comando, la ricerca non arriva al ponte.
- Se Amazon non risponde al primo comando, controlla a macchina ferma l’accesso all’account e il permesso per la musica. Il rapporto indica se la richiesta è arrivata, come è stato interpretato l’artista e se Amazon ha dichiarato un brano in riproduzione.
- Per un nome trascritto male, il riconoscimento facoltativo può cercare il solo titolo e confrontare gli artisti trovati. Amazon può ancora scegliere una versione diversa.
- Brano o versione errati: Amazon sceglie la registrazione finale dalla ricerca strutturata; non viene riprodotto un ID di catalogo verificato.
- Il rapporto diagnostico resta sul telefono e viene condiviso solo su tua richiesta. Contiene ricerche e orari: rimuovi le informazioni personali prima di pubblicarlo in una issue.

L’interfaccia e le regole locali coprono 27 lingue europee. Agiscono sul testo che Gemini consegna al ponte. Il rapporto diagnostico è in italiano. [Lingue, esempi e limiti](docs/LANGUAGES.md) · [Compilazione e contributi](README.md).

Licenza [MIT](LICENSE), progetto indipendente da Google, Amazon e Apple. Donazioni del tutto facoltative tramite [PayPal](https://paypal.me/morealuca): app e sorgenti restano gratuiti.
