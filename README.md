# 🐾 CatFeed Smart

Sistema IoT de alimentación inteligente para gatos mediante ESP32, MQTT, Android Studio y Firebase.

Proyecto académico – INACAP | Aplicaciones Móviles para IoT

## 1. Descripción del proyecto

CatFeed Smart es un prototipo de alimentador automático para gatos que permite detectar el nivel de comida, dispensar alimento cuando es necesario y monitorear el funcionamiento del sistema mediante una aplicación móvil Android.

El proyecto utiliza dos microcontroladores ESP32 simulados en Wokwi, los cuales se comunican de manera inalámbrica mediante Wi-Fi y el protocolo MQTT. La aplicación móvil permite consultar el estado del alimentador, enviar comandos y revisar el historial de actividad almacenado en Firebase.

## 2. Problemática y solución

Las personas que tienen mascotas no siempre pueden supervisar constantemente la cantidad de alimento disponible, especialmente cuando se encuentran fuera de casa.

Como solución, se propone un sistema automatizado capaz de detectar la falta de comida, activar un mecanismo de dispensación y permitir la supervisión y el control remoto desde un dispositivo móvil.

## 3. Objetivos

### Objetivo general

Desarrollar un prototipo IoT que permita automatizar y monitorear la alimentación de gatos mediante microcontroladores y una aplicación móvil.

### Objetivos específicos

- Detectar el nivel de comida mediante un sensor ultrasónico.
- Automatizar la apertura y cierre de una compuerta mediante un servomotor.
- Establecer comunicación inalámbrica bidireccional mediante MQTT.
- Implementar una aplicación Android para monitorear y controlar el alimentador.
- Incorporar autenticación de usuarios y almacenamiento del historial en Firebase.
- Implementar mecanismos de protección ante intentos repetidos de dispensación.

## 4. Tecnologías utilizadas

| Tecnología | Función |
| --- | --- |
| ESP32 | Control y comunicación de los dispositivos IoT. |
| Wokwi | Simulación de los circuitos electrónicos. |
| C++ / Arduino | Programación de los microcontroladores. |
| Wi-Fi | Conexión inalámbrica a Internet. |
| MQTT / HiveMQ | Intercambio de mensajes entre los dispositivos y la aplicación. |
| Android Studio | Desarrollo de la aplicación móvil. |
| Kotlin | Programación de la aplicación Android. |
| XML | Diseño de las interfaces móviles. |
| Firebase Authentication | Registro e inicio de sesión de usuarios. |
| Cloud Firestore | Almacenamiento del historial de actividad. |
| Git y GitHub | Control de versiones y publicación del código fuente. |

## 5. Arquitectura del sistema

```mermaid
flowchart LR
    S[Sensor ultrasónico] --> A[ESP32 Alimentador]
    A --> V[Servomotor]
    A <-->|Wi-Fi / MQTT| B[Broker MQTT HiveMQ]
    B <-->|Wi-Fi / MQTT| M[ESP32 Monitoreo]
    M --> L[Indicadores LED]
    B <-->|MQTT| APP[Aplicación CatFeed Smart]
    APP <-->|Autenticación| AUTH[Firebase Authentication]
    APP <-->|Historial| DB[Cloud Firestore]
```

El ESP32 Alimentador realiza las lecturas del sensor y controla el servomotor. El ESP32 Monitoreo recibe los estados del alimentador y permite enviar comandos mediante su consola serial. La aplicación Android también intercambia mensajes con el broker MQTT y almacena la telemetría recibida en Cloud Firestore.

## 6. Componentes electrónicos

| Componente | Cantidad | Función |
| --- | --- | --- |
| ESP32 | 2 | Procesamiento y comunicación inalámbrica. |
| Sensor ultrasónico HC-SR04 | 1 | Medición de distancia para estimar el nivel de comida. |
| Servomotor SG90 | 1 | Apertura y cierre de la compuerta. |
| LED verde | 1 | Indicación de comida suficiente. |
| LED rojo | 1 | Indicación de poca comida y alerta de bloqueo. |
| Resistencias de 220 Ω | 2 | Limitación de corriente de los LED. |
| Cables de conexión | Varios | Conexión de los componentes. |

## 7. Funcionamiento del alimentador

Cuando el sensor detecta poca comida, el ESP32 activa el servomotor para abrir y cerrar la compuerta. Si el nivel continúa siendo insuficiente, el sistema puede repetir la dispensación hasta alcanzar un máximo de cinco intentos.

Si después de los cinco intentos no se recupera el nivel de comida, el sistema entra en un estado de bloqueo de seguridad que impide nuevas dispensaciones automáticas. Esto busca evitar el funcionamiento repetitivo del servomotor cuando el contenedor está vacío o existe un problema de dispensación.

El sistema permite reiniciar el bloqueo y volver a activar el alimentador mediante comandos remotos.

## 8. Funcionalidades de la aplicación móvil

- Registro e inicio de sesión mediante correo electrónico y contraseña.
- Inicio de sesión con Google.
- Visualización del estado de conexión MQTT y del alimentador.
- Monitoreo del nivel de comida.
- Visualización del estado activo, detenido o bloqueado.
- Activación, detención y reinicio remoto del alimentador.
- Alerta visual ante el bloqueo de seguridad.
- Deshabilitación de los controles cuando el alimentador no está disponible.
- Consulta del historial de actividad y filtrado por tipo de evento.
- Cierre de sesión.

## 9. Comunicación MQTT

La comunicación se realiza mediante un broker MQTT público de HiveMQ para fines de simulación. Los dispositivos y la aplicación intercambian mensajes de estado, control, disponibilidad y telemetría.

| Tipo de mensaje | Función |
| --- | --- |
| Estado | Informa el nivel de comida y los estados del sistema. |
| Control | Permite enviar órdenes al alimentador. |
| Heartbeat | Permite comprobar periódicamente la disponibilidad del alimentador. |
| Telemetría | Transmite lecturas y eventos para su almacenamiento. |

### Comandos disponibles

| Comando | Función |
| --- | --- |
| `ACTIVAR` | Habilita el funcionamiento automático si no existe un bloqueo. |
| `DETENER` | Detiene el funcionamiento automático. |
| `REINICIAR` | Restablece el contador de intentos y elimina el bloqueo; se requiere activar nuevamente el alimentador. |

## 10. Firebase y almacenamiento de datos

Firebase Authentication permite identificar a los usuarios mediante correo electrónico y contraseña o una cuenta de Google.

Cloud Firestore almacena el historial de actividad asociado al identificador de cada usuario autenticado.

```text
usuarios/{userId}/historial/{registroId}
```

Cada registro contiene información como la distancia medida, el nivel de comida, el estado del sistema, la cantidad de intentos, el tipo de evento y la fecha y hora de registro.

El historial permite consultar eventos de lectura, cambios de nivel, dispensaciones, bloqueos de seguridad, reinicios, activaciones y detenciones. La aplicación consulta hasta los 50 registros más recientes y permite filtrarlos.

## 11. Seguridad y limitaciones

El prototipo incorpora las siguientes medidas:

- Autenticación de usuarios mediante Firebase Authentication.
- Reglas de acceso a Firestore asociadas al identificador del usuario.
- Validación de mensajes de telemetría recibidos por la aplicación.
- Bloqueo de seguridad después de cinco intentos de dispensación sin recuperar el nivel de comida.
- Supervisión de la conexión del alimentador mediante heartbeat.
- Exclusión de archivos de configuración local y Firebase del repositorio mediante `.gitignore`.

### Limitaciones del prototipo

- El broker MQTT público y la comunicación sin TLS se utilizan exclusivamente para demostraciones. No proporcionan autenticación ni aislamiento suficiente de los dispositivos; terceros podrían observar o enviar mensajes.
- La autenticación de Firebase no protege por sí sola el canal MQTT.
- El sensor mide distancia, no el peso exacto de la comida.
- Los eventos MQTT que la aplicación no recibe durante una desconexión pueden perderse; el historial no garantiza un registro completo de todos los eventos.
- La simulación no sustituye las pruebas físicas, eléctricas y mecánicas necesarias para utilizar el sistema con mascotas reales.

Para una implementación real se recomienda utilizar un broker privado con TLS, credenciales por dispositivo, permisos por tópico, límites de porción y pruebas de seguridad eléctrica y mecánica.

## 12. Estructura del repositorio

```text
CatFeedSmart/
├── app/                     # Aplicación Android
│   └── src/main/
│       ├── java/            # Código Kotlin
│       ├── res/             # Interfaces y recursos
│       └── AndroidManifest.xml
├── ESP32/
│   ├── Alimentador/
│   │   ├── sketch.ino
│   │   ├── diagram.json
│   │   ├── libraries.txt
│   │   └── wokwi-project.txt
│   └── Monitoreo/
│       ├── sketch.ino
│       ├── diagram.json
│       ├── libraries.txt
│       └── wokwi-project.txt
├── gradle/
├── .gitignore
├── build.gradle.kts
├── settings.gradle.kts
└── README.md
```

## 13. Instalación y ejecución

### Requisitos

- Android Studio y SDK de Android compatible con el proyecto.
- Emulador Android con Google Play o dispositivo Android compatible.
- Conexión a Internet.
- Proyecto Firebase configurado.
- Acceso a Wokwi.

### Configuración de la aplicación Android

1. Clonar el repositorio:

   ```bash
   git clone https://github.com/JoseFuenzalidaPino/CatFeedSmart.git
   ```

2. Abrir la carpeta `CatFeedSmart` en Android Studio.
3. Crear o utilizar un proyecto Firebase autorizado y registrar la aplicación Android con el paquete `com.example.catfeedsmart`.
4. Habilitar los proveedores de autenticación de correo electrónico/contraseña y Google.
5. Registrar las huellas SHA correspondientes a la firma utilizada para ejecutar la aplicación y configurar el acceso con Google.
6. Descargar el archivo `google-services.json` correspondiente y colocarlo dentro de `app/`. Este archivo no se incluye en el repositorio.
7. Crear la base de datos Cloud Firestore y configurar sus reglas de acceso. Cada usuario autenticado debe poder leer y crear registros únicamente en su propio historial; las demás operaciones deben permanecer restringidas.
8. Sincronizar Gradle y ejecutar la aplicación desde Android Studio.

### Ejecución de las simulaciones

1. Abrir los dos proyectos de Wokwi indicados en el apartado siguiente.
2. Iniciar la simulación del alimentador y esperar su conexión a Wi-Fi y MQTT.
3. Iniciar la simulación de monitoreo.
4. Ejecutar la aplicación Android e iniciar sesión.
5. Comprobar el estado de conexión y modificar la distancia del sensor ultrasónico en Wokwi para simular diferentes niveles de comida.
6. Probar los comandos remotos y consultar el historial de actividad.

Los tres componentes deben utilizar la misma configuración MQTT para comunicarse. Se recomienda realizar las pruebas con tópicos exclusivos y sin conectar actuadores físicos al broker público.

## 14. Simulaciones en Wokwi

- [ESP32 CatFeed Alimentador](https://wokwi.com/projects/479860693839350785)
- [ESP32 CatFeed Monitoreo](https://wokwi.com/projects/479861757615847425)

## 15. Autor

**José Fuenzalida**  
INACAP – Aplicaciones Móviles para IoT  
2026

---

Proyecto desarrollado con fines académicos para demostrar la integración de microcontroladores, comunicación inalámbrica, aplicaciones móviles y servicios en la nube.
