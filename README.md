# ChatApp

A real-time chat web app with accounts, chat rooms and encrypted message storage, built with Java and Spring Boot.

## Features

- **Accounts:** register, log in and log out. Passwords are stored only as BCrypt hashes.
- **Real-time chat:** messages reach everyone in the room right away over a WebSocket.
- **Chat rooms:** each room has its own messages, online list and history.
- **Encrypted storage:** messages are encrypted with AES-256-GCM before they are saved in the database.
- **PDF export:** preview and download a room's history, for all messages or a time range.
- **Abuse protection:** limits on login attempts, new accounts, new rooms and message speed.

## Technologies

| Area | Used |
|---|---|
| Language | Java 25 |
| Framework | Spring Boot 4.2 (Web MVC, WebSocket, Security, Data JPA) |
| Database | MySQL in production, H2 for local runs and tests |
| Database changes | Flyway SQL migrations |
| Encryption | BouncyCastle |
| PDF | Apache PDFBox |
| Tests | JUnit, AssertJ, MockMvc |
| Build | Gradle, Docker |
| Front end | HTML, CSS and JavaScript, no framework |

## Run it on your computer

You need JDK 25 or newer. You don't need to install Gradle or a database.

```
git clone https://github.com/LovePeace2023/ChatApp.git
cd ChatApp
```

Windows:

```
.\gradlew bootRun --args="--spring.profiles.active=local"
```

Mac or Linux:

```
./gradlew bootRun --args="--spring.profiles.active=local"
```

Then open http://localhost:8080/chat-app/ and create an account. To chat with yourself, log in as a second user in a private window.

The `local` profile saves its data in a `data` folder. To start again with an empty database, stop the app and delete that folder.

## Run the tests

```
.\gradlew test
```

The tests start the real app with an in-memory database. They cover login, rooms, the WebSocket chat, encryption, PDF export and the limits.

## Run it with Docker and MySQL

This starts the app and a MySQL database together. You only need Docker, not Java.

1. Copy `.env.example` to `.env` and fill in your own random values.
2. Run:

```
docker compose up --build
```

3. Open http://localhost:8080/chat-app/

Stop it with Ctrl+C. The data is kept. To delete the containers **and all data**, run `docker compose down -v`.

## Run it with your own MySQL

Create an empty database, set these environment variables, and start the app without the `local` profile:

| Variable | Value |
|---|---|
| `CHAT_DB_URL` | For example `jdbc:mysql://localhost:3306/chatapp` |
| `CHAT_DB_USERNAME` | Database user |
| `CHAT_DB_PASSWORD` | Database password |
| `CHAT_CRYPTO_PASSWORD` | Random secret, at least 32 characters |
| `CHAT_CRYPTO_SALT` | Random value, at least 16 characters |

The app creates its own tables. If a setting is missing, it stops and lists what you need to set.

Keep the two `CHAT_CRYPTO_` values safe. Without them, saved messages can't be decrypted.

## How a message travels

1. The user logs in, and the server remembers them in a session.
2. The browser opens a WebSocket for one room. The server takes the sender's name from the login, never from the browser.
3. The server encrypts each message and saves only the encrypted text.
4. The server sends the message to everyone in that room.

The server holds the encryption key, so this protects messages if the database leaks. It is not end-to-end encryption.

## Database

```
users (id, username, password_hash)
rooms (id, name)
messages (id, room_id -> rooms, sender_id -> users, encrypted_text, sent_at)
```

The tables are created in [`V1__create_tables.sql`](src/main/resources/db/migration/V1__create_tables.sql).

## Where to look in the code

All paths are inside `src/main/java/com/cs7530/ChatApp`.

| Folder | What's inside |
|---|---|
| `config` | Security rules, WebSocket setup, startup check |
| `web` | Controllers and the WebSocket handler |
| `service` | Accounts, rooms, history, encryption, PDF |
| `repository` | Database queries |
| `model` | Database entities and data classes |
| `crypto` | Encryption key and settings |
| `limit` | Rate limits |

## Current limits

- Every room is open to every logged-in user.
- There is no "forgot password" feature yet.
- Online users and rate limits are kept in memory, so the app runs on one server only.
