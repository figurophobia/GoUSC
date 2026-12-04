# Base de datos

GoUSC usa PostgreSQL 17. Al arrancar, JPA prepara el esquema y el proyecto carga
las cuentas de prueba. Los datos se conservan en un volumen de Docker.

| Tabla | Qué guarda |
|---|---|
| `users` | Las cuentas, el hash de la contraseña, el Elo y las victorias y derrotas. El campo `admin` indica si la cuenta tiene permisos adicionales. |
| `games` | Los jugadores, el turno, el tablero, las capturas, el historial y el resultado. |
| `friendships` | Quién envió una solicitud, quién la recibió y si está pendiente, aceptada o rechazada. |
| `messages` | El remitente, el texto y su destino, que puede ser otro usuario o una partida. |
| `refresh_tokens` | El resumen del token de renovación, el ID del usuario y la fecha de caducidad. |

Una partida empieza con un jugador de negras. El segundo usuario ocupa el
puesto de blancas cuando se une. La fila guarda el tablero como texto JSON,
con una entrada por posición ocupada. Por ejemplo, `{"3,3":"B"}` representa
una piedra negra en D4. También se guarda la posición anterior para comprobar
el ko y el historial de jugadas para consultarlo después.

Las relaciones y columnas se pueden consultar en las [entidades Java](../src/main/java/com/usc/boardgames/gousc/model/entity).

Si vinculas Google a tu cuenta, `users.google_subject` guarda el identificador
de Google. Las salas que nacen al buscar rival se marcan en `games.matchmaking`.
