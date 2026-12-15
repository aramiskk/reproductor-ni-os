# Mi Cine

Reproductor de videos para niños con interfaz tipo plataforma de streaming. Funciona sin internet, con videos guardados en la tablet o en la tarjeta SD.

- Android 5.0 o superior (pensado para Samsung SM-T113NU con Android 7.1.2).
- Reproductor ExoPlayer (Media3). Formato recomendado: **MP4 (H.264)**.

## Cómo ordenar los videos

```
Videos Niños/              <- esta es la carpeta que eliges en la app
├── Bluey/                 <- serie con temporadas
│   ├── poster.jpg         <- portada (opcional)
│   ├── Temporada 1/
│   │   ├── 01 La Mamá.mp4
│   │   └── 02 Los Cuadrados.mp4
│   └── Temporada 2/
├── Pocoyo/                <- serie sin temporadas (2 o más videos)
│   ├── poster.jpg
│   ├── 01.mp4
│   └── 02.mp4
├── Películas/             <- todo lo que esté aquí se toma como película
│   ├── Toy Story.mp4
│   └── Toy Story.jpg      <- portada con el mismo nombre del video
└── Frozen/                <- carpeta con un solo video = película
    ├── poster.jpg
    └── Frozen.mp4
```

- Los capítulos se ordenan por nombre: conviene que empiecen con número (01, 02, … 10).
- Si no hay `poster.jpg`, la app saca una imagen del propio video.

## Funciones

- Seguir viendo: recuerda el minuto de cada video y marca los episodios vistos.
- Siguiente episodio automático con cuenta regresiva de 10 segundos.
- Temporadas, portadas y banner principal.

## Compilar

Cada `push` a `main` compila la APK con GitHub Actions y la publica en **Releases** como `MiCine.apk`.

Para instalarla desde el PC con la tablet conectada por ADB:

```
adb install -r MiCine.apk
```
