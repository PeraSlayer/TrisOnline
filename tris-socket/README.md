# Tris in rete (JavaFX) – socket TCP + UDP

Gioco del tris multiplayer client‑server in Java.

| Cosa | Protocollo | Perché |
|---|---|---|
| Registrazione, login, storico partite, ricerca avversario | **TCP** | servono affidabilità e ordine: un messaggio perso = registrazione fallita |
| Partita (mosse e stato di gioco) | **UDP** | messaggi piccoli e frequenti; l'affidabilità è gestita dal protocollo applicativo |

Il **server è l'arbitro**: valida ogni mossa, decide chi vince e salva l'esito. Il client mostra solo lo stato che riceve.

## Requisiti
- JDK 17 o superiore
- Maven 3.8+ (scarica JavaFX da solo)

## Avvio

Server (una sola volta):

```bash
mvn compile exec:java
# porte diverse (TCP UDP):  mvn compile exec:java -Dexec.args="5000 5001"
```

Client (uno per giocatore, in terminali separati):

```bash
mvn clean javafx:run
```

Nella schermata di login il campo **Server** vale `localhost`. Per giocare tra due PC scrivi l'indirizzo IP del PC del server (lo stampa il server all'avvio); se usi porte diverse: `192.168.1.10:5000`.
Il firewall del PC del server deve lasciar passare **TCP 5000** e **UDP 5001**.

Con IntelliJ/Eclipse: aggiungi JavaFX alle librerie e avvia `tris.server.ServerMain` e `tris.client.ClientApp`
(per ClientApp: VM options `--module-path <percorso-javafx>/lib --add-modules javafx.controls`).

## Come si usa
1. **Registrati** (username 3‑16 caratteri: lettere, numeri, `_`; password 4‑64 caratteri, senza `;`). Dopo la registrazione entri direttamente nel menu.
2. Nel **menu** vedi lo storico delle tue partite e premi **Cerca partita**. Appena un altro giocatore cerca una partita, vi trovate in gioco (chi era in coda per primo gioca con la X).
3. In partita clicca una casella quando è il tuo turno. **Abbandona** ti fa perdere; a fine partita **Torna al menu**.

## Architettura

```
 Client JavaFX                                   Server
 ┌──────────────┐   TCP :5000   REGISTER/LOGIN/HISTORY/FIND   ┌──────────────┐
 │ Login        │ ───────────────────────────────────────────▶│ TcpServer    │──┐
 │ Registrazione│                                              │ UserStore    │  │ GameManager
 │ Menu         │                                              └──────────────┘  │ (sessioni,
 │ Partita      │   UDP :5001   HELLO / MOVE / QUIT  ⇄ STATE   ┌──────────────┐  │  coda, partite)
 └──────────────┘ ◀──────────────────────────────────────────▶│ UdpServer    │──┘
                                                               │ Game (regole)│
                                                               └──────────────┘
```

- **login** → il server crea un *token* di sessione; il token autentica le richieste TCP successive e **ogni pacchetto UDP** (UDP non ha connessione, quindi il server riconosce i giocatori dal token).
- **ricerca partita** → il client apre una connessione TCP con `FIND` e aspetta. Quando arriva un avversario il server risponde con `MATCH` (id partita, simbolo, avversario, porta UDP). Se il client chiude la connessione, la ricerca è annullata.
- **partita** → i client si "presentano" via UDP al server con `HELLO`; quando sono arrivati entrambi la partita passa a `PLAYING`.

## Protocollo applicativo

Messaggi di testo UTF‑8, campi separati da `;`. Su TCP un messaggio per riga (`\n`).

### TCP (porta 5000)

| Richiesta | Risposta OK | Errori (`ERR;messaggio`) |
|---|---|---|
| `REGISTER;user;pass` | `OK` | username non valido/già in uso, password non valida |
| `LOGIN;user;pass` | `OK;token;user` | credenziali errate |
| `HISTORY;token` | `OK;data,avversario,simbolo,esito\|data,...` (max 30, dal più recente) | sessione non valida |
| `FIND;token` *(la connessione resta aperta)* | `MATCH;gameId;simbolo;avversario;portaUdp` | sessione non valida, già in coda |

`esito` = `VITTORIA`, `SCONFITTA` o `PAREGGIO`.

### UDP (porta 5001)

Client → server:

| Messaggio | Significato |
|---|---|
| `HELLO;gameId;token` | entro in partita / segno di vita / chiedo lo stato (inviato ogni 500 ms) |
| `MOVE;gameId;token;cella;seq` | mossa; `cella` 0‑8 (riga per riga), `seq` cresce a ogni nuova mossa |
| `QUIT;gameId;token` | abbandono |

Server → client:

| Messaggio | Significato |
|---|---|
| `STATE;gameId;versione;board;turno;status;info` | stato completo. `board` = 9 caratteri (`X`, `O`, `-`); `turno` = `X`/`O`; `status` = `WAITING`, `PLAYING`, `X_WON`, `O_WON`, `DRAW`; `info` = vuoto, `FORFEIT` o `TIMEOUT` |
| `ERR;gameId;messaggio` | mossa rifiutata (non è il tuo turno, casella occupata, …) |

### Affidabilità su UDP
UDP può perdere, duplicare e riordinare i pacchetti. Il protocollo lo gestisce così:

- **Stato completo + versione**: ogni `STATE` contiene tutta la partita e un numero di versione crescente. Il client scarta gli `STATE` con versione non più recente di quella già vista (duplicati / fuori ordine).
- **Ritrasmissione delle mosse**: il client rimanda `MOVE` ogni 500 ms finché non riceve uno stato più nuovo. Il server ignora i duplicati grazie a `seq` (una mossa con `seq` già applicato non cambia nulla).
- **Recupero di STATE persi**: l'`HELLO` periodico fa rispondere il server con lo stato corrente.
- **Timeout**: se un giocatore non manda nulla per 10 s perde per `TIMEOUT` (chiusura improvvisa del client, rete caduta). Una partita finita resta consultabile 60 s.

## Struttura del progetto

```
src/main/java/tris/
  common/   Protocol, GameState, MatchInfo        (messaggi condivisi)
  server/   ServerMain, TcpServer, UdpServer,
            GameManager (sessioni+matchmaking), Game (regole), UserStore (file), Log
  client/   ClientApp, LoginView, RegisterView, MenuView, GameView,
            ServerApi (TCP, incluso FIND), UdpGameClient (UDP), Async, Session, HistoryEntry
src/main/resources/style.css
```

## Dati salvati
Il server crea la cartella `data/` dove viene avviato:
- `users.db` – `username;salt;hash` (hash = SHA‑256 di salt + password, salt casuale per utente)
- `games.db` – `data;giocatoreX;giocatoreO;risultato` (le partite concluse; quelle mai iniziate non vengono registrate)

## Limiti noti (scelte didattiche)
- Il traffico non è cifrato: password e token viaggiano in chiaro (in un progetto reale: TLS per TCP, DTLS o firma dei pacchetti per UDP).
- Un token UDP intercettato permetterebbe di giocare al posto di un altro utente.
- Nessuna rivincita automatica: a fine partita si torna al menu e si cerca una nuova partita.
- Il matchmaking è una coda semplice (primo che arriva, primo accoppiato).

## Provare tutto con un solo PC
Avvia il server e poi due client: registra `alice` e `bob`, premi **Cerca partita** in entrambi.
