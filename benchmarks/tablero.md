# Mapa JSON frente a array plano

Se comparó el mapa disperso actual con un prototipo de array plano en Java.
El prototipo guardaba una cadena densa de `0`, `1` y `2` en PostgreSQL y devolvía
el mismo formato JSON de la API.

## Prueba

- Ryzen 5 2600, OpenJDK 27, heap de 256 a 512 MiB y PostgreSQL 17.6.
- Ocho partidas concurrentes por ronda con clientes HTTP locales, conexiones
  persistentes y JWT reales. Tras cada jugada, el rival consultó el tablero.
- Dos partidas de 9×9, dos de 13×13 y cuatro de 19×19 por ronda. Se usaron
  candidatos pseudoaleatorios reproducibles y se cerraron las partidas con pases.
- Una ronda de calentamiento por variante y cuatro rondas medidas, alternando el orden.
- Las trazas coincidieron en tableros, capturas, historial, estado y puntuación.

## Resultados

Latencias en milisegundos, medidas hasta recibir la respuesta completa.

| Operación | Muestras por variante | Mapa p50 | Mapa p95 | Array p50 | Array p95 |
|---|---:|---:|---:|---:|---:|
| Jugada aceptada | 4.984 | 5,524 | 10,813 | 5,171 | 10,907 |
| Consulta del rival | 4.984 | 3,602 | 7,737 | 3,658 | 7,843 |
| Pase de cierre | 64 | 4,491 | 9,403 | 4,608 | 10,662 |

Se mantiene el mapa JSON. El array redujo la mediana de la jugada en 0,353 ms
y el p95 quedó prácticamente igual. El orden de los resultados varió entre
rondas. La prueba mide el backend y PostgreSQL por HTTP local, sin la latencia
de Internet ni el renderizado del navegador.
