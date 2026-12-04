# GoUSC

GoUSC es un juego de Go en línea para dos personas. Puedes crear una partida de
9×9, 13×13 o 19×19, jugar una partida casual o competir por puntos Elo. También
hay un tutorial para aprender las reglas, una lista de amigos y chat.

## Jugar con Docker

Con Docker y Compose instalados, ejecuta desde la carpeta del proyecto:

```sh
docker compose -f compose.prod.yaml up -d --build
```

Esto arranca el juego y la base de datos. Abre <http://localhost:8080> y crea una
cuenta. Para probar con dos jugadores, abre dos perfiles de navegador y entra
como `ana` con `ana123` y `joel` con `joel123`.

Para cambiar el puerto antes de arrancar, copia [.env.example](.env.example) a
`.env` y edita `GOUSC_PORT`. Para parar el juego y conservar las partidas, usa
`docker compose -f compose.prod.yaml down`.

## Ejecutar desde el código

Con JDK 26, Docker y Compose instalados:

```sh
docker compose up -d --wait
AUTH_COOKIE_SECURE=false ./mvnw spring-boot:run
```

Aquí Docker arranca PostgreSQL y Maven ejecuta la aplicación en tu equipo.
El juego abre en <http://localhost:8080>. Para ejecutar las pruebas, deja la base
de datos en marcha y usa `./mvnw test`.

## Tecnologías

- **Java 26 y Spring Boot 4** para el servidor y la API REST.
- **Spring Security** para el inicio de sesión y los permisos.
- **PostgreSQL 17 y Spring Data JPA** para guardar y consultar datos.
- **HTML, CSS y JavaScript** para la interfaz del navegador.
- **Maven y Docker Compose** para compilar y arrancar el proyecto.

## Más información

- [Base de datos](docs/database.md) · Qué se guarda y cómo se relacionan las tablas.
- [Endpoints de la API](docs/api.md) · Cómo iniciar sesión, crear una partida, jugar y enviar mensajes.

## Inicio de sesión con Google

Para activar el botón, crea un cliente OAuth de tipo aplicación web en Google,
añade el origen desde el que abres el juego (por ejemplo `http://localhost:8080`)
y configura `AUTH_GOOGLE_CLIENT_ID` en el entorno. Con Docker, ponlo en `.env`.
Si el valor está vacío, el juego ofrece el acceso por usuario y contraseña.
