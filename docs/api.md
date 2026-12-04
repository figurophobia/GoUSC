# Endpoints de la API

Los endpoints son las direcciones que usa el navegador para hablar con el
servidor. En local, su dirección base es `http://localhost:8080`.

## Entrar y renovar la sesión

| Método y ruta | Para qué sirve |
|---|---|
| `POST /auth/register` | Crea una cuenta con `username`, `password` y, si quieres, `email`. |
| `POST /auth/login` | Comprueba `username` y `password`. Devuelve el JWT en la cabecera `Authorization` y un token de renovación en una cookie. |
| `POST /auth/refresh` | Usa la cookie para renovar el JWT y la propia cookie. |
| `POST /auth/logout` | Cierra la sesión y revoca los tokens de renovación del usuario. |
| `GET /auth/google` · `POST /auth/google` | Configura el botón e inicia sesión con la credencial de Google. En el primer acceso se elige un nombre público. |
| `POST /auth/google/link` | Vincula Google a la cuenta con la que ya has iniciado sesión. |

Para llamar a una ruta protegida, envía el JWT en
`Authorization: Bearer <token>`. Envía los cuerpos JSON con
`Content-Type: application/json`.

## Partidas

| Método y ruta | Para qué sirve |
|---|---|
| `POST /games` | Crea una partida. Ejemplo de cuerpo: `{"boardSize":"NINE","mode":"CASUAL"}`. También hay `THIRTEEN`, `NINETEEN` y modo `RANKED`. |
| `GET /games` · `GET /games/{id}` | Lista partidas o consulta una en concreto. El listado permite filtrar por `status` y `mode`. |
| `POST /games/{id}/players` | Une al usuario autenticado a la partida. |
| `POST /games/{id}/moves` | Coloca una piedra con `{"x":3,"y":3}` o pasa con `{"pass":true}`. Las coordenadas empiezan en cero. |
| `DELETE /games/{id}/players/{userId}` | Abandona la partida. Envía tu propio ID de usuario. |

## Usuarios, amistades y chat

| Método y ruta | Para qué sirve |
|---|---|
| `GET /users?sort=-elo` | Consulta la clasificación por Elo. |
| `GET /users/{id}` · `PATCH /users/{id}` | Consulta o edita un perfil. `GET /users/{id}/games` devuelve su historial. |
| `GET /users/{id}/friends` | Consulta la lista de amigos. |
| `GET /friendships` · `GET /friendships/{id}` | Consulta las solicitudes propias o una solicitud concreta. |
| `POST /friendships` · `PATCH /friendships/{id}` | Envía una solicitud con `addresseeId` o cambia su estado a `ACCEPTED` o `REJECTED`. |
| `GET /messages?with={userId}` · `POST /messages` | Lee una conversación privada o envía un mensaje con `recipientId` y `content`. |
| `GET /messages/{id}` | Consulta un mensaje concreto si tienes permiso para leerlo. |
| `GET /games/{id}/messages` · `POST /games/{id}/messages` | Lee el chat de una partida o envía un mensaje con `content`. |

Los `PATCH` usan `application/json-patch+json`. Por ejemplo, para aceptar una
solicitud se envía `[{"op":"replace","path":"/status","value":"ACCEPTED"}]`.
Los listados de mensajes admiten `before` para pedir mensajes anteriores y
`limit` para fijar cuántos devuelve la API.

Las rutas se definen en los [controladores](../src/main/java/com/usc/boardgames/gousc/controller).

## Buscar rival y recibir cambios

`POST /games/matchmaking` busca un rival con hasta 200 puntos de diferencia de Elo para una partida
competitiva de 9×9. Devuelve una sala en espera o la partida activa. Puedes
cancelar una sala en espera con el mismo endpoint de abandono.

`GET /games/{id}/events` abre un flujo SSE autenticado. Cada aviso indica que
el cliente debe volver a leer la partida y su chat por REST. Los avisos se
envían después de que se confirmen los cambios en la base de datos.
