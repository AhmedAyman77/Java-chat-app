# Chat

Real-time chat backend built with Spring WebFlux, MongoDB, Spring Security (JWT) and WebSockets.

## Requirements

- Java 21+
- MongoDB running on `localhost:27017` (or set `MONGODB_URI`)
- An SMTP account for verification emails (optional for local work)

## Configuration

| Variable | Default | Purpose |
|---|---|---|
| `MONGODB_URI` | `mongodb://localhost:27017` | Mongo connection string |
| `MONGODB_DATABASE` | `chat_db` | Database name |
| `JWT_SECRET` | dev placeholder | HMAC secret, at least 32 bytes. Always override outside local development |
| `JWT_EXPIRATION` | `86400` | Token lifetime in seconds |
| `MAIL_HOST`, `MAIL_PORT`, `MAIL_USERNAME`, `MAIL_PASSWORD` | empty | SMTP settings |
| `VERIFICATION_URL` | `http://localhost:8080/users/verify` | Base URL placed in the verification email |
| `CORS_ALLOWED_ORIGINS` | `*` | Comma separated origin patterns |

When SMTP is not configured the verification link is written to the application log, so you can still verify accounts locally.

## Run

```
./mvnw spring-boot:run
./mvnw test
```

## REST API

Every response uses the same envelope: `{"status": "success", "data": ...}` or `{"status": "error", "errors": [{"message": "..."}]}`.
Authenticated routes need `Authorization: Bearer <token>`.

### Users

| Method | Path | Auth | Description |
|---|---|---|---|
| POST | `/users/register` | no | `{username, email, password}`. Sends a verification email |
| GET | `/users/verify?token=` | no | Confirms the email address |
| POST | `/users/resend-verification` | no | `{email}`. Issues a fresh token |
| POST | `/users/login` | no | `{email, password}`. Returns `{token, user}`. Unverified accounts get 403 |
| GET | `/users/me` | yes | Current profile |
| GET | `/users?search=term` | yes | Search verified users by username (max 20) |
| GET | `/users/{userId}` | yes | Own profile includes email, other users get the public view |
| PUT | `/users/{userId}` | yes | `{username?, profilePicture?}`. Only your own profile (`me` is accepted) |

### Chats

| Method | Path | Description |
|---|---|---|
| GET | `/chats` | Your conversations, most recent first |
| GET | `/chats/{userId}?page=0&size=50` | History with a user, oldest first within the page |
| POST | `/chats/messages` | `{receiverId, content}`. REST fallback for sending |
| PUT | `/chats/{userId}/read` | Marks everything that user sent you as read |
| DELETE | `/chats/{userId}` | Deletes the conversation and all of its messages |

## WebSocket

Connect to `ws://localhost:8080/chat/connect?token=<jwt>` (or send the `Authorization` header).
Invalid tokens are rejected with 401 before the upgrade, unverified accounts are closed right after it.
A user is `online` while at least one connection is open and `offline` after the last one closes.

Spring WebFlux has no Socket.IO server, so the endpoints from the brief are exposed as event types over one native WebSocket.

Client to server:

```
{"type": "send",   "receiverId": "<id>", "content": "hello"}
{"type": "typing", "receiverId": "<id>", "typing": true}
{"type": "status", "messageId": "<id>"}
{"type": "status", "userId": "<id>"}
```

Server to client, shaped as `{type, senderId, receiverId, data}`:

| type | Sent to | data |
|---|---|---|
| `receive` | the receiver | the stored message |
| `sent` | the sender (all of their connections) | the stored message |
| `typing` | the receiver | `{typing: true/false}` |
| `status` | the original sender | the message marked read, or `{read: n}` for a bulk update |
| `error` | the connection that caused it | `{message}` |

A bad event produces an `error` event and the connection stays open.
