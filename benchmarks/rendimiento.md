# Mejoras de rendimiento del lobby y la web

Se comparó la versión anterior (5e61709) con la versión con las mejoras: lobby
resumido y paginado con tope de 100, gzip y JSON compacto, estáticos con
`no-cache` y revalidación (304), y seis índices en la base de datos.

## Prueba

- Intel Core i7-13700H (20 hilos), OpenJDK 26.0.1, heap de 256 a 512 MiB y
  PostgreSQL 17.11 en Docker. Las dos versiones corrieron a la vez contra la misma
  base de datos desechable.
- Datos sembrados con semilla fija: 204 usuarios, 3.000 partidas (943 de 19×19
  terminadas, con tablero e historial completos), 50.000 mensajes (35.000 de partida
  y 15.000 privados) y 500 amistades.
- Lobby: 50 clientes HTTP locales con conexiones persistentes y JWT reales, cada uno
  pidiendo `/games?size=100` cada 2,5 s (como el frontend) durante 30 s. Carga máxima:
  16 clientes sin pausa durante 15 s. Todos aceptan gzip, como un navegador.
- Web: Chromium headless con perfil vacío (frío), recarga y nueva visita en la misma
  sesión. Lo externo (Google Fonts e Identity) se bloqueó para medir solo la app.
- Índices: las mismas consultas con y sin los índices, con `EXPLAIN ANALYZE` y por
  la API de la versión nueva.
- Una ronda de calentamiento por variante y cuatro rondas medidas, alternando el orden.
- Se mide el backend y PostgreSQL por HTTP local, sin la latencia de Internet. El
  cliente de carga corría en la misma máquina, que además tenía otros procesos activos.

## Resultados

Tamaño de una respuesta del lobby (100 partidas), en bytes.

| Variante | Sin gzip | Con gzip |
|---|---:|---:|
| Anterior | 371.510 | 371.510 |
| Nueva | 60.489 | 5.244 |

Con el refresco cada 2,5 s, cada usuario en el lobby recibía 148,6 KB/s (1,19 Mbit/s)
y ahora recibe 2,1 KB/s. Transferir una respuesta costaría en teoría 148,6 ms frente
a 2,1 ms con 20 Mbit/s, y 594,4 ms frente a 8,4 ms con 5 Mbit/s.

Latencias del lobby en milisegundos, en local.

| Prueba | Muestras por variante | Anterior p50 | Anterior p95 | Nueva p50 | Nueva p95 |
|---|---:|---:|---:|---:|---:|
| 50 usuarios cada 2,5 s | 2.400 | 9,640 | 15,150 | 11,744 | 16,341 |
| 16 clientes sin pausa | 46.422 / 46.466 | 20,175 | 27,402 | 20,155 | 28,444 |

En carga máxima las dos atendieron unas 774 peticiones por segundo, sin errores.

Carga de la web (`/`, `style.css` y `app.js`), 20 muestras por variante.

| Visita | Anterior bytes | Nueva bytes | Anterior p50 | Nueva p50 |
|---|---:|---:|---:|---:|
| En frío | 244.027 | 62.126 | 28,5 ms | 95,9 ms |
| Recarga | 244.027 | 1.200 | 17,1 ms | 14,3 ms |
| Nueva visita | 244.027 | 1.200 | 12,3 ms | 10,9 ms |

El tiempo en frío fue bimodal en las dos versiones: unos 20 a 30 ms o unos 95 a 110 ms,
por causas ajenas a la transferencia. En las cargas rápidas la mediana fue 20,8 ms en
la anterior y 25,8 ms en la nueva. La diferencia es el gzip en el momento: unos 4 ms
para `app.js`.

Consultas con y sin índices, en milisegundos.

| Consulta | Muestras | Sin índices p50 | Sin p95 | Con índices p50 | Con p95 |
|---|---:|---:|---:|---:|---:|
| Perfil, partidas de un jugador (SQL) | 60 | 1,486 | 1,960 | 0,323 | 0,365 |
| Lobby por estado, 100 partidas (SQL) | 60 | 1,549 | 2,085 | 0,268 | 0,335 |
| Recuento del lobby por estado (SQL) | 60 | 1,433 | 1,841 | 0,105 | 0,132 |
| Chat de partida, 50 mensajes (SQL) | 60 | 3,083 | 4,290 | 0,199 | 0,232 |
| Chat privado, 50 mensajes (SQL) | 60 | 3,037 | 5,087 | 0,258 | 0,312 |
| Amistades de un usuario (SQL) | 60 | 0,099 | 0,169 | 0,097 | 0,153 |
| `GET /users/{id}/games` | 600 | 6,601 | 12,267 | 5,827 | 9,844 |
| `GET /games?status=WAITING` | 600 | 3,933 | 7,759 | 3,987 | 7,160 |
| `GET /games/{id}/messages` | 600 | 5,942 | 10,109 | 1,575 | 3,092 |
| `GET /messages?with=` | 600 | 3,338 | 5,832 | 1,980 | 3,729 |

Se mantienen las mejoras. La ganancia está en lo que viaja por la red: el lobby pasa
de 371,5 KB a 5,2 KB por petición y las visitas repetidas de 244,0 KB a 1,2 KB. En
local, sin red de por medio, la versión nueva no responde más rápido. El lobby tardó
unos 2 ms más de mediana por comprimir, y la capacidad máxima quedó igual porque el
servidor sigue leyendo las partidas completas de la base de datos. Los índices
dividieron entre 4 y 15 el tiempo de las consultas, pero con este volumen se notan
sobre todo en la API del chat. La tabla de amistades es demasiado pequeña para que
PostgreSQL use su índice.
