#include <WiFi.h>
#include <WiFiClientSecure.h>
#include <time.h>
#include <PubSubClient.h>
#include <ESP32Servo.h>

// CONFIGURACION WIFI
const char* ssid = "Wokwi-GUEST";
const char* password = "";

// CONFIGURACION MQTT
const char* mqtt_server = "TU_BROKER_EMQX";
const int mqtt_port = 8883;
const char* mqtt_user = "TU_USUARIO_MQTT";
const char* mqtt_password = "TU_PASSWORD_MQTT";

// CERTIFICADO CA EMQX
const char* root_ca = R"PEM(
-----BEGIN CERTIFICATE-----
MIIDjjCCAnagAwIBAgIQAzrx5qcRqaC7KGSxHQn65TANBgkqhkiG9w0BAQsFADBh
MQswCQYDVQQGEwJVUzEVMBMGA1UEChMMRGlnaUNlcnQgSW5jMRkwFwYDVQQLExB3
d3cuZGlnaWNlcnQuY29tMSAwHgYDVQQDExdEaWdpQ2VydCBHbG9iYWwgUm9vdCBH
MjAeFw0xMzA4MDExMjAwMDBaFw0zODAxMTUxMjAwMDBaMGExCzAJBgNVBAYTAlVT
MRUwEwYDVQQKEwxEaWdpQ2VydCBJbmMxGTAXBgNVBAsTEHd3dy5kaWdpY2VydC5j
b20xIDAeBgNVBAMTF0RpZ2lDZXJ0IEdsb2JhbCBSb290IEcyMIIBIjANBgkqhkiG
9w0BAQEFAAOCAQ8AMIIBCgKCAQEAuzfNNNx7a8myaJCtSnX/RrohCgiN9RlUyfuI
2/Ou8jqJkTx65qsGGmvPrC3oXgkkRLpimn7Wo6h+4FR1IAWsULecYxpsMNzaHxmx
1x7e/dfgy5SDN67sH0NO3Xss0r0upS/kqbitOtSZpLYl6ZtrAGCSYP9PIUkY92eQ
q2EGnI/yuum06ZIya7XzV+hdG82MHauVBJVJ8zUtluNJbd134/tJS7SsVQepj5Wz
tCO7TG1F8PapspUwtP1MVYwnSlcUfIKdzXOS0xZKBgyMUNGPHgm+F6HmIcr9g+UQ
vIOlCsRnKPZzFBQ9RnbDhxSJITRNrw9FDKZJobq7nMWxM4MphQIDAQABo0IwQDAP
BgNVHRMBAf8EBTADAQH/MA4GA1UdDwEB/wQEAwIBhjAdBgNVHQ4EFgQUTiJUIBiV
5uNu5g/6+rkS7QYXjzkwDQYJKoZIhvcNAQELBQADggEBAGBnKJRvDkhj6zHd6mcY
1Yl9PMWLSn/pvtsrF9+wX3N3KjITOYFnQoQj8kVnNeyIv/iPsGEMNKSuIEyExtv4
NeF22d+mQrvHRAiGfzZ0JFrabA0UWTW98kndth/Jsw1HKj2ZL7tcu7XUIOGZX1NG
Fdtom/DzMNU+MeKNhJ7jitralj41E6Vf8PlwUHBHQRFXGU7Aj64GxJUTFy8bJZ91
8rGOmaFvE7FBcf6IKshPECBV1/MUReXgRPTqh5Uykw7+U0b6LJ3/iyK5S9kJRaTe
pLiaWN0bfVKfjllDiIGknibVb63dDcY3fe0Dkhvld1927jyNxF1WW6LZZm6zNTfl
MrY=
-----END CERTIFICATE-----
)PEM";

const char* topic_estado = "catfeed/demo2026/estado";
const char* topic_control = "catfeed/demo2026/control";
const char* topic_heartbeat = "catfeed/demo2026/heartbeat";

// NUEVO TOPICO DE TELEMETRIA
const char* topic_telemetria = "catfeed/demo2026/telemetria";

// PINES
const int trigPin = 18;
const int echoPin = 19;
const int servoPin = 23;

// CONFIGURACION DEL ALIMENTADOR
const float limiteComida = 15.0;
const unsigned long tiempoEspera = 5000;

// CONFIGURACION HEARTBEAT
const unsigned long intervaloHeartbeat = 3000;
unsigned long ultimoHeartbeat = 0;

// CONFIGURACION TELEMETRIA
const unsigned long intervaloTelemetria = 60000;
unsigned long ultimaTelemetria = 0;

bool primeraTelemetria = true;

float ultimaDistancia = -1;

String ultimoNivelComida = "DESCONOCIDO";
String nivelAnteriorEnviado = "";

// PROTECCION DEL SERVOMOTOR
const int maxIntentos = 5;
int intentos = 0;
bool bloqueoSeguridad = false;

// VARIABLES DEL SISTEMA
bool alimentacionActiva = true;
bool primeraDispensacion = true;
unsigned long ultimaDispensacion = 0;

Servo servoComida;

WiFiClientSecure espClient;
PubSubClient client(espClient);

// OBTENER ESTADO ACTUAL DEL SISTEMA
const char* obtenerEstadoSistema() {

  if (bloqueoSeguridad) {

    return "BLOQUEADO";

  }
  else if (alimentacionActiva) {

    return "ACTIVO";

  }
  else {

    return "DETENIDO";
  }
}

// ENVIAR ESTADO MEDIANTE MQTT
void enviarEstado(const char* mensaje) {

  if (client.connected()) {

    if (client.publish(topic_estado, mensaje)) {

      Serial.print("MQTT enviado: ");
      Serial.println(mensaje);
    }
  }
}

// NUEVO: ENVIAR TELEMETRIA EN FORMATO JSON
bool enviarTelemetria(const char* tipoEvento) {

  if (!client.connected()) {

    return false;
  }

  String mensaje = "{";

  mensaje += "\"distanciaCm\":";

  if (ultimaDistancia >= 0) {

    mensaje += String(ultimaDistancia, 2);

  }
  else {

    mensaje += "null";
  }

  mensaje += ",\"nivelComida\":\"";
  mensaje += ultimoNivelComida;
  mensaje += "\"";

  mensaje += ",\"estadoSistema\":\"";
  mensaje += obtenerEstadoSistema();
  mensaje += "\"";

  mensaje += ",\"intentos\":";
  mensaje += String(intentos);

  mensaje += ",\"tipoEvento\":\"";
  mensaje += tipoEvento;
  mensaje += "\"";

  mensaje += "}";

  if (client.publish(topic_telemetria,
                     mensaje.c_str())) {

    Serial.println("------------------------------");
    Serial.println("TELEMETRIA MQTT ENVIADA");
    Serial.println(mensaje);
    Serial.println("------------------------------");

    return true;
  }

  Serial.println("Error al enviar telemetria");

  return false;
}

// NUEVO: COMPROBAR ENVIO DE TELEMETRIA
void comprobarTelemetria() {

  bool cambioNivel =
          ultimoNivelComida != nivelAnteriorEnviado;

  bool intervaloCumplido =
          millis() - ultimaTelemetria >= intervaloTelemetria;

  if (primeraTelemetria ||
      cambioNivel ||
      intervaloCumplido) {

    const char* tipoEvento;

    if (primeraTelemetria) {

      tipoEvento = "LECTURA";

    }
    else if (cambioNivel) {

      tipoEvento = "CAMBIO NIVEL";

    }
    else {

      tipoEvento = "LECTURA";
    }

    if (enviarTelemetria(tipoEvento)) {

      ultimaTelemetria = millis();
      nivelAnteriorEnviado = ultimoNivelComida;
      primeraTelemetria = false;
    }
  }
}

// ENVIAR HEARTBEAT
void enviarHeartbeat() {

  if (!client.connected()) {

    return;
  }

  const char* estadoActual = obtenerEstadoSistema();

  if (client.publish(topic_heartbeat, estadoActual)) {

    ultimoHeartbeat = millis();

    Serial.print("Heartbeat enviado: ");
    Serial.println(estadoActual);
  }
}

// COMPROBAR INTERVALO HEARTBEAT
void comprobarHeartbeat() {

  if (millis() - ultimoHeartbeat >= intervaloHeartbeat) {

    enviarHeartbeat();
  }
}

// RECIBIR ORDENES DEL MONITOR Y ANDROID
void callback(char* topic, byte* payload,
              unsigned int length) {

  String comando = "";

  for (unsigned int i = 0; i < length; i++) {

    comando += (char)payload[i];
  }

  comando.trim();

  Serial.print("Orden recibida: ");
  Serial.println(comando);

  // DETENER ALIMENTADOR
  if (comando == "DETENER") {

    bool cambioEstado = alimentacionActiva;

    alimentacionActiva = false;
    servoComida.write(0);

    Serial.println("Alimentacion automatica DETENIDA");

    enviarEstado("SISTEMA DETENIDO");
    enviarHeartbeat();

    // REGISTRAR EVENTO DE DETENCION
    if (cambioEstado) {

      enviarTelemetria("DETENCION");
    }
  }

    // ACTIVAR ALIMENTADOR
  else if (comando == "ACTIVAR") {

    if (bloqueoSeguridad) {

      Serial.println("No se puede activar: bloqueo de seguridad");

      enviarEstado("BLOQUEO SEGURIDAD");

    }
    else {

      bool cambioEstado = !alimentacionActiva;

      alimentacionActiva = true;

      Serial.println("Alimentacion automatica ACTIVADA");

      enviarEstado("SISTEMA ACTIVADO");

      if (cambioEstado) {

        // EVITAR INFORMAR UNA LECTURA ANTIGUA
        ultimaDistancia = -1;
        ultimoNivelComida = "DESCONOCIDO";

        enviarTelemetria("ACTIVACION");

        primeraTelemetria = true;
      }
    }

    enviarHeartbeat();
  }

    // REINICIAR SISTEMA
  else if (comando == "REINICIAR") {

    intentos = 0;
    bloqueoSeguridad = false;
    alimentacionActiva = false;
    primeraDispensacion = true;

    ultimaDistancia = -1;
    ultimoNivelComida = "DESCONOCIDO";

    servoComida.write(0);

    Serial.println("Bloqueo de seguridad eliminado");
    Serial.println("Contador reiniciado a 0");
    Serial.println("Enviar ACTIVAR para continuar");

    enviarEstado("SISTEMA REINICIADO");
    enviarHeartbeat();

    // REGISTRAR EVENTO DE REINICIO
    enviarTelemetria("REINICIO");

    primeraTelemetria = true;
  }
}

// CONEXION MQTT
void conectarMQTT() {

  while (!client.connected()) {

    Serial.println("Conectando a MQTT...");

    String clientId = "CatFeedAlimentador-";
    clientId += String(random(0xffff), HEX);

    if (client.connect(clientId.c_str(), mqtt_user, mqtt_password)) {

      Serial.println("MQTT conectado");

      if (client.subscribe(topic_control)) {

        Serial.println("Suscripcion al topico de control correcta");
        Serial.println("Esperando ordenes del monitor y Android...");

        enviarHeartbeat();

        // ENVIAR UNA NUEVA LECTURA AL RECONECTAR
        primeraTelemetria = true;

      }
      else {

        Serial.println("Error al suscribirse al topico de control");

        client.disconnect();

        delay(5000);
      }
    }
    else {

      Serial.print("Error MQTT, codigo: ");
      Serial.println(client.state());
      Serial.println("Reintentando...");

      delay(5000);
    }
  }
}

// MEDIR DISTANCIA DEL SENSOR
float medirDistancia() {

  digitalWrite(trigPin, LOW);
  delayMicroseconds(2);

  digitalWrite(trigPin, HIGH);
  delayMicroseconds(10);

  digitalWrite(trigPin, LOW);

  long duracion = pulseIn(echoPin, HIGH, 30000);

  if (duracion == 0) {

    return -1;
  }

  return duracion * 0.0343 / 2;
}

// BLOQUEAR SERVOMOTOR POR SEGURIDAD
void bloquearSistema() {

  bloqueoSeguridad = true;
  alimentacionActiva = false;

  servoComida.write(0);

  Serial.println("------------------------------");
  Serial.println("ALERTA DE SEGURIDAD");
  Serial.println("Maximo de 5 intentos alcanzado");
  Serial.println("Posible deposito vacio o atasco");
  Serial.println("Servomotor bloqueado");
  Serial.println("------------------------------");

  enviarEstado("BLOQUEO SEGURIDAD");
  enviarHeartbeat();

  // REGISTRAR EVENTO DE BLOQUEO
  enviarTelemetria("BLOQUEO SEGURIDAD");
}

// DISPENSAR COMIDA
void dispensarComida() {

  if (!alimentacionActiva ||
      bloqueoSeguridad ||
      intentos >= maxIntentos) {

    return;
  }

  intentos++;

  Serial.print("Intento de dispensacion: ");
  Serial.print(intentos);
  Serial.print("/");
  Serial.println(maxIntentos);

  Serial.println("Abriendo compuerta...");

  enviarEstado("DISPENSANDO");

  servoComida.write(90);

  delay(1000);

  servoComida.write(0);

  ultimaDispensacion = millis();
  primeraDispensacion = false;

  Serial.println("Compuerta cerrada");

  enviarEstado("COMPUERTA CERRADA");

  // REGISTRAR INTENTO DE DISPENSACION
  enviarTelemetria("DISPENSACION");
}

// CONFIGURACION INICIAL
void setup() {

  Serial.begin(115200);

  pinMode(trigPin, OUTPUT);
  pinMode(echoPin, INPUT);

  servoComida.setPeriodHertz(50);
  servoComida.attach(servoPin, 500, 2400);
  servoComida.write(0);

  Serial.println("CATFEED SMART - ALIMENTADOR");
  Serial.println("Proteccion de servomotor ACTIVADA");
  Serial.println("Maximo de intentos: 5");
  Serial.println("Heartbeat ACTIVADO");
  Serial.println("Intervalo Heartbeat: 3 segundos");
  Serial.println("Telemetria ACTIVADA");
  Serial.println("Intervalo Telemetria: 60 segundos");

  WiFi.begin(ssid, password, 6);

  while (WiFi.status() != WL_CONNECTED) {

    delay(500);
    Serial.print(".");
  }

  Serial.println();
  Serial.println("WiFi conectado");

  // SINCRONIZAR RELOJ ANTES DE VALIDAR TLS
  configTime(0, 0, "pool.ntp.org", "time.google.com");
  Serial.println("Sincronizando fecha y hora...");
  while (time(nullptr) < 1790000000) {
    delay(1000);
    Serial.print(".");
  }
  Serial.println("\nFecha y hora sincronizadas");
  espClient.setCACert(root_ca);
  Serial.println("Validacion TLS habilitada");

  client.setServer(mqtt_server, mqtt_port);
  client.setCallback(callback);

  // AMPLIAR BUFFER MQTT PARA MENSAJES JSON
  client.setBufferSize(512);
}

// FUNCIONAMIENTO PRINCIPAL
void loop() {

  if (!client.connected()) {

    conectarMQTT();
  }

  client.loop();

  // HEARTBEAT EN TODOS LOS ESTADOS
  comprobarHeartbeat();

  // COMPROBAR BLOQUEO DE SEGURIDAD
  if (bloqueoSeguridad) {

    enviarEstado("BLOQUEO SEGURIDAD");

    delay(1000);
    return;
  }

  // COMPROBAR SI EL SISTEMA ESTA DETENIDO
  if (!alimentacionActiva) {

    delay(200);
    return;
  }

  float distancia = medirDistancia();

  // VALIDAR SENSOR
  if (distancia < 0 || distancia > 400) {

    Serial.println("ERROR SENSOR");

    ultimaDistancia = -1;
    ultimoNivelComida = "ERROR SENSOR";

    enviarEstado("ERROR SENSOR");

    comprobarTelemetria();

    delay(1000);
    return;
  }

  // GUARDAR ULTIMA LECTURA
  ultimaDistancia = distancia;

  Serial.print("Distancia: ");
  Serial.print(distancia);
  Serial.println(" cm");

  // COMPROBAR NIVEL DE COMIDA
  if (distancia >= limiteComida) {

    ultimoNivelComida = "POCA COMIDA";

    Serial.println("Poca comida");

    enviarEstado("POCA COMIDA");

    comprobarTelemetria();

    if (primeraDispensacion ||
        millis() - ultimaDispensacion >= tiempoEspera) {

      if (intentos >= maxIntentos) {

        bloquearSistema();

      }
      else {

        dispensarComida();
      }
    }
  }
  else {

    ultimoNivelComida = "COMIDA SUFICIENTE";

    Serial.println("Comida suficiente");

    enviarEstado("COMIDA SUFICIENTE");

    if (intentos > 0) {

      intentos = 0;
      primeraDispensacion = true;

      Serial.println("Contador reiniciado a 0");
    }

    comprobarTelemetria();
  }

  delay(1000);
}
