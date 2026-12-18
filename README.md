🐾 CatFeed Smart
Sistema IoT de alimentación inteligente para gatos mediante ESP32, MQTT/TLS, Android Studio y Firebase.
Proyecto académico – INACAP | Aplicaciones Móviles para IoT
1. Descripción del proyecto
   CatFeed Smart es un prototipo de alimentador automático para gatos que permite detectar el nivel de comida, dispensar alimento cuando es necesario y monitorear el funcionamiento del sistema mediante una aplicación móvil Android.
   El proyecto utiliza dos microcontroladores ESP32 simulados en Wokwi, los cuales se comunican de manera inalámbrica mediante Wi-Fi y el protocolo MQTT protegido por TLS. La aplicación móvil permite consultar el estado del alimentador, enviar comandos y revisar el historial de actividad almacenado en Firebase.
2. Problemática y solución
   Las personas que tienen mascotas no siempre pueden supervisar constantemente la cantidad de alimento disponible, especialmente cuando se encuentran fuera de casa.
   Como solución, se propone un sistema automatizado capaz de detectar la falta de comida, activar un mecanismo de dispensación y permitir la supervisión y el control remoto desde un dispositivo móvil.
3. Objetivos
   Objetivo general
   Desarrollar un prototipo IoT que permita automatizar y monitorear la alimentación de gatos mediante microcontroladores y una aplicación móvil.
   Objetivos específicos
   Detectar el nivel de comida mediante un sensor ultrasónico.
   Automatizar la apertura y cierre de una compuerta mediante un servomotor.
   Establecer comunicación inalámbrica bidireccional mediante MQTT con TLS.
   Implementar una aplicación Android para monitorear y controlar el alimentador.
   Incorporar autenticación de usuarios y almacenamiento del historial en Firebase.
   Implementar mecanismos de protección ante intentos repetidos de dispensación.
4. Tecnologías utilizadas
   Tecnología   Función
   ESP32    Control y comunicación de los dispositivos IoT.
   Wokwi    Simulación de los circuitos electrónicos.
   C++ / Arduino    Programación de los microcontroladores.
   Wi-Fi    Conexión inalámbrica a Internet.
   MQTT / EMQX Cloud    Intercambio autenticado de mensajes mediante TLS (puerto 8883).
   TLS / certificado CA Cifrado del transporte y validación del servidor.
   Android Studio   Desarrollo de la aplicación móvil.
   Kotlin   Programación de la aplicación Android.
   XML  Diseño de las interfaces móviles.
   Firebase Authentication  Registro e inicio de sesión de usuarios.
   Cloud Firestore  Almacenamiento del historial de actividad.
   Git y GitHub Control de versiones y publicación del código fuente.
5. Arquitectura del sistema
```mermaid
flowchart LR
    S[Sensor ultrasónico] --> A[ESP32 Alimentador]
    A --> V[Servomotor]
    A <-->|Wi-Fi / MQTT TLS| B[EMQX Cloud - puerto 8883]
    B <-->|Wi-Fi / MQTT TLS| M[ESP32 Monitoreo]
    M --> L[Indicadores LED]
    B <-->|MQTT TLS| APP[Aplicación CatFeed Smart]
    APP <-->|Autenticación| AUTH[Firebase Authentication]
    APP <-->|Historial| DB[Cloud Firestore]
```
El ESP32 Alimentador realiza las lecturas del sensor y controla el servomotor. El ESP32 Monitoreo recibe los estados del alimentador y permite enviar comandos mediante su consola serial. La aplicación Android también intercambia mensajes con el broker MQTT y almacena la telemetría recibida en Cloud Firestore.
6. Componentes electrónicos
   Componente   Cantidad   Función
   ESP32    2  Procesamiento y comunicación inalámbrica.
   Sensor ultrasónico HC-SR04   1  Medición de distancia para estimar el nivel de comida.
   Servomotor SG90  1  Apertura y cierre de la compuerta.
   LED verde    1  Indicación de comida suficiente.
   LED rojo 1  Indicación de poca comida y alerta de bloqueo.
   Resistencias de 220 Ω    2  Limitación de corriente de los LED.
   Cables de conexión   Varios Conexión de los componentes.
7. Funcionamiento del alimentador
   Cuando el sensor detecta poca comida, el ESP32 activa el servomotor para abrir y cerrar la compuerta. Si el nivel continúa siendo insuficiente, el sistema puede repetir la dispensación hasta alcanzar un máximo de cinco intentos.
   Si después de los cinco intentos no se recupera el nivel de comida, el sistema entra en un estado de bloqueo de seguridad que impide nuevas dispensaciones automáticas. Esto busca evitar el funcionamiento repetitivo del servomotor cuando el contenedor está vacío o existe un problema de dispensación.
   El sistema permite reiniciar el bloqueo y volver a activar el alimentador mediante comandos remotos.
8. Funcionalidades de la aplicación móvil
   Registro e inicio de sesión mediante correo electrónico y contraseña.
   Inicio de sesión con Google.
   Visualización del estado de conexión MQTT y del alimentador.
   Monitoreo del nivel de comida.
   Visualización del estado activo, detenido o bloqueado.
   Activación, detención y reinicio remoto del alimentador.
   Alerta visual ante el bloqueo de seguridad.
   Deshabilitación de los controles cuando el alimentador no está disponible.
   Consulta del historial de actividad y filtrado por tipo de evento.
   Cierre de sesión.
9. Comunicación MQTT
   La versión actual utiliza EMQX Cloud mediante MQTT sobre TLS (puerto 8883), en reemplazo del broker público HiveMQ sin cifrado de la versión inicial. Cada componente utiliza credenciales independientes y permisos ACL por tópico. Los ESP32 sincronizan su reloj antes de validar el certificado CA. Android utiliza el certificado CA incluido en sus recursos.
   Tópico   Alimentador    Monitoreo  Android
   `catfeed/demo2026/estado`    Publica    Suscribe   Suscribe
   `catfeed/demo2026/control`   Suscribe   Publica    Publica
   `catfeed/demo2026/heartbeat` Publica    —  Suscribe
   `catfeed/demo2026/telemetria`    Publica    —  Suscribe
   El heartbeat se envía cada 3 segundos y la telemetría periódica cada 60 segundos, además de los eventos relevantes. Android detecta la ausencia de heartbeat y deshabilita los controles.
   Tipo de mensaje  Función
   Estado   Informa el nivel de comida y los estados del sistema.
   Control  Permite enviar órdenes al alimentador.
   Heartbeat    Permite comprobar periódicamente la disponibilidad del alimentador.
   Telemetría   Transmite lecturas y eventos para su almacenamiento.
   Comandos disponibles
   Comando  Función
   `ACTIVAR`    Habilita el funcionamiento automático si no existe un bloqueo.
   `DETENER`    Detiene el funcionamiento automático.
   `REINICIAR`  Restablece el contador de intentos y elimina el bloqueo; se requiere activar nuevamente el alimentador.
10. Firebase y almacenamiento de datos
    Firebase Authentication permite identificar a los usuarios mediante correo electrónico y contraseña o una cuenta de Google.
    Cloud Firestore almacena el historial de actividad asociado al identificador de cada usuario autenticado.
```text
usuarios/{userId}/historial/{registroId}
```
Cada registro contiene información como la distancia medida, el nivel de comida, el estado del sistema, la cantidad de intentos, el tipo de evento y la fecha y hora de registro.
El historial permite consultar eventos de lectura, cambios de nivel, dispensaciones, bloqueos de seguridad, reinicios, activaciones y detenciones. La aplicación consulta hasta los 50 registros más recientes y permite filtrarlos.
11. Seguridad y limitaciones
    El prototipo incorpora las siguientes medidas:
    Comunicación MQTT cifrada mediante TLS y validación del certificado CA.
    Autenticación MQTT con credenciales independientes y permisos ACL de mínimo privilegio.
    Autenticación de usuarios mediante Firebase Authentication.
    Reglas de acceso a Firestore asociadas al identificador del usuario.
    Validación de mensajes de telemetría recibidos por la aplicación.
    Bloqueo de seguridad después de cinco intentos de dispensación sin recuperar el nivel de comida.
    Supervisión de la conexión del alimentador mediante heartbeat.
    Exclusión de archivos de configuración local y Firebase del repositorio mediante `.gitignore`.
    Limitaciones del prototipo
    Las credenciales MQTT incorporadas en el APK pueden extraerse; el prototipo no implementa credenciales dinámicas por usuario.
    Los usuarios de la aplicación comparten el acceso MQTT del prototipo; el aislamiento de historiales en Firebase no equivale a aislamiento de dispositivos.
    El Monitoreo detecta ausencia de mensajes de estado, no de heartbeat; puede informar ausencia de datos cuando el Alimentador está detenido.
    La autenticación de Firebase no protege por sí sola el canal MQTT.
    El sensor mide distancia, no el peso exacto de la comida.
    Los eventos MQTT que la aplicación no recibe durante una desconexión pueden perderse; el historial no garantiza un registro completo de todos los eventos.
    La simulación no sustituye las pruebas físicas, eléctricas y mecánicas necesarias para utilizar el sistema con mascotas reales.
    Para una implementación real se recomienda gestionar credenciales de forma segura y revocable, aislar dispositivos por usuario, incorporar límites de porción y realizar pruebas de seguridad eléctrica y mecánica.
    Validación realizada
    Se completaron 125 comprobaciones funcionales de Android tras la migración a TLS, incluyendo control remoto, bloqueo, reinicio, reconexión, telemetría e historial. También se verificaron tres escenarios de autenticación MQTT: rechazo de contraseña incorrecta, rechazo de conexión anónima y aceptación de credenciales válidas mediante TLS. Se realizaron pruebas de permisos ACL con MQTTX. Estos resultados corresponden a pruebas del prototipo, no a una auditoría exhaustiva de seguridad.
12. Estructura del repositorio
```text
CatFeedSmart/
├── app/                     # Aplicación Android
│   └── src/main/
│       ├── java/            # Código Kotlin
│       ├── res/             # Interfaces y recursos (raw/emqxsl_ca.crt)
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
13. Instalación y ejecución
    Requisitos
    Android Studio y SDK de Android compatible con el proyecto.
    Emulador Android con Google Play o dispositivo Android compatible.
    Conexión a Internet.
    Proyecto Firebase configurado.
    Acceso a Wokwi.
    Broker EMQX Cloud configurado con TLS, certificado CA y credenciales independientes según la matriz de permisos del apartado 9.
    Configuración de la aplicación Android
    Clonar el repositorio:
```bash
   git clone https://github.com/JoseFuenzalidaPino/CatFeedSmart.git
```
Abrir la carpeta `CatFeedSmart` en Android Studio.
Crear o utilizar un proyecto Firebase autorizado y registrar la aplicación Android con el paquete `com.example.catfeedsmart`.
Habilitar los proveedores de autenticación de correo electrónico/contraseña y Google.
Registrar las huellas SHA correspondientes a la firma utilizada para ejecutar la aplicación y configurar el acceso con Google.
Descargar el archivo `google-services.json` correspondiente y colocarlo dentro de `app/`. Este archivo no se incluye en el repositorio.
Crear la base de datos Cloud Firestore y configurar sus reglas de acceso. Cada usuario autenticado debe poder leer y crear registros únicamente en su propio historial; las demás operaciones deben permanecer restringidas.
Agregar al archivo `local.properties` de la raíz, sin eliminar `sdk.dir`, los siguientes valores de ejemplo y sustituirlos por los de la cuenta Android:
```properties
   mqtt.broker=ssl://TU_BROKER_EMQX:8883
   mqtt.username=TU_USUARIO_MQTT
   mqtt.password=TU_PASSWORD_MQTT
```
Verificar que `app/src/main/res/raw/emqxsl_ca.crt` corresponda a la CA del broker configurado.
Sincronizar Gradle y ejecutar la aplicación desde Android Studio. No publicar `local.properties` ni credenciales reales.
Ejecución de las simulaciones
Abrir los enlaces TLS del apartado 14 o configurar dos proyectos ESP32 en Wokwi utilizando los archivos de `ESP32/Alimentador/` y `ESP32/Monitoreo/`. Sustituir los valores de ejemplo de `mqtt_server`, `mqtt_user` y `mqtt_password` en cada copia de ejecución y utilizar el certificado CA correspondiente. No compartir proyectos que contengan credenciales reales.
Iniciar la simulación del alimentador y esperar su conexión a Wi-Fi y MQTT.
Iniciar la simulación de monitoreo.
Ejecutar la aplicación Android e iniciar sesión.
Comprobar el estado de conexión y modificar la distancia del sensor ultrasónico en Wokwi para simular diferentes niveles de comida.
Probar los comandos remotos y consultar el historial de actividad.
Los tres componentes deben utilizar el mismo broker y tópicos compatibles, pero credenciales independientes. Las copias publicadas requieren configuración local antes de ejecutarse.
## 14. Simulaciones en Wokwi

Los proyectos definitivos utilizan MQTT sobre TLS mediante EMQX Cloud (puerto 8883), autenticación individual y validación del certificado CA.

### Enlaces a las simulaciones

- [ESP32 CatFeed Alimentador TLS](https://wokwi.com/projects/483029421733049345)
- [ESP32 CatFeed Monitoreo TLS](https://wokwi.com/projects/483029589430813697)

Los archivos de ambas simulaciones se encuentran en:

- `ESP32/Alimentador/`
- `ESP32/Monitoreo/`

Antes de compartir las simulaciones, verificar que no contengan credenciales reales. Para ejecutarlas, configurar las credenciales correspondientes en una copia privada.


15. Autor
    José Fuenzalida  
    INACAP – Aplicaciones Móviles para IoT  
    2026
    Proyecto desarrollado con fines académicos para demostrar la integración de microcontroladores, comunicación inalámbrica, aplicaciones móviles y servicios en la nube.
    Módulo de estadísticas y escalabilidad
    CatFeed Smart incorpora un módulo de estadísticas que permite visualizar y analizar los registros almacenados en Firebase Cloud Firestore durante los últimos siete días.
    Funcionalidades
    Contador de dispensaciones de alimento.
    Contador de bloqueos de seguridad.
    Contador de reinicios del sistema.
    Contador de lecturas del sensor ultrasónico.
    Gráfico de barras de dispensaciones por día.
    Gráfico circular de distribución de lecturas del nivel de comida.
    Actualización manual de estadísticas.
    Consulta de registros asociados al usuario autenticado.
    Escalabilidad
    La incorporación de este módulo demuestra la capacidad del sistema para integrar nuevas funcionalidades aprovechando la arquitectura y los datos existentes, sin modificar el funcionamiento de los microcontroladores ni la comunicación MQTT mediante TLS.
    Su estructura modular permite incorporar futuras mejoras, como reportes mensuales, alertas inteligentes, análisis de tendencias y nuevos indicadores.
    Actualmente, el módulo analiza hasta 1.000 registros recientes y advierte cuando los resultados pueden estar incompletos. Como mejora futura, se contempla implementar consultas paginadas o datos agregados para gestionar mayores volúmenes de información.